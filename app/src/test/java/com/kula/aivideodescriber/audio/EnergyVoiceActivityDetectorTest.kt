package com.kula.aivideodescriber.audio

import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Test

class EnergyVoiceActivityDetectorTest {
    private fun pcmWindow(
        samples: ShortArray,
        timestampUs: Long = 2_000_000L,
        sampleRateHz: Int = 8_000
    ): PcmAudioWindow {
        val bytes = ByteBuffer.allocate(samples.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        samples.forEach(bytes::putShort)
        return PcmAudioWindow(4, timestampUs, sampleRateHz, samples.size, bytes.array())
    }

    @Test
    fun detectsSpeechLikeRegionWithPreRollPostRollAndTimestamp() {
        val samples = ShortArray(6_000)
        for (index in 400 until 2_000) samples[index] = 5_000
        val result = EnergyVoiceActivityDetector().detect(pcmWindow(samples))

        assertEquals(1, result.regions.size)
        val region = result.regions.single()
        assertEquals(0, region.startSample)
        assertEquals(2_400, region.endSampleExclusive)
        assertEquals(2_000_000L, region.startTimeUs)
        assertEquals(2_300_000L, region.endTimeUs)
        assertTrue(result.analyzedFrameCount > 0)
    }

    @Test
    fun ignoresLowLevelSteadyBackgroundNoise() {
        val samples = ShortArray(8_000) { 100 }
        val result = EnergyVoiceActivityDetector().detect(pcmWindow(samples))
        assertTrue(result.regions.isEmpty())
    }

    @Test
    fun separatesSpeechSegmentsAcrossLongSilence() {
        val samples = ShortArray(12_000)
        for (index in 0 until 1_600) samples[index] = 6_000
        for (index in 5_600 until 7_200) samples[index] = 6_000
        val result = EnergyVoiceActivityDetector().detect(pcmWindow(samples))

        assertEquals(2, result.regions.size)
        assertTrue(result.regions[0].endSampleExclusive < result.regions[1].startSample)
    }

    @Test
    fun emptyWindowReturnsNoSpeech() {
        val result = EnergyVoiceActivityDetector().detect(pcmWindow(shortArrayOf()))
        assertTrue(result.regions.isEmpty())
        assertEquals(0, result.analyzedFrameCount)
    }

    @Test
    fun rejectsMalformedPcmPayload() {
        val malformed = PcmAudioWindow(0, 0, 8_000, 10, byteArrayOf(1))
        assertThrows(IllegalArgumentException::class.java) {
            EnergyVoiceActivityDetector().detect(malformed)
        }
    }
}
