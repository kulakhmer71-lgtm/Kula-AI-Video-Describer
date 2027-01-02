package com.kula.audiodubbing.core.logging

import android.content.Context
import android.net.Uri
import java.io.File
import java.time.Instant

/**
 * Small, private diagnostic log. It stores event metadata only (never API keys,
 * transcript text, or raw audio) and retains the most recent hour.
 */
object AppLogRepository {
    private const val FILE_NAME = "kula-audio-dubbing.log"
    private const val RETENTION_MS = 60L * 60L * 1000L
    private const val MAX_BYTES = 512L * 1024L
    @Volatile private var lastPruneAt = 0L

    private fun logFile(context: Context): File {
        val directory = File(context.applicationContext.filesDir, "diagnostics")
        if (!directory.exists()) directory.mkdirs()
        return File(directory, FILE_NAME)
    }

    @Synchronized
    fun record(context: Context, type: String, event: String, detail: String = "") {
        try {
            val file = logFile(context)
            val now = System.currentTimeMillis()
            if (now - lastPruneAt >= 60_000L) {
                prune(file)
                lastPruneAt = now
            }
            val safeType = clean(type)
            val safeEvent = clean(event)
            val safeDetail = clean(detail).take(500)
            val line = "ts=${System.currentTimeMillis()} time=${Instant.now()} TYPE=$safeType EVENT=$safeEvent detail=$safeDetail\n"
            file.appendText(line, Charsets.UTF_8)
            if (file.length() > MAX_BYTES) {
                val retained = file.readLines(Charsets.UTF_8).takeLast(1500)
                file.writeText(retained.joinToString("\n", postfix = if (retained.isEmpty()) "" else "\n"), Charsets.UTF_8)
            }
        } catch (_: Exception) {
            // Diagnostics must never interrupt audio capture or playback.
        }
    }

    @Synchronized
    fun read(context: Context): String {
        return try {
            val file = logFile(context)
            prune(file)
            if (file.exists()) file.readText(Charsets.UTF_8).ifBlank { "No diagnostic events yet." }
            else "No diagnostic events yet."
        } catch (e: Exception) {
            "Unable to read diagnostic log: ${e.javaClass.simpleName}"
        }
    }

    @Synchronized
    fun clear(context: Context) {
        try {
            logFile(context).writeText("", Charsets.UTF_8)
            record(context, "USER", "LOG_CLEARED", "A new diagnostic log has started")
        } catch (_: Exception) {
        }
    }

    @Synchronized
    fun export(context: Context, uri: Uri): Boolean {
        return try {
            val content = read(context)
            context.contentResolver.openOutputStream(uri)?.use { output ->
                output.write(content.toByteArray(Charsets.UTF_8))
                output.flush()
            } ?: return false
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun prune(file: File) {
        if (!file.exists()) return
        val cutoff = System.currentTimeMillis() - RETENTION_MS
        val retained = file.readLines(Charsets.UTF_8).filter { line ->
            val timestamp = Regex("""ts=(\d+)""").find(line)?.groupValues?.getOrNull(1)?.toLongOrNull()
            timestamp != null && timestamp >= cutoff
        }
        file.writeText(retained.joinToString("\n", postfix = if (retained.isEmpty()) "" else "\n"), Charsets.UTF_8)
    }

    private fun clean(value: String): String = value
        .replace("\n", " ")
        .replace("\r", " ")
        .replace("|", "/")
}
