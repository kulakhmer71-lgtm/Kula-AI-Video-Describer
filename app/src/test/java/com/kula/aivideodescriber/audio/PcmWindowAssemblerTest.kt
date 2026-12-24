package com.kula.aivideodescriber.audio

import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class PcmWindowAssemblerTest {
    private fun chunk(index: Int, startUs: Long, samples: Int, value: Short = 1): NormalizedPcmChunk {
        val bytes = ByteBuffer.allocate(samples * 2).order(ByteOrder.LITTLE_ENDIAN)
        repeat(samples) { bytes.putShort(value) }
        return NormalizedPcmChunk(index, startUs, 1_000, 1, samples, bytes.array())
    }

    @Test
    fun emitsOverlappingWindowsAcrossInputChunkBoundaries() {
        val assembler = PcmWindowAssembler(
            sampleRateHz = 1_000,
            windowDurationMs = 1_000,
            overlapDurationMs = 200,
            continuityToleranceMs = 5
        )
        assertEquals(0, assembler.accept(chunk(0, 0, 600)).size)
        val windows = assembler.accept(chunk(1, 600_000, 600))
        assertEquals(1, windows.size)
        assertEquals(0, windows[0].index)
        assertEquals(0L, windows[0].presentationTimeUs)
        assertEquals(1_000, windows[0].sampleCount)
        assertEquals(2_000, windows[0].data.size)
        val tail = assembler.flush()
        assertNotNull(tail)
        assertEquals(800_000L, tail!!.presentationTimeUs)
        assertEquals(400, tail.sampleCount)
    }

    @Test
    fun resetsAtLargeTimestampGapInsteadOfJoiningUnrelatedAudio() {
        val assembler = PcmWindowAssembler(
            sampleRateHz = 1_000,
            windowDurationMs = 1_000,
            overlapDurationMs = 0,
            continuityToleranceMs = 10
        )
        assembler.accept(chunk(0, 0, 500))
        assertEquals(0, assembler.accept(chunk(1, 2_000_000, 500)).size)
        val tail = assembler.flush()
        assertNotNull(tail)
        assertEquals(2_000_000L, tail!!.presentationTimeUs)
        assertEquals(500, tail.sampleCount)
    }

    @Test
    fun acceptsSmallTimestampRoundingDifferences() {
        val assembler = PcmWindowAssembler(
            sampleRateHz = 1_000,
            windowDurationMs = 1_000,
            overlapDurationMs = 0,
            continuityToleranceMs = 5
        )
        assembler.accept(chunk(0, 0, 500))
        assertEquals(1, assembler.accept(chunk(1, 503_000, 500)).size)
    }

    @Test
    fun flushAndResetHandlePartialAndEmptyStreams() {
        val assembler = PcmWindowAssembler(
            sampleRateHz = 1_000,
            windowDurationMs = 1_000,
            overlapDurationMs = 200
        )
        assertNull(assembler.flush())
        assembler.accept(chunk(0, 100_000, 300))
        assertEquals(300, assembler.flush()!!.sampleCount)
        assembler.accept(chunk(1, 1_000_000, 300))
        assembler.reset()
        assertNull(assembler.flush())
    }

    @Test
    fun rejectsWrongFormatAndMalformedPayload() {
        val assembler = PcmWindowAssembler(sampleRateHz = 1_000, windowDurationMs = 1_000)
        val wrongRate = chunk(0, 0, 10).copy(sampleRateHz = 2_000)
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            assembler.accept(wrongRate)
        }
        val malformed = chunk(0, 0, 10).copy(data = byteArrayOf(1))
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            assembler.accept(malformed)
        }
    }
}
