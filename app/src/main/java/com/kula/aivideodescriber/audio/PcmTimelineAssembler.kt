package com.kula.aivideodescriber.audio

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToLong

/**
 * Reconstructs a mono PCM16 stream using decoder presentation timestamps.
 * Timestamp gaps are represented by silence; overlapping samples are trimmed,
 * so separate decoder output buffers are not blindly glued together.
 */
class PcmTimelineAssembler(
    private val sampleRateHz: Int,
    private val maxOutputBytes: Long
) {
    private val output = ByteArrayOutputStream()
    private var streamStartUs: Long? = null
    private var expectedNextUs: Long? = null

    init {
        require(sampleRateHz in 8_000..96_000)
        require(maxOutputBytes > 0)
    }

    fun append(chunk: NormalizedPcmChunk) {
        require(chunk.sampleRateHz == sampleRateHz)
        require(chunk.channelCount == 1)
        require(chunk.sampleCount >= 0)
        require(chunk.data.size == chunk.sampleCount * 2)
        require(chunk.presentationTimeUs >= 0L)
        if (chunk.sampleCount == 0) return

        if (streamStartUs == null) streamStartUs = chunk.presentationTimeUs
        val expected = expectedNextUs
        val deltaSamples = if (expected == null) 0L else
            ((chunk.presentationTimeUs - expected).toDouble() * sampleRateHz / 1_000_000.0).roundToLong()

        val input = ByteBuffer.wrap(chunk.data).order(ByteOrder.LITTLE_ENDIAN)
        if (deltaSamples > 0) {
            val silenceBytes = deltaSamples * 2L
            ensureCapacity(silenceBytes)
            val silence = ByteArray(minOf(silenceBytes, 64 * 1024L).toInt())
            var remaining = silenceBytes
            while (remaining > 0) {
                val count = minOf(remaining, silence.size.toLong()).toInt()
                output.write(silence, 0, count)
                remaining -= count
            }
        } else if (deltaSamples < 0) {
            val trimSamples = minOf(-deltaSamples, chunk.sampleCount.toLong()).toInt()
            input.position(trimSamples * 2)
        }

        val remainingSamples = input.remaining() / 2
        val remainingBytes = remainingSamples.toLong() * 2L
        ensureCapacity(remainingBytes)
        val bytes = ByteArray(remainingBytes.toInt())
        input.get(bytes)
        output.write(bytes)

        val startUs = streamStartUs!!
        expectedNextUs = startUs + output.size().toLong() * 1_000_000L / (sampleRateHz * 2L)
    }

    fun toByteArray(): ByteArray = output.toByteArray()

    private fun ensureCapacity(additionalBytes: Long) {
        require(additionalBytes >= 0 && output.size().toLong() + additionalBytes <= maxOutputBytes) {
            "Timestamp-aligned audio exceeds the configured size limit."
        }
    }
}
