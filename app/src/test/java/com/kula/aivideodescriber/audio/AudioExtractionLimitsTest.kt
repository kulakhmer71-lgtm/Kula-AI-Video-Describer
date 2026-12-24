package com.kula.aivideodescriber.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class AudioExtractionLimitsTest {

    @Test
    fun defaultLimitsAreBounded() {
        val limits = AudioExtractionLimits()
        assertEquals(30 * 60 * 1000L, limits.maxDurationMs)
        assertEquals(500_000, limits.maxPackets)
        assertEquals(512L * 1024 * 1024, limits.maxTotalBytes)
        assertEquals(4 * 1024 * 1024, limits.maxPacketBytes)
    }

    @Test
    fun rejectsInvalidDuration() {
        assertThrows(IllegalArgumentException::class.java) {
            AudioExtractionLimits(maxDurationMs = 0)
        }
    }

    @Test
    fun rejectsPacketLimitBelowOne() {
        assertThrows(IllegalArgumentException::class.java) {
            AudioExtractionLimits(maxPackets = 0)
        }
    }

    @Test
    fun rejectsPacketLargerThanTotalByteBudget() {
        assertThrows(IllegalArgumentException::class.java) {
            AudioExtractionLimits(maxTotalBytes = 128 * 1024L, maxPacketBytes = 256 * 1024)
        }
    }

    @Test
    fun rejectsPacketBufferTooSmallForSafeExtraction() {
        assertThrows(IllegalArgumentException::class.java) {
            AudioExtractionLimits(maxPacketBytes = 1024)
        }
    }
}
