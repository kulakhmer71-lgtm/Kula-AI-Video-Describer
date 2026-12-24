package com.kula.aivideodescriber

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KhmerCtcDecoderTest {
    @Test
    fun collapsesRepeatsAndRemovesBlank() {
        // Classes: blank, ក, ខ
        val values = floatArrayOf(
            0.1f, 0.8f, 0.1f,
            0.1f, 0.9f, 0.0f,
            0.9f, 0.05f, 0.05f,
            0.1f, 0.1f, 0.8f
        )
        val result = KhmerCtcDecoder.decode(values, 4, 3, listOf("ក", "ខ"))
        assertEquals("កខ", result.text)
        assertTrue(result.confidence >= 0.8f)
    }

    @Test
    fun blankSeparatesRepeatedCharacters() {
        // ក, blank, ក must decode as កក, not ក.
        val values = floatArrayOf(
            0.0f, 1.0f,
            1.0f, 0.0f,
            0.0f, 1.0f
        )
        val result = KhmerCtcDecoder.decode(values, 3, 2, listOf("ក"))
        assertEquals("កក", result.text)
    }

    @Test
    fun appendsSpaceToDictionary() {
        assertEquals(listOf("ក", "ខ", " "), KhmerCtcDecoder.readCharset("ក\nខ\n"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsMismatchedClassCount() {
        KhmerCtcDecoder.decode(floatArrayOf(0.5f, 0.5f), 1, 2, listOf("ក", "ខ"))
    }
}
