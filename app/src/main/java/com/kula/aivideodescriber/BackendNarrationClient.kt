package com.kula.aivideodescriber

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Evidence supplied by a future visual/audio analyzer for Khmer narration. */
data class NarrationEvidenceEvent(
    val id: String,
    val startMs: Long,
    val endMs: Long,
    val observation: String,
    val confidence: Double,
    val evidenceNote: String? = null
)

/** HTTPS-only client for composing natural Khmer from already analyzed evidence. */
object BackendNarrationClient {
    fun compose(
        baseUrl: String,
        bearerToken: String,
        events: List<NarrationEvidenceEvent>,
        detail: String,
        consentNoticeVersion: String,
        cloudProcessingConsent: Boolean,
        contextKm: String? = null,
        alreadyNarratedEventIds: List<String> = emptyList(),
        directDescriptionsEnabled: Boolean = true,
        allowExplicitLanguage: Boolean = false
    ): String {
        require(baseUrl.startsWith("https://", ignoreCase = true)) {
            "Backend URL must use HTTPS."
        }
        require(bearerToken.isNotBlank()) { "Backend bearer token is required." }
        require(cloudProcessingConsent) { "Cloud processing consent is required for this request." }
        require(detail in setOf("brief", "balanced", "deep")) { "Unsupported narration detail level." }
        require(events.isNotEmpty() && events.size <= 100) { "Provide between 1 and 100 evidence events." }
        require(events.map { it.id }.toSet().size == events.size) { "Event IDs must be unique." }
        var previousStart = -1L
        events.forEach { event ->
            require(event.id.isNotBlank() && event.id.length <= 64)
            require(event.startMs >= previousStart && event.endMs > event.startMs)
            require(event.observation.isNotBlank() && event.observation.length <= 1200)
            require(event.confidence in 0.0..1.0)
            previousStart = event.startMs
        }

        val eventArray = JSONArray()
        events.forEach { event ->
            val item = JSONObject()
                .put("id", event.id)
                .put("start_ms", event.startMs)
                .put("end_ms", event.endMs)
                .put("observation", event.observation)
                .put("confidence", event.confidence)
            event.evidenceNote?.let { item.put("evidence_note", it) }
            eventArray.put(item)
        }
        val body = JSONObject()
            .put("detail", detail)
            .put("direct_descriptions_enabled", directDescriptionsEnabled)
            .put("allow_explicit_language", allowExplicitLanguage)
            .put("events", eventArray)
            .put("cloud_processing_consent", true)
            .put("consent_notice_version", consentNoticeVersion)
            .put("avoid_repeating", JSONArray(alreadyNarratedEventIds))
        contextKm?.let { body.put("context_km", it) }

        val normalizedBase = baseUrl.trimEnd('/')
        val endpoint = if (normalizedBase.endsWith("/v1/narration/compose")) {
            normalizedBase
        } else {
            "$normalizedBase/v1/narration/compose"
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
            connection.setFixedLengthStreamingMode(bytes.size)
            connection.outputStream.use { it.write(bytes) }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
                ?: throw IllegalStateException("Backend returned HTTP $status without a response body.")
            val response = stream.bufferedReader(Charsets.UTF_8).use { it.readText().take(16_000) }
            if (status !in 200..299) throw IllegalStateException("Backend HTTP $status: $response")
            val result = JSONObject(response)
            check(result.optBoolean("narration_executed")) { "Backend did not confirm narration generation." }
            check(result.optString("target_language") == "km") { "Backend returned an unexpected narration language." }
            return result.getString("narration_km").also {
                check(it.isNotBlank()) { "Backend returned empty Khmer narration." }
            }
        } finally {
            connection.disconnect()
        }
    }
}
