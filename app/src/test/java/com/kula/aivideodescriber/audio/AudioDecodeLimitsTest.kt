package com.kula.aivideodescriber.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class AudioDecodeLimitsTest {

    @Test
    fun defaultLimitsAreBounded() {
        val limits = AudioDecodeLimits()
        assertEquals(30 * 60 * 1000L, limits.maxDurationMs)
        assertEquals(500_000, limits.maxInputPackets)
        assertEquals(512L * 1024 * 1024, limits.maxCompressedBytes)
        assertEquals(4 * 1024 * 1024, limits.maxCompressedPacketBytes)
        assertEquals(500_000, limits.maxOutputChunks)
        assertEquals(1024L * 1024 * 1024, limits.maxPcmBytes)
    }

    @Test
    fun rejectsInvalidDurationAndPacketCounts() {
        assertThrows(IllegalArgumentException::class.java) {
            AudioDecodeLimits(maxDurationMs = 0)
        }
        assertThrows(IllegalArgumentException::class.java) {
            AudioDecodeLimits(maxInputPackets = 0)
        }
        assertThrows(IllegalArgumentException::class.java) {
            AudioDecodeLimits(maxOutputChunks = 0)
        }
    }

    @Test
    fun rejectsCompressedPacketAboveByteBudget() {
        assertThrows(IllegalArgumentException::class.java) {
            AudioDecodeLimits(maxCompressedBytes = 128 * 1024L, maxCompressedPacketBytes = 256 * 1024)
        }
    }

    @Test
    fun rejectsPcmChunkAboveByteBudget() {
        assertThrows(IllegalArgumentException::class.java) {
            AudioDecodeLimits(maxPcmBytes = 128 * 1024L, maxPcmChunkBytes = 256 * 1024)
        }
    }

    @Test
    fun rejectsNonPositiveIdleLimit() {
        assertThrows(IllegalArgumentException::class.java) {
            AudioDecodeLimits(maxIdlePolls = 0)
        }
    }
}
