package com.kula.aivideodescriber

import org.junit.Assert.assertEquals
import org.junit.Test

class OfflineKhmerOcrRecognizerTest {
    @Test
    fun usesUpstreamSquareAndWideBuckets() {
        assertEquals(64 to 64, OfflineKhmerOcrRecognizer.inputSizeFor(80, 80))
        assertEquals(96 to 48, OfflineKhmerOcrRecognizer.inputSizeFor(190, 100))
        assertEquals(144 to 48, OfflineKhmerOcrRecognizer.inputSizeFor(300, 100))
        assertEquals(192 to 48, OfflineKhmerOcrRecognizer.inputSizeFor(390, 100))
    }

    @Test
    fun capsVeryWideLineRatioAtTwenty() {
        assertEquals(960 to 48, OfflineKhmerOcrRecognizer.inputSizeFor(3000, 100))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsEmptyLine() {
        OfflineKhmerOcrRecognizer.inputSizeFor(0, 20)
    }
}
