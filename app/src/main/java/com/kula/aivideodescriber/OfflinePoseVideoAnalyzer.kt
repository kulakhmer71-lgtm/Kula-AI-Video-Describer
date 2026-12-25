package com.kula.aivideodescriber

import android.content.Context
import android.net.Uri
import com.kula.aivideodescriber.model.VideoFrameSamplingPlan
import com.kula.aivideodescriber.video.AndroidVideoFrameExtractor
import java.util.concurrent.CancellationException

/**
 * Bounded offline pose-to-movement pipeline for an existing sampling plan.
 *
 * It connects Android frame extraction -> MoveNet multi-person inference ->
 * conservative track association -> temporal arm raise/lower events. It does
 * not yet fuse SmolVLM scene context, ASR, OCR, or Khmer narration.
 */
class OfflinePoseVideoAnalyzer(
    private val maxFrames: Int = DEFAULT_MAX_FRAMES,
    private val maxFrameEdgePixels: Int = DEFAULT_MAX_FRAME_EDGE_PIXELS
) {
    data class Progress(
        val completedFrames: Int,
        val requestedFrames: Int,
        val timestampMs: Long,
        val detectedPeople: Int
    )

    data class Result(
        val durationMs: Long,
        val requestedFrames: Int,
        val analyzedFrames: Int,
        val failedFrames: Int,
        val distinctPersonTracks: Int,
        val movementEvents: List<OfflinePoseMovementAnalyzer.MovementEvent>,
        val cancelled: Boolean
    )

    init {
        require(maxFrames in 1..AndroidVideoFrameExtractor.HARD_MAX_FRAMES)
        require(maxFrameEdgePixels in 128..AndroidVideoFrameExtractor.HARD_MAX_EDGE_PIXELS)
    }

    /**
     * Run on a worker thread. The selected video stays on-device.
     * The caller must install the verified model before invoking this method.
     */
    fun analyze(
        context: Context,
        videoUri: Uri,
        plan: VideoFrameSamplingPlan,
        isCancelled: () -> Boolean = { false },
        onProgress: (Progress) -> Unit = {}
    ): Result {
        if (isCancelled()) throw CancellationException("Offline pose analysis was cancelled.")
        check(OfflineMoveNetModelStore.isInstalled(context)) {
            "The verified offline MoveNet model is not installed."
        }

        val tracker = MoveNetPoseTrackAssociator()
        val poseFrames = ArrayList<OfflinePoseMovementAnalyzer.PoseFrame>()
        var processedFrames = 0
        val extractor = AndroidVideoFrameExtractor(
            maxFrames = maxFrames,
            maxEdgePixels = maxFrameEdgePixels
        )

        OfflineMoveNetPoseEngine(context).use { engine ->
            val summary = extractor.extract(
                context = context,
                videoUri = videoUri,
                plan = plan,
                shouldContinue = { !isCancelled() }
            ) { timestampMs, bitmap ->
                if (isCancelled()) {
                    throw CancellationException("Offline pose analysis was cancelled.")
                }
                val tracked = engine.detectAndTrack(bitmap, timestampMs, tracker)
                processedFrames++
                poseFrames.addAll(tracked)
                onProgress(
                    Progress(
                        completedFrames = processedFrames,
                        requestedFrames = minOf(plan.sampleCount, maxFrames),
                        timestampMs = timestampMs,
                        detectedPeople = tracked.size
                    )
                )
            }

            if (isCancelled() || summary.cancelled) {
                throw CancellationException("Offline pose analysis was cancelled.")
            }

            val events = OfflinePoseMovementAnalyzer.analyze(poseFrames)
            return Result(
                durationMs = plan.durationMs,
                requestedFrames = summary.requestedFrames,
                analyzedFrames = summary.deliveredFrames,
                failedFrames = summary.failedFrames,
                distinctPersonTracks = poseFrames.map { it.trackId }.distinct().size,
                movementEvents = events,
                cancelled = summary.cancelled
            )
        }
    }

    companion object {
        const val DEFAULT_MAX_FRAMES = 24
        const val DEFAULT_MAX_FRAME_EDGE_PIXELS = 512
    }
}
