package com.kula.aivideodescriber

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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
                8 -> "។"
                9 -> "!"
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

    @Test
    fun timedDecoderSplitsAtKhmerSentencePunctuationAndMapsFrameTimes() {
        val result = KarnaCtcDecoder.decodeTimed(
            frameTokenIds = intArrayOf(4, 4, 0, 8, 0, 5, 9),
            vocabulary = vocabulary(),
            sampleOffset = 0,
            frameOffset = 0,
            sampleRateHz = 16_000,
            convolutionLayers = listOf(Triple(3, 160, 1)),
            maxSampleExclusive = 16_000
        )

        assertEquals(2, result.size)
        assertEquals("ក។", result[0].text)
        assertEquals("ខ!", result[1].text)
        assertTrue(result[0].startMs <= result[0].endMs)
        assertTrue(result[0].endMs <= result[1].startMs)
        assertTrue(result[1].endMs <= 1_000L)
    }

    @Test
    fun timedDecoderRetainsTrailingTextWithoutPunctuation() {
        val result = KarnaCtcDecoder.decodeTimed(
            frameTokenIds = intArrayOf(4, 0, 5),
            vocabulary = vocabulary(),
            sampleOffset = 0,
            frameOffset = 0,
            sampleRateHz = 16_000,
            convolutionLayers = listOf(Triple(3, 2, 1)),
            maxSampleExclusive = 16_000
        )
        assertEquals(1, result.size)
        assertEquals("កខ", result.single().text)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsTokenOutsideVocabulary() {
        KarnaCtcDecoder.decode(intArrayOf(9_812), vocabulary())
    }
}
