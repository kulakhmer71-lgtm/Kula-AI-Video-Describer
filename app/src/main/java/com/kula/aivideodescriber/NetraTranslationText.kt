package com.kula.aivideodescriber

import java.text.Normalizer
import java.util.Locale

object NetraTranslationText {
    fun normalizeEnglishSource(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFC)
            .replace(Regex("\\s+"), " ")
            .trim()
            .lowercase(Locale.ROOT)

    fun desegmentKhmer(text: String): String {
        val khmer = "ក-៿᧠-᧿"
        return Regex("(?<=[$khmer]) +(?=[$khmer])")
            .replace(text, "")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}
