package com.kula.aivideodescriber

import java.text.Normalizer
import java.util.Locale

object NetraTranslationText {
    fun normalizeEnglishSource(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFC)
            .replace(Regex("\\s+"), " ")
            .trim()
            .lowercase(Locale.ROOT)

    fun isPredominantlyKhmer(text: String): Boolean {
        var khmerCount = 0
        var latinCount = 0
        text.codePoints().forEach { codePoint ->
            when {
                codePoint in 0x1780..0x17FF || codePoint in 0x19E0..0x19FF -> khmerCount++
                Character.isLetter(codePoint) && Character.UnicodeScript.of(codePoint) == Character.UnicodeScript.LATIN ->
                    latinCount++
            }
        }
        return khmerCount > 0 && khmerCount >= latinCount
    }

    fun desegmentKhmer(text: String): String {
        val khmer = "ក-៿᧠-᧿"
        return Regex("(?<=[$khmer]) +(?=[$khmer])")
            .replace(text, "")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}
