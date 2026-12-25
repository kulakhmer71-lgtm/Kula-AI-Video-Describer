package com.kula.aivideodescriber

import org.junit.Assert.assertEquals
import org.junit.Test

class NetraTranslationTextTest {
    @Test
    fun normalizesEnglishToNfcLowercaseAndSingleSpaces() {
        assertEquals("hello, how are you?", NetraTranslationText.normalizeEnglishSource("  HELLO,   how are you?  "))
    }

    @Test
    fun identifiesKhmerSegmentsToAvoidTranslatingThemAgain() {
        assertEquals(true, NetraTranslationText.isPredominantlyKhmer("សួស្តី ពិភពលោក"))
        assertEquals(false, NetraTranslationText.isPredominantlyKhmer("Hello, how are you?"))
    }

    @Test
    fun removesOnlyInsertedSpacesBetweenKhmerLetters() {
        assertEquals(
            "សួស្តីពិភពលោក!",
            NetraTranslationText.desegmentKhmer("សួស្តី ពិភពលោក!")
        )
    }

    @Test
    fun preservesSpacesBetweenKhmerAndLatinText() {
        assertEquals(
            "សួស្តី friend",
            NetraTranslationText.desegmentKhmer("សួស្តី friend")
        )
    }
}
