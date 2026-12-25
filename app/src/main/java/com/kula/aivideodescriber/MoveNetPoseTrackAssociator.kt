package com.kula.aivideodescriber

import kotlin.math.hypot
import kotlin.math.max

/**
 * Conservative frame-to-frame association for MoveNet MultiPose detections.
 *
 * Tracks are linked only when the best match is also the mutual best match
 * and is sufficiently better than alternatives. Ambiguous crossings start a
 * new track instead of silently attributing one person's motion to another.
 * This is a lightweight IoU/center-distance tracker, not a learned identity
 * or re-identification model.
 */
class MoveNetPoseTrackAssociator(
    private val maxTrackGapMs: Long = 1_500L,
    private val minimumSimilarity: Float = 0.30f,
    private val ambiguityMargin: Float = 0.12f
) {
    private data class Track(
        val id: String,
        var timestampMs: Long,
        var box: MoveNetMultiPoseDecoder.BoundingBox
    )

    private data class PairScore(
        val detectionIndex: Int,
        val trackId: String,
        val score: Float
    )

    private val tracks = linkedMapOf<String, Track>()
    private var nextTrackNumber = 1
    private var lastTimestampMs = -1L

    init {
        require(maxTrackGapMs > 0L)
        require(minimumSimilarity in 0f..1f)
        require(ambiguityMargin in 0f..1f)
    }

    @Synchronized
    fun associate(
        timestampMs: Long,
        detections: List<MoveNetMultiPoseDecoder.DetectedPerson>
    ): List<OfflinePoseMovementAnalyzer.PoseFrame> {
        require(timestampMs >= 0L)
        require(timestampMs > lastTimestampMs) {
            "Pose frames must be supplied in strictly increasing timestamp order."
        }
        lastTimestampMs = timestampMs

        tracks.entries.removeAll { (_, track) ->
            timestampMs - track.timestampMs > maxTrackGapMs
        }

        val activeTracks = tracks.values.toList()
        val scores = buildList {
            detections.forEachIndexed { detectionIndex, detection ->
                activeTracks.forEach { track ->
                    val score = similarity(detection.boundingBox, track.box)
                    if (score >= minimumSimilarity) {
                        add(PairScore(detectionIndex, track.id, score))
                    }
                }
            }
        }

        val detectionChoices = scores.groupBy { it.detectionIndex }.mapValues { (_, items) ->
            items.sortedByDescending { it.score }
        }
        val trackChoices = scores.groupBy { it.trackId }.mapValues { (_, items) ->
            items.sortedByDescending { it.score }
        }

        val accepted = mutableMapOf<Int, String>()
        val ambiguousTrackIds = mutableSetOf<String>()
        detectionChoices.forEach { (detectionIndex, choices) ->
            val best = choices.firstOrNull() ?: return@forEach
            val second = choices.getOrNull(1)
            if (second != null && best.score - second.score < ambiguityMargin) {
                // The detection could belong to either track. Retire both so
                // neither can later be incorrectly reattached after a crossing.
                ambiguousTrackIds += choices.map { it.trackId }
                return@forEach
            }
            val reverse = trackChoices[best.trackId].orEmpty()
            val reverseBest = reverse.firstOrNull() ?: return@forEach
            val reverseSecond = reverse.getOrNull(1)
            if (reverseBest.detectionIndex != detectionIndex) return@forEach
            if (reverseSecond != null &&
                reverseBest.score - reverseSecond.score < ambiguityMargin
            ) {
                ambiguousTrackIds += best.trackId
                return@forEach
            }
            accepted[detectionIndex] = best.trackId
        }

        if (ambiguousTrackIds.isNotEmpty()) {
            ambiguousTrackIds.forEach { tracks.remove(it) }
            accepted.entries.removeAll { it.value in ambiguousTrackIds }
        }

        return detections.mapIndexed { index, detection ->
            val trackId = accepted[index] ?: "person-${nextTrackNumber++}"
            val existing = tracks[trackId]
            if (existing == null) {
                tracks[trackId] = Track(trackId, timestampMs, detection.boundingBox)
            } else {
                existing.timestampMs = timestampMs
                existing.box = detection.boundingBox
            }
            OfflinePoseMovementAnalyzer.PoseFrame(
                timestampMs = timestampMs,
                trackId = trackId,
                landmarks = detection.landmarks
            )
        }
    }

    @Synchronized
    fun reset() {
        tracks.clear()
        nextTrackNumber = 1
        lastTimestampMs = -1L
    }

    private fun similarity(
        a: MoveNetMultiPoseDecoder.BoundingBox,
        b: MoveNetMultiPoseDecoder.BoundingBox
    ): Float {
        val intersectionWidth = (minOf(a.right, b.right) - max(a.left, b.left)).coerceAtLeast(0f)
        val intersectionHeight = (minOf(a.bottom, b.bottom) - max(a.top, b.top)).coerceAtLeast(0f)
        val intersection = intersectionWidth * intersectionHeight
        val areaA = (a.right - a.left).coerceAtLeast(0f) * (a.bottom - a.top).coerceAtLeast(0f)
        val areaB = (b.right - b.left).coerceAtLeast(0f) * (b.bottom - b.top).coerceAtLeast(0f)
        val union = areaA + areaB - intersection
        val iou = if (union > 0f) intersection / union else 0f

        val centerAX = (a.left + a.right) / 2f
        val centerAY = (a.top + a.bottom) / 2f
        val centerBX = (b.left + b.right) / 2f
        val centerBY = (b.top + b.bottom) / 2f
        val centerDistance = hypot(
            (centerAX - centerBX).toDouble(),
            (centerAY - centerBY).toDouble()
        ).toFloat()
        val scale = max(
            hypot((a.right - a.left).toDouble(), (a.bottom - a.top).toDouble()).toFloat(),
            hypot((b.right - b.left).toDouble(), (b.bottom - b.top).toDouble()).toFloat()
        ).coerceAtLeast(0.05f)
        val centerSimilarity = (1f - centerDistance / scale).coerceIn(0f, 1f)
        return (0.7f * iou + 0.3f * centerSimilarity).coerceIn(0f, 1f)
    }
}
