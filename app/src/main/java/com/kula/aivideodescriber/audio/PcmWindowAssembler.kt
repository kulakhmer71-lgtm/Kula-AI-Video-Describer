package com.kula.aivideodescriber.audio

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

/**
 * Incrementally groups normalized mono PCM16 chunks into timestamped overlapping windows.
 *
 * The buffer is fixed to one window. Input chunks are consumed sample-by-sample, so even
 * when a decoder supplies a large chunk this class does not concatenate the full chunk.
 * A timestamp discontinuity larger than the configured tolerance starts a fresh sequence;
 * audio on opposite sides of a gap is never silently joined.
 */
class PcmWindowAssembler(
    private val sampleRateHz: Int = 16_000,
    windowDurationMs: Int = 20_000,
    overlapDurationMs: Int = 2_000,
    private val continuityToleranceMs: Int = 100
) {
    private val windowSamples: Int
    private val overlapSamples: Int
    private val stepSamples: Int
    private val buffer: ShortArray
    private var bufferedSamples = 0
    private var bufferStartUs = 0L
    private var hasStart = false
    private var hasEmittedWindow = false
    private var nextWindowIndex = 0

    init {
        require(sampleRateHz in 8_000..96_000) { "Sample rate is outside the supported range." }
        require(windowDurationMs in 1_000..60_000) { "Window duration must be 1–60 seconds." }
        require(overlapDurationMs >= 0 && overlapDurationMs < windowDurationMs) {
            "Overlap must be non-negative and shorter than the window."
        }
        require(continuityToleranceMs in 0..2_000) { "Continuity tolerance must be 0–2000 ms." }
        windowSamples = sampleRateHz * windowDurationMs / 1_000
        overlapSamples = sampleRateHz * overlapDurationMs / 1_000
        require(windowSamples > 0 && (overlapDurationMs == 0 || overlapSamples > 0))
        stepSamples = windowSamples - overlapSamples
        buffer = ShortArray(windowSamples)
    }

    /** Accepts one normalized chunk and returns every complete window produced by it. */
    fun accept(chunk: NormalizedPcmChunk): List<PcmAudioWindow> {
        require(chunk.sampleRateHz == sampleRateHz) { "Chunk sample rate does not match this assembler." }
        require(chunk.channelCount == 1) { "Only mono chunks are supported." }
        require(chunk.sampleCount >= 0) { "Sample count must not be negative." }
        require(chunk.presentationTimeUs >= 0L) { "Timestamp must not be negative." }
        require(chunk.data.size == chunk.sampleCount * 2) { "PCM16 byte count does not match sample count." }
        if (chunk.sampleCount == 0) return emptyList()

        val results = ArrayList<PcmAudioWindow>()
        if (hasStart) {
            val expectedUs = bufferStartUs + bufferedSamples.toLong() * 1_000_000L / sampleRateHz
            if (abs(chunk.presentationTimeUs - expectedUs) > continuityToleranceMs * 1_000L) {
                bufferedSamples = 0
                hasStart = false
                hasEmittedWindow = false
            }
        }
        if (!hasStart) {
            bufferStartUs = chunk.presentationTimeUs
            hasStart = true
        }

        val input = ByteBuffer.wrap(chunk.data).order(ByteOrder.LITTLE_ENDIAN)
        repeat(chunk.sampleCount) {
            buffer[bufferedSamples++] = input.short
            if (bufferedSamples == windowSamples) {
                results += emitWindow(windowSamples)
                hasEmittedWindow = true
                if (overlapSamples > 0) {
                    buffer.copyInto(
                        destination = buffer,
                        destinationOffset = 0,
                        startIndex = stepSamples,
                        endIndex = windowSamples
                    )
                }
                bufferedSamples = overlapSamples
                bufferStartUs += stepSamples.toLong() * 1_000_000L / sampleRateHz
            }
        }
        return results
    }

    /** Emits the remaining tail, if any, and resets the assembler for a new stream. */
    fun flush(): PcmAudioWindow? {
        if (!hasStart || bufferedSamples == 0) return null
        if (hasEmittedWindow && bufferedSamples <= overlapSamples) {
            bufferedSamples = 0
            hasStart = false
            hasEmittedWindow = false
            return null
        }
        val result = emitWindow(bufferedSamples)
        bufferedSamples = 0
        hasStart = false
        hasEmittedWindow = false
        return result
    }

    /** Discards the current partial window and resets all stream continuity state. */
    fun reset() {
        bufferedSamples = 0
        hasStart = false
        hasEmittedWindow = false
        bufferStartUs = 0L
        nextWindowIndex = 0
    }

    private fun emitWindow(sampleCount: Int): PcmAudioWindow {
        val bytes = ByteBuffer.allocate(sampleCount * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (index in 0 until sampleCount) bytes.putShort(buffer[index])
        return PcmAudioWindow(
            index = nextWindowIndex++,
            presentationTimeUs = bufferStartUs,
            sampleRateHz = sampleRateHz,
            sampleCount = sampleCount,
            data = bytes.array()
        )
    }
}

data class PcmAudioWindow(
    val index: Int,
    val presentationTimeUs: Long,
    val sampleRateHz: Int,
    val sampleCount: Int,
    val data: ByteArray
)
