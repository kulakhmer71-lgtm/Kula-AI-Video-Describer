package com.kula.aivideodescriber

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.graphics.Bitmap
import java.util.Locale

/**
 * Extracts a bounded chronological set of video frames and optionally runs the
 * installed on-device Khmer OCR model on each sample. This is visual text
 * extraction, not semantic recognition of people, actions, or scene meaning.
 */
object OfflineFrameTimeline {
    data class Entry(
        val timestampMs: Long,
        val recognizedText: String,
        val textLineCount: Int
    )

    data class Result(
        val durationMs: Long,
        val sampleIntervalMs: Long,
        val entries: List<Entry>,
        val ocrWasAvailable: Boolean
    ) {
        fun toLocalizedText(context: Context): String = buildString {
            append(context.getString(
                R.string.offline_timeline_summary,
                entries.size,
                sampleIntervalMs / 1000L
            ))
            append("\n")
            if (!ocrWasAvailable) {
                append(context.getString(R.string.offline_timeline_ocr_unavailable))
                append("\n")
            }
            entries.forEachIndexed { index, entry ->
                append(context.getString(
                    R.string.offline_timeline_frame,
                    index + 1,
                    String.format(Locale.ROOT, "%.1f", entry.timestampMs / 1000.0)
                ))
                append("\n")
                append(
                    entry.recognizedText.ifBlank {
                        context.getString(R.string.offline_timeline_no_text)
                    }
                )
                append("\n")
            }
            append("\n")
            append(context.getString(R.string.offline_timeline_limitations))
        }
    }

    fun analyze(
        context: Context,
        uri: Uri,
        sampleIntervalMs: Long = 3_000L,
        maxFrames: Int = 40
    ): Result {
        require(sampleIntervalMs in 1_000L..30_000L)
        require(maxFrames in 1..120)

        val retriever = MediaMetadataRetriever()
        var ocr: OfflineKhmerOcrEngine? = null
        val entries = ArrayList<Entry>()
        try {
            retriever.setDataSource(context, uri)
            val durationMs = retriever.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_DURATION
            )?.toLongOrNull()?.coerceAtLeast(0L)
                ?: throw IllegalStateException("Could not read video duration.")
            val ocrAvailable = OfflineOcrModelStore.isInstalled(context)
            if (ocrAvailable) ocr = OfflineKhmerOcrEngine(context)

            var timestamp = 0L
            while (timestamp < durationMs && entries.size < maxFrames) {
                val frame: Bitmap? = retriever.getFrameAtTime(
                    timestamp * 1_000L,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                )
                var recognized = ""
                var lineCount = 0
                if (frame != null) {
                    try {
                        if (ocr != null) {
                            val lines = ocr.recognize(
                                frame,
                                maxLines = 30,
                                minRecognitionConfidence = 0.65f
                            )
                            lineCount = lines.size
                            recognized = lines.joinToString("\n") { it.text }
                        }
                    } finally {
                        frame.recycle()
                    }
                }
                entries += Entry(timestamp, recognized, lineCount)
                timestamp += sampleIntervalMs
            }
            return Result(durationMs, sampleIntervalMs, entries, ocrAvailable)
        } finally {
            runCatching { ocr?.close() }
            runCatching { retriever.release() }
        }
    }
}
