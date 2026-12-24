package com.kula.aivideodescriber.video

import android.content.Context
import android.os.Build
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.kula.aivideodescriber.model.VideoFrameSamplingPlan

/**
 * Bounded, timestamp-aware frame extraction for a previously validated sampling plan.
 *
 * Frames are delivered one at a time; the receiver owns each bitmap and must recycle
 * it after analysis. No frame is written to disk by this class.
 */
class AndroidVideoFrameExtractor(
    private val maxFrames: Int = DEFAULT_MAX_FRAMES,
    private val maxEdgePixels: Int = DEFAULT_MAX_EDGE_PIXELS,
) {
    data class ExtractionSummary(
        val requestedFrames: Int,
        val deliveredFrames: Int,
        val failedFrames: Int,
        val cancelled: Boolean,
    )

    init {
        require(maxFrames in 1..HARD_MAX_FRAMES) { "maxFrames must be between 1 and $HARD_MAX_FRAMES." }
        require(maxEdgePixels in 128..HARD_MAX_EDGE_PIXELS) {
            "maxEdgePixels must be between 128 and $HARD_MAX_EDGE_PIXELS."
        }
    }

    /**
     * Extracts at most [maxFrames] samples in chronological order.
     *
     * [onFrame] receives a downscaled bitmap and its source timestamp. The caller
     * must recycle the bitmap before returning. Returning false from [shouldContinue]
     * cancels extraction cleanly between frames.
     */
    fun extract(
        context: Context,
        videoUri: Uri,
        plan: VideoFrameSamplingPlan,
        shouldContinue: () -> Boolean = { true },
        onFrame: (timestampMs: Long, bitmap: Bitmap) -> Unit,
    ): ExtractionSummary {
        val requests = plan.requests
            .asSequence()
            .filter { it.timestampMs in 0..plan.durationMs }
            .distinctBy { it.timestampMs }
            .sortedBy { it.timestampMs }
            .take(maxFrames)
            .toList()

        if (requests.isEmpty()) {
            return ExtractionSummary(0, 0, 0, cancelled = false)
        }

        val retriever = MediaMetadataRetriever()
        var delivered = 0
        var failed = 0
        var cancelled = false

        try {
            retriever.setDataSource(context, videoUri)
            val durationMs = retriever.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_DURATION
            )?.toLongOrNull()?.coerceAtLeast(0L)

            for (request in requests) {
                if (!shouldContinue()) {
                    cancelled = true
                    break
                }
                if (durationMs != null && request.timestampMs > durationMs) {
                    failed++
                    continue
                }

                val frame = try {
                    val timestampUs = if (request.timestampMs > Long.MAX_VALUE / 1_000L) {
                        Long.MAX_VALUE
                    } else {
                        request.timestampMs * 1_000L
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                        val sourceWidth = retriever.extractMetadata(
                            MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH
                        )?.toIntOrNull()?.coerceAtLeast(1) ?: maxEdgePixels
                        val sourceHeight = retriever.extractMetadata(
                            MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT
                        )?.toIntOrNull()?.coerceAtLeast(1) ?: maxEdgePixels
                        val scale = minOf(
                            1f,
                            maxEdgePixels.toFloat() / maxOf(sourceWidth, sourceHeight).toFloat(),
                        )
                        val targetWidth = (sourceWidth * scale).toInt().coerceAtLeast(1)
                        val targetHeight = (sourceHeight * scale).toInt().coerceAtLeast(1)
                        retriever.getScaledFrameAtTime(
                            timestampUs,
                            MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                            targetWidth,
                            targetHeight,
                        )
                    } else {
                        retriever.getFrameAtTime(
                            timestampUs,
                            MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                        )
                    }
                } catch (_: RuntimeException) {
                    null
                }

                if (frame == null) {
                    failed++
                    continue
                }

                val bounded = downscale(frame)
                try {
                    onFrame(request.timestampMs, bounded)
                    delivered++
                } finally {
                    if (!bounded.isRecycled) bounded.recycle()
                }
            }
        } finally {
            runCatching { retriever.release() }
        }

        return ExtractionSummary(
            requestedFrames = requests.size,
            deliveredFrames = delivered,
            failedFrames = failed,
            cancelled = cancelled,
        )
    }

    private fun downscale(source: Bitmap): Bitmap {
        val largestEdge = maxOf(source.width, source.height)
        if (largestEdge <= maxEdgePixels) return source

        val scale = maxEdgePixels.toFloat() / largestEdge.toFloat()
        val width = (source.width * scale).toInt().coerceAtLeast(1)
        val height = (source.height * scale).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(source, width, height, true)
        if (scaled !== source && !source.isRecycled) source.recycle()
        return scaled
    }

    companion object {
        const val DEFAULT_MAX_FRAMES = 24
        const val HARD_MAX_FRAMES = 96
        const val DEFAULT_MAX_EDGE_PIXELS = 960
        const val HARD_MAX_EDGE_PIXELS = 1920
    }
}
