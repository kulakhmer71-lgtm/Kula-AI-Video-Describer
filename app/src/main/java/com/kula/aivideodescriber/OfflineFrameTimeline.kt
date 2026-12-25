package com.kula.aivideodescriber

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.graphics.Bitmap
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Extracts a bounded chronological set of video frames and optionally runs the
 * installed on-device Khmer OCR model on each sample. This is visual text
 * extraction, not semantic recognition of people, actions, or scene meaning.
 */
object OfflineFrameTimeline {
    data class Entry(
        val timestampMs: Long,
        val recognizedText: String,
        val textLineCount: Int,
        val visualChangePercent: Int,
        val possibleSceneChange: Boolean
    )

    data class Result(
        val durationMs: Long,
        val sampleIntervalMs: Long,
        val entries: List<Entry>,
        val ocrWasAvailable: Boolean,
        val wasTruncated: Boolean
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
            if (wasTruncated) {
                append(context.getString(R.string.offline_timeline_truncated))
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
                if (index > 0) {
                    append(context.getString(
                        if (entry.possibleSceneChange) R.string.offline_timeline_scene_change
                        else R.string.offline_timeline_visual_change,
                        entry.visualChangePercent
                    ))
                    append("\n")
                }
            }
            append("\n")
            append(context.getString(R.string.offline_timeline_limitations))
        }
    }

    private fun visualSignature(bitmap: Bitmap): FloatArray {
        val sample = Bitmap.createScaledBitmap(bitmap, 32, 32, true)
        try {
            val pixels = IntArray(32 * 32)
            sample.getPixels(pixels, 0, 32, 0, 0, 32, 32)
            val signature = FloatArray(pixels.size * 3)
            pixels.forEachIndexed { index, color ->
                signature[index * 3] = ((color shr 16) and 0xff) / 255f
                signature[index * 3 + 1] = ((color shr 8) and 0xff) / 255f
                signature[index * 3 + 2] = (color and 0xff) / 255f
            }
            return signature
        } finally {
            if (sample !== bitmap) sample.recycle()
        }
    }

    /** Returns changed-pixel fraction and average normalized RGB difference. */
    private fun compareSignatures(previous: FloatArray, current: FloatArray): Pair<Float, Float> {
        require(previous.size == current.size)
        var changed = 0
        var totalDifference = 0f
        val pixelCount = previous.size / 3
        for (pixel in 0 until pixelCount) {
            val offset = pixel * 3
            val difference = (
                kotlin.math.abs(previous[offset] - current[offset]) +
                kotlin.math.abs(previous[offset + 1] - current[offset + 1]) +
                kotlin.math.abs(previous[offset + 2] - current[offset + 2])
            ) / 3f
            totalDifference += difference
            if (difference >= 0.18f) changed++
        }
        return (changed.toFloat() / pixelCount) to (totalDifference / pixelCount)
    }

    fun analyze(
        context: Context,
        uri: Uri,
        sampleIntervalMs: Long = 5_000L,
        maxFrames: Int = 60
    ): Result {
        require(sampleIntervalMs in 1_000L..30_000L)
        require(maxFrames in 1..120)

        val retriever = MediaMetadataRetriever()
        var ocr: OfflineKhmerOcrEngine? = null
        val entries = ArrayList<Entry>()
        var previousSignature: FloatArray? = null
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
                var changePercent = 0
                var possibleSceneChange = false
                if (frame != null) {
                    try {
                        val signature = visualSignature(frame)
                        previousSignature?.let { previous ->
                            val metrics = compareSignatures(previous, signature)
                            changePercent = (metrics.first * 100f).roundToInt().coerceIn(0, 100)
                            possibleSceneChange = metrics.first >= 0.42f && metrics.second >= 0.20f
                        }
                        previousSignature = signature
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
                entries += Entry(timestamp, recognized, lineCount, changePercent, possibleSceneChange)
                timestamp += sampleIntervalMs
            }
            val wasTruncated = entries.size >= maxFrames &&
                (entries.lastOrNull()?.timestampMs?.plus(sampleIntervalMs) ?: 0L) < durationMs
            return Result(durationMs, sampleIntervalMs, entries, ocrAvailable, wasTruncated)
        } finally {
            runCatching { ocr?.close() }
            runCatching { retriever.release() }
        }
    }
}
