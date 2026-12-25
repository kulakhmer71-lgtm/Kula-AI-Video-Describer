package com.kula.aivideodescriber

import android.content.Context
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import org.json.JSONArray
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.LongBuffer
import kotlin.math.sqrt

/**
 * Offline Karna-base Khmer/English speech recognition for bounded PCM16 audio.
 *
 * Audio must already be mono, 16 kHz, signed PCM16 little-endian. The engine
 * processes at most 25 seconds per graph call and carries one second of left
 * context into subsequent windows, dropping those context frames from output.
 * It does not diarize speakers or translate English into Khmer.
 */
class OfflineKarnaAsrEngine(context: Context) : AutoCloseable {
    data class Segment(
        val startMs: Long,
        val endMs: Long,
        val text: String
    )

    data class Transcript(
        val segments: List<Segment>,
        val text: String,
        val processedDurationMs: Long
    )

    private val bundle = OfflineAsrModelStore.inspectInstalled(context)
    private val environment = OrtEnvironment.getEnvironment()
    private val session: OrtSession
    private val vocabulary: List<String>

    init {
        val options = OrtSession.SessionOptions().apply {
            setIntraOpNumThreads(2)
            setInterOpNumThreads(1)
        }
        try {
            session = environment.createSession(bundle.modelFile.absolutePath, options)
        } finally {
            options.close()
        }
        check(session.inputNames.containsAll(listOf("audio", "audio_lens"))) {
            "Karna ONNX graph is missing the expected audio inputs."
        }
        check(session.outputNames.containsAll(listOf("ids", "frame_lens"))) {
            "Karna ONNX graph is missing the expected CTC outputs."
        }
        val array = JSONArray(bundle.vocabularyFile.readText(Charsets.UTF_8))
        vocabulary = List(array.length()) { index -> array.getString(index) }
        check(vocabulary.size == bundle.vocabularySize)
    }

    /** Run on a worker thread. Input stays local and is not uploaded. */
    fun transcribePcm16(
        pcm16: ByteArray,
        isCancelled: () -> Boolean = { false }
    ): Transcript {
        require(pcm16.isNotEmpty() && pcm16.size % 2 == 0) {
            "Audio must contain non-empty PCM16 samples."
        }
        val totalSamples = pcm16.size / 2
        val maxWindowSamples = MAX_WINDOW_SECONDS * bundle.sampleRateHz
        val overlapSamples = CONTEXT_SECONDS * bundle.sampleRateHz
        val segments = mutableListOf<Segment>()
        var windowStart = 0

        while (windowStart < totalSamples) {
            if (isCancelled()) throw java.util.concurrent.CancellationException(
                "Offline speech recognition was cancelled."
            )
            val windowEnd = minOf(totalSamples, windowStart + maxWindowSamples)
            val contextStart = if (windowStart == 0) 0 else windowStart - overlapSamples
            val contextSamples = windowStart - contextStart
            val samples = windowEnd - contextStart
            if (samples < bundle.sampleRateHz) break

            val audio = pcm16ToFloat(pcm16, contextStart, samples)
            normalize(audio)
            val decoded = runGraph(audio)
            val firstFrame = frameLength(contextSamples).coerceIn(0, decoded.second)
            val timedSegments = KarnaCtcDecoder.decodeTimed(
                frameTokenIds = decoded.first.copyOfRange(firstFrame, decoded.second),
                vocabulary = vocabulary,
                sampleOffset = contextStart,
                frameOffset = firstFrame,
                sampleRateHz = bundle.sampleRateHz,
                convolutionLayers = bundle.convolutionLayers,
                maxSampleExclusive = windowEnd
            )
            timedSegments.forEach { segment ->
                if (segment.text.isNotBlank()) {
                    segments += Segment(
                        startMs = segment.startMs,
                        endMs = segment.endMs,
                        text = segment.text
                    )
                }
            }
            if (windowEnd >= totalSamples) break
            windowStart = windowEnd - overlapSamples
        }

        return Transcript(
            segments = segments,
            text = segments.joinToString(" ") { it.text }.replace(Regex("\\s+"), " ").trim(),
            processedDurationMs = totalSamples.toLong() * 1_000L / bundle.sampleRateHz
        )
    }

    private fun runGraph(audio: FloatArray): Pair<IntArray, Int> {
        val audioTensor = OnnxTensor.createTensor(
            environment,
            FloatBuffer.wrap(audio),
            longArrayOf(1L, audio.size.toLong())
        )
        val lengthTensor = OnnxTensor.createTensor(
            environment,
            LongBuffer.wrap(longArrayOf(audio.size.toLong())),
            longArrayOf(1L)
        )
        try {
            session.run(mapOf("audio" to audioTensor, "audio_lens" to lengthTensor)).use { result ->
                val idsTensor = result.get("ids").orElseThrow {
                    IllegalStateException("Karna graph returned no token IDs.")
                } as? OnnxTensor ?: error("Karna token IDs are not a tensor.")
                val frameLengthsTensor = result.get("frame_lens").orElseThrow {
                    IllegalStateException("Karna graph returned no frame lengths.")
                } as? OnnxTensor ?: error("Karna frame lengths are not a tensor.")

                val idsShape = idsTensor.info.shape
                check(idsShape.size == 2 && idsShape[0] == 1L &&
                    idsShape[1] == idsTensor.longBuffer.remaining().toLong()
                ) {
                    "Unexpected Karna token output shape: ${idsShape.contentToString()}."
                }
                val idsBuffer = idsTensor.longBuffer
                val ids = IntArray(idsBuffer.remaining()) { idsBuffer.get().toInt() }
                val frameBuffer = frameLengthsTensor.longBuffer
                check(frameBuffer.hasRemaining()) { "Karna returned an empty frame length." }
                val frameCount = frameBuffer.get().toInt().coerceIn(0, ids.size)
                return ids to frameCount
            }
        } finally {
            audioTensor.close()
            lengthTensor.close()
        }
    }

    private fun pcm16ToFloat(pcm: ByteArray, startSample: Int, sampleCount: Int): FloatArray {
        val offset = startSample * 2
        val length = sampleCount * 2
        val buffer = ByteBuffer.wrap(pcm, offset, length).order(ByteOrder.LITTLE_ENDIAN)
        return FloatArray(sampleCount) { buffer.short.toInt() / 32768f }
    }

    private fun normalize(audio: FloatArray) {
        var sum = 0.0
        for (sample in audio) sum += sample
        val mean = (sum / audio.size).toFloat()
        var squareSum = 0.0
        for (sample in audio) {
            val centered = sample - mean
            squareSum += centered.toDouble() * centered
        }
        val standardDeviation = sqrt(squareSum / audio.size).toFloat()
            .coerceAtLeast(bundle.epsilon)
        for (index in audio.indices) {
            audio[index] = (audio[index] - mean) / standardDeviation
        }
    }

    private fun frameLength(sampleCount: Int): Int {
        var frames = sampleCount
        for ((_, kernel, stride) in bundle.convolutionLayers) {
            frames = maxOf((frames - kernel) / stride + 1, 0)
        }
        return frames
    }

    override fun close() {
        session.close()
    }

    companion object {
        private const val MAX_WINDOW_SECONDS = 25
        private const val CONTEXT_SECONDS = 1
    }
}
