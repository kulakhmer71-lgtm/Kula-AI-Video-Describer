package com.kula.aivideodescriber.audio

import kotlin.math.sqrt

/**
 * Energy-based voice activity baseline for mono signed PCM16 windows.
 *
 * This is a lightweight speech/silence gate, not an ASR model or a robust neural VAD.
 * Music, impacts, and noisy environments can trigger false positives; quiet speech can
 * be missed. The result is intended to gate later recognition, not to identify speakers.
 */
class EnergyVoiceActivityDetector(
    private val frameDurationMs: Int = 20,
    private val minimumSpeechDurationMs: Int = 120,
    private val minimumSilenceDurationMs: Int = 240,
    private val preRollMs: Int = 80,
    private val postRollMs: Int = 100,
    private val absoluteStartThreshold: Double = 0.006,
    private val absoluteEndThreshold: Double = 0.003,
    private val startToNoiseRatio: Double = 3.0,
    private val endToNoiseRatio: Double = 1.8,
    private val initialNoiseFloor: Double = 0.0025,
    private val noiseAdaptation: Double = 0.08
) {
    init {
        require(frameDurationMs in 5..100)
        require(minimumSpeechDurationMs >= frameDurationMs)
        require(minimumSilenceDurationMs >= frameDurationMs)
        require(preRollMs >= 0 && postRollMs >= 0)
        require(absoluteStartThreshold in 0.0..1.0)
        require(absoluteEndThreshold in 0.0..absoluteStartThreshold)
        require(startToNoiseRatio >= 1.0 && endToNoiseRatio >= 1.0)
        require(initialNoiseFloor in 0.0..1.0)
        require(noiseAdaptation in 0.0..1.0)
    }

    /** Detects energetic speech-like regions in one timestamped mono PCM16 window. */
    fun detect(window: PcmAudioWindow): VoiceActivityResult {
        require(window.sampleRateHz in 8_000..96_000)
        require(window.presentationTimeUs >= 0L)
        require(window.sampleCount >= 0)
        require(window.data.size == window.sampleCount * 2) {
            "PCM16 byte count does not match sample count."
        }
        if (window.sampleCount == 0) {
            return VoiceActivityResult(window.index, emptyList(), 0.0, 0)
        }

        val frameSamples = maxOf(1, window.sampleRateHz * frameDurationMs / 1_000)
        val minimumSpeechSamples = window.sampleRateHz * minimumSpeechDurationMs / 1_000
        val minimumSilenceSamples = window.sampleRateHz * minimumSilenceDurationMs / 1_000
        val preRollSamples = window.sampleRateHz * preRollMs / 1_000
        val postRollSamples = window.sampleRateHz * postRollMs / 1_000

        var noiseFloor = initialNoiseFloor
        var speechActive = false
        var candidateStart = -1
        var candidateSamples = 0
        var speechStart = -1
        var silenceStart = -1
        val regions = ArrayList<SpeechLikeRegion>()
        var frameCount = 0
        var frameStart = 0

        while (frameStart < window.sampleCount) {
            val frameEnd = (frameStart + frameSamples).coerceAtMost(window.sampleCount)
            val rms = calculateRms(window.data, frameStart, frameEnd)
            frameCount++
            val startThreshold = maxOf(absoluteStartThreshold, noiseFloor * startToNoiseRatio)
            val endThreshold = maxOf(absoluteEndThreshold, noiseFloor * endToNoiseRatio)

            if (!speechActive) {
                if (rms >= startThreshold) {
                    if (candidateStart < 0) candidateStart = frameStart
                    candidateSamples += frameEnd - frameStart
                    if (candidateSamples >= minimumSpeechSamples) {
                        speechActive = true
                        speechStart = (candidateStart - preRollSamples).coerceAtLeast(0)
                        silenceStart = -1
                        candidateStart = -1
                        candidateSamples = 0
                    }
                } else {
                    candidateStart = -1
                    candidateSamples = 0
                    noiseFloor += (rms - noiseFloor) * noiseAdaptation
                    noiseFloor = noiseFloor.coerceIn(0.0, 1.0)
                }
            } else {
                if (rms < endThreshold) {
                    if (silenceStart < 0) silenceStart = frameStart
                    if (frameEnd - silenceStart >= minimumSilenceSamples) {
                        val end = (silenceStart + postRollSamples)
                            .coerceAtMost(window.sampleCount)
                            .coerceAtLeast(speechStart)
                        if (end > speechStart) {
                            regions += createRegion(window, speechStart, end)
                        }
                        speechActive = false
                        speechStart = -1
                        silenceStart = -1
                        noiseFloor += (rms - noiseFloor) * noiseAdaptation
                        noiseFloor = noiseFloor.coerceIn(0.0, 1.0)
                    }
                } else {
                    silenceStart = -1
                }
            }
            frameStart = frameEnd
        }

        if (speechActive && speechStart >= 0 && window.sampleCount > speechStart) {
            regions += createRegion(window, speechStart, window.sampleCount)
        }

        return VoiceActivityResult(
            windowIndex = window.index,
            regions = regions,
            estimatedNoiseFloor = noiseFloor,
            analyzedFrameCount = frameCount
        )
    }

    private fun calculateRms(data: ByteArray, startSample: Int, endSample: Int): Double {
        var sumSquares = 0.0
        for (sampleIndex in startSample until endSample) {
            val byteIndex = sampleIndex * 2
            val low = data[byteIndex].toInt() and 0xff
            val high = data[byteIndex + 1].toInt()
            val sample = ((high shl 8) or low).toShort().toInt() / 32768.0
            sumSquares += sample * sample
        }
        val count = endSample - startSample
        return if (count == 0) 0.0 else sqrt(sumSquares / count)
    }

    private fun createRegion(window: PcmAudioWindow, start: Int, end: Int): SpeechLikeRegion {
        val startUs = window.presentationTimeUs +
            start.toLong() * 1_000_000L / window.sampleRateHz
        val endUs = window.presentationTimeUs +
            end.toLong() * 1_000_000L / window.sampleRateHz
        return SpeechLikeRegion(start, end, startUs, endUs)
    }
}

data class SpeechLikeRegion(
    val startSample: Int,
    val endSampleExclusive: Int,
    val startTimeUs: Long,
    val endTimeUs: Long
)

data class VoiceActivityResult(
    val windowIndex: Int,
    val regions: List<SpeechLikeRegion>,
    val estimatedNoiseFloor: Double,
    val analyzedFrameCount: Int
)
