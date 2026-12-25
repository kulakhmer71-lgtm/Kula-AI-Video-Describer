package com.kula.aivideodescriber

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** HTTPS-only client for translating an existing timestamped transcript into Khmer. */
object BackendTranslationClient {
    fun translate(
        baseUrl: String,
        bearerToken: String,
        transcript: JSONObject,
        consentNoticeVersion: String,
        neutralKhmer: Boolean,
        preserveExplicitLanguage: Boolean
    ): String {
        require(baseUrl.startsWith("https://", ignoreCase = true)) { "Backend URL must use HTTPS." }
        require(bearerToken.isNotBlank()) { "Backend bearer token is required." }
        val sourceSegments = transcript.optJSONArray("segments")
            ?: throw IllegalArgumentException("Transcript contains no segments.")
        require(sourceSegments.length() in 1..500) { "Transcript must contain between 1 and 500 segments." }

        val segments = JSONArray()
        for (index in 0 until sourceSegments.length()) {
            val source = sourceSegments.optJSONObject(index)
                ?: throw IllegalArgumentException("Transcript contains an invalid segment.")
            val text = source.optString("text").trim()
            require(text.isNotBlank()) { "Transcript contains an empty segment." }
            val language = source.optString("language", "und").ifBlank { "und" }
            val item = JSONObject()
                .put("id", "segment_$index")
                .put("start_ms", source.getLong("start_ms"))
                .put("end_ms", source.getLong("end_ms"))
                .put("text", text)
                .put("source_language", language)
            source.optString("speaker_id").takeIf { it.isNotBlank() && it != "null" }
                ?.let { item.put("speaker_id", it) }
            segments.put(item)
        }

        val body = JSONObject()
            .put("segments", segments)
            .put("neutral_khmer", neutralKhmer)
            .put("preserve_explicit_language", preserveExplicitLanguage)
            .put("cloud_processing_consent", true)
            .put("consent_notice_version", consentNoticeVersion)
        val normalizedBase = baseUrl.trimEnd('/')
        val endpoint = if (normalizedBase.endsWith("/v1/speech/translate-km")) {
            normalizedBase
        } else {
            "$normalizedBase/v1/speech/translate-km"
        }
        val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20_000
            readTimeout = 120_000
            doOutput = true
            useCaches = false
            setRequestProperty("Authorization", "Bearer $bearerToken")
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("Accept", "application/json")
        }
        try {
            val bytes = body.toString().toByteArray(Charsets.UTF_8)
            require(bytes.size <= 64 * 1024) { "Transcript is too large for one translation request." }
            connection.setFixedLengthStreamingMode(bytes.size)
            connection.outputStream.use { it.write(bytes) }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
                ?: throw IllegalStateException("Backend returned HTTP $status without a response body.")
            val response = stream.bufferedReader(Charsets.UTF_8).use { it.readText().take(16_000) }
            if (status !in 200..299) throw IllegalStateException("Backend HTTP $status: $response")
            val result = JSONObject(response)
            check(result.optBoolean("translation_executed")) { "Backend did not confirm translation." }
            check(result.optString("target_language") == "km") { "Backend returned an unexpected target language." }
            val translated = result.optJSONArray("translations")
                ?: throw IllegalStateException("Backend returned no translated segments.")
            check(translated.length() == sourceSegments.length()) {
                "Backend returned a different number of translated segments."
            }
            for (index in 0 until translated.length()) {
                val item = translated.optJSONObject(index)
                    ?: throw IllegalStateException("Backend returned an invalid translated segment.")
                check(item.optString("id") == "segment_$index") {
                    "Backend changed transcript segment order or identity."
                }
                check(item.optString("translated_text").isNotBlank()) {
                    "Backend returned an empty translated segment."
                }
            }
            return response
        } finally {
            connection.disconnect()
        }
    }
}
