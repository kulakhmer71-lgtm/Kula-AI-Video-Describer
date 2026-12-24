package com.kula.aivideodescriber.audio

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * Converts one decoder output chunk to mono, signed 16-bit PCM at a target sample rate.
 *
 * The operation is chunk-bounded: it never buffers or resamples the complete soundtrack.
 * Each output chunk retains the source presentation timestamp. Callers should retain the
 * original chunk timestamps when assembling adjacent windows because independent chunks
 * can have small resampling-boundary rounding differences.
 */
object PcmAudioNormalizer {
    const val PCM_8BIT = 3
    const val PCM_16BIT = 2
    const val PCM_FLOAT = 4

    fun normalize(
        chunk: PcmAudioChunk,
        targetSampleRateHz: Int = 16_000
    ): NormalizedPcmChunk {
        require(chunk.sampleRateHz > 0) { "Source sample rate must be positive." }
        require(targetSampleRateHz in 8_000..96_000) { "Target sample rate is outside the supported range." }
        require(chunk.channelCount in 1..8) { "Source channel count must be between 1 and 8." }
        require(chunk.presentationTimeUs >= 0L) { "Presentation timestamp must not be negative." }

        val bytesPerSample = when (chunk.pcmEncoding) {
            PCM_8BIT -> 1
            PCM_16BIT -> 2
            PCM_FLOAT -> 4
            else -> throw IllegalArgumentException("Unsupported PCM encoding: ${chunk.pcmEncoding}")
        }
        val bytesPerFrame = bytesPerSample * chunk.channelCount
        require(chunk.data.size % bytesPerFrame == 0) {
            "PCM data ends with an incomplete audio frame."
        }

        val inputFrames = chunk.data.size / bytesPerFrame
        if (inputFrames == 0) {
            return NormalizedPcmChunk(chunk.index, chunk.presentationTimeUs, targetSampleRateHz, 1, 0, ByteArray(0))
        }

        val mono = FloatArray(inputFrames)
        val input = ByteBuffer.wrap(chunk.data).order(ByteOrder.LITTLE_ENDIAN)
        for (frame in 0 until inputFrames) {
            var sum = 0f
            repeat(chunk.channelCount) {
                val sample = when (chunk.pcmEncoding) {
                    PCM_8BIT -> ((input.get().toInt() and 0xff) - 128) / 128f
                    PCM_16BIT -> input.short.toInt() / 32768f
                    PCM_FLOAT -> input.float.coerceIn(-1f, 1f)
                    else -> error("Encoding was validated above.")
                }
                sum += sample
            }
            mono[frame] = (sum / chunk.channelCount).coerceIn(-1f, 1f)
        }

        val outputFrames = maxOf(1, (inputFrames.toDouble() * targetSampleRateHz / chunk.sampleRateHz).roundToInt())
        val output = ByteBuffer.allocate(outputFrames * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (outIndex in 0 until outputFrames) {
            val sourcePosition = if (outputFrames == 1) 0.0 else
                outIndex.toDouble() * (inputFrames - 1) / (outputFrames - 1)
            val leftIndex = floor(sourcePosition).toInt().coerceIn(0, inputFrames - 1)
            val rightIndex = (leftIndex + 1).coerceAtMost(inputFrames - 1)
            val fraction = (sourcePosition - leftIndex).toFloat()
            val sample = (mono[leftIndex] + (mono[rightIndex] - mono[leftIndex]) * fraction)
                .coerceIn(-1f, 1f)
            val pcm16 = if (sample <= -1f) Short.MIN_VALUE.toInt() else (sample * 32767f).roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            output.putShort(pcm16.toShort())
        }

        return NormalizedPcmChunk(
            index = chunk.index,
            presentationTimeUs = chunk.presentationTimeUs,
            sampleRateHz = targetSampleRateHz,
            channelCount = 1,
            sampleCount = outputFrames,
            data = output.array()
        )
    }
}

data class NormalizedPcmChunk(
    val index: Int,
    val presentationTimeUs: Long,
    val sampleRateHz: Int,
    val channelCount: Int,
    val sampleCount: Int,
    val data: ByteArray
)
