package com.kula.aivideodescriber.audio

import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class PcmAudioNormalizerTest {
    @Test
    fun downmixesStereoAndPreservesTimestamp() {
        val data = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
            .putShort(10_000).putShort(10_000)
            .putShort((-10_000).toShort()).putShort((-10_000).toShort()).array()
        val result = PcmAudioNormalizer.normalize(
            PcmAudioChunk(3, 2_500_000, 16_000, 2, PcmAudioNormalizer.PCM_16BIT, 0, data)
        )
        assertEquals(2_500_000L, result.presentationTimeUs)
        assertEquals(16_000, result.sampleRateHz)
        assertEquals(1, result.channelCount)
        assertEquals(2, result.sampleCount)
        val samples = ByteBuffer.wrap(result.data).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(10_000, samples.short.toInt())
        assertEquals((-10_000).toShort().toInt(), samples.short.toInt())
    }

    @Test
    fun resamplesAndConvertsUnsignedEightBitPcm() {
        val result = PcmAudioNormalizer.normalize(
            PcmAudioChunk(0, 0, 8_000, 1, PcmAudioNormalizer.PCM_8BIT, 0, byteArrayOf(0, 64, 128.toByte(), 192.toByte())),
            targetSampleRateHz = 16_000
        )
        assertEquals(8, result.sampleCount)
        assertEquals(16, result.data.size)
        val samples = ByteBuffer.wrap(result.data).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(Short.MIN_VALUE.toInt(), samples.short.toInt())
        repeat(6) { samples.short }
        assertEquals(16_000, result.sampleRateHz)
    }

    @Test
    fun convertsFloatPcmAndClampsOutOfRangeValues() {
        val data = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
            .putFloat(-2f).putFloat(2f).array()
        val result = PcmAudioNormalizer.normalize(
            PcmAudioChunk(0, 0, 16_000, 1, PcmAudioNormalizer.PCM_FLOAT, 0, data)
        )
        val samples = ByteBuffer.wrap(result.data).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(Short.MIN_VALUE.toInt(), samples.short.toInt())
        assertEquals(Short.MAX_VALUE.toInt(), samples.short.toInt())
    }

    @Test
    fun rejectsIncompleteFramesAndUnsupportedEncoding() {
        assertThrows(IllegalArgumentException::class.java) {
            PcmAudioNormalizer.normalize(
                PcmAudioChunk(0, 0, 16_000, 2, PcmAudioNormalizer.PCM_16BIT, 0, byteArrayOf(1, 2, 3))
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            PcmAudioNormalizer.normalize(
                PcmAudioChunk(0, 0, 16_000, 1, 99, 0, byteArrayOf(0, 0))
            )
        }
    }

    @Test
    fun emptyChunkProducesEmptyNormalizedChunk() {
        val result = PcmAudioNormalizer.normalize(
            PcmAudioChunk(7, 1_000, 44_100, 2, PcmAudioNormalizer.PCM_16BIT, 0, byteArrayOf())
        )
        assertEquals(0, result.sampleCount)
        assertArrayEquals(byteArrayOf(), result.data)
    }
}
