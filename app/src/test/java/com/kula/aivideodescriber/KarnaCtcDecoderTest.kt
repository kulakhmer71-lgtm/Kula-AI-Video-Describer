package com.kula.aivideodescriber

import org.junit.Assert.assertEquals
import org.junit.Test

class KarnaCtcDecoderTest {
    private fun vocabulary(): List<String> =
        List(9_812) { index ->
            when (index) {
                0 -> "<s>"
                1 -> "<pad>"
                2 -> "</s>"
                3 -> "<unk>"
                4 -> "ក"
                5 -> "ខ"
                6 -> "▁"
                7 -> "a"
                else -> "x"
            }
        }

    @Test
    fun collapsesRepeatsAndRemovesBlank() {
        val result = KarnaCtcDecoder.decode(intArrayOf(4, 4, 0, 5, 5), vocabulary())
        assertEquals("កខ", result)
    }

    @Test
    fun blankSeparatesRepeatedCharacters() {
        val result = KarnaCtcDecoder.decode(intArrayOf(4, 0, 4), vocabulary())
        assertEquals("កក", result)
    }

    @Test
    fun convertsSentencePieceSpaceMarker() {
        val result = KarnaCtcDecoder.decode(intArrayOf(4, 6, 7), vocabulary())
        assertEquals("ក a", result)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsTokenOutsideVocabulary() {
        KarnaCtcDecoder.decode(intArrayOf(9_812), vocabulary())
    }
}
