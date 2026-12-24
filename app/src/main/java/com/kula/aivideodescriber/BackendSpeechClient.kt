package com.kula.aivideodescriber

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

/** HTTPS-only client for the backend speech transcription endpoint. */
object BackendSpeechClient {
    fun transcribe(baseUrl: String, bearerToken: String, wavBytes: ByteArray, durationMs: Long, consentNoticeVersion: String): String {
        require(baseUrl.startsWith("https://", ignoreCase = true)) { "Backend URL must use HTTPS." }
        require(bearerToken.isNotBlank()) { "Backend bearer token is required." }
        require(wavBytes.isNotEmpty() && wavBytes.size <= 25_000_000) { "WAV upload must be no larger than 25 MB." }
        val normalizedBase = baseUrl.trimEnd('/')
        val endpoint = if (normalizedBase.endsWith("/v1/speech/transcribe")) normalizedBase else "$normalizedBase/v1/speech/transcribe"
        val boundary = "KulaBoundary-${UUID.randomUUID()}"
        val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20_000
            readTimeout = 150_000
            doOutput = true
            useCaches = false
            setRequestProperty("Authorization", "Bearer $bearerToken")
            setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            setRequestProperty("Accept", "application/json")
        }
        try {
            BufferedOutputStream(connection.outputStream).use { output ->
                fun writeField(name: String, value: String) {
                    output.write("--$boundary\r\n".toByteArray(Charsets.UTF_8))
                    output.write("Content-Disposition: form-data; name=\"$name\"\r\n\r\n".toByteArray(Charsets.UTF_8))
                    output.write(value.toByteArray(Charsets.UTF_8))
                    output.write("\r\n".toByteArray(Charsets.UTF_8))
                }
                writeField("cloud_processing_consent", "true")
                writeField("consent_notice_version", consentNoticeVersion)
                writeField("chunk_start_ms", "0")
                writeField("full_audio_duration_ms", durationMs.toString())
                output.write("--$boundary\r\n".toByteArray(Charsets.UTF_8))
                output.write("Content-Disposition: form-data; name=\"file\"; filename=\"selected-video-audio.wav\"\r\n".toByteArray(Charsets.UTF_8))
                output.write("Content-Type: audio/wav\r\n\r\n".toByteArray(Charsets.UTF_8))
                output.write(wavBytes)
                output.write("\r\n--$boundary--\r\n".toByteArray(Charsets.UTF_8))
            }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
                ?: throw IllegalStateException("Backend returned HTTP $status without a response body.")
            val body = BufferedInputStream(stream).bufferedReader(Charsets.UTF_8).use { it.readText().take(12_000) }
            if (status !in 200..299) throw IllegalStateException("Backend HTTP $status: $body")
            return body
        } finally {
            connection.disconnect()
        }
    }
}