package com.kula.aivideodescriber.audio

import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class PcmTimelineAssemblerTest {
    private fun chunk(index: Int, timeUs: Long, vararg samples: Int): NormalizedPcmChunk {
        val bytes = ByteBuffer.allocate(samples.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        samples.forEach { bytes.putShort(it.toShort()) }
        return NormalizedPcmChunk(index, timeUs, 8_000, 1, samples.size, bytes.array())
    }

    @Test
    fun insertsSilenceForTimestampGap() {
        val assembler = PcmTimelineAssembler(8_000, 64)
        assembler.append(chunk(0, 0, 100, 200))
        assembler.append(chunk(1, 500_000, 300, 400))
        val result = ByteBuffer.wrap(assembler.toByteArray()).order(ByteOrder.LITTLE_ENDIAN)
        assertArrayEquals(
            shortArrayOf(100, 200, 0, 0, 0, 0, 300, 400),
            ShortArray(result.remaining() / 2) { result.short }
        )
    }

    @Test
    fun trimsOverlappingSamplesInsteadOfDuplicatingThem() {
        val assembler = PcmTimelineAssembler(8_000, 32)
        assembler.append(chunk(0, 0, 10, 20, 30, 40))
        assembler.append(chunk(1, 250_000, 30, 40, 50, 60))
        val result = ByteBuffer.wrap(assembler.toByteArray()).order(ByteOrder.LITTLE_ENDIAN)
        assertArrayEquals(shortArrayOf(10, 20, 30, 40, 50, 60),
            ShortArray(result.remaining() / 2) { result.short })
    }

    @Test
    fun enforcesMaximumOutputSizeIncludingInsertedSilence() {
        val assembler = PcmTimelineAssembler(8_000, 8)
        assembler.append(chunk(0, 0, 1, 2))
        assertThrows(IllegalArgumentException::class.java) {
            assembler.append(chunk(1, 500_000, 3, 4))
        }
    }
}
