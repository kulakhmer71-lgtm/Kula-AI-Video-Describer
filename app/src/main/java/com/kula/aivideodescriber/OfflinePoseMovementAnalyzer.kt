package com.kula.aivideodescriber

import kotlin.math.hypot

/**
 * Converts timestamped pose landmarks into conservative arm-position events.
 *
 * This is a temporal reducer, not a pose detector. A pose provider must supply
 * stable person track IDs and MediaPipe-compatible landmark indices. Two or
 * more consecutive valid samples are required to confirm each transition.
 */
object OfflinePoseMovementAnalyzer {
    const val LEFT_SHOULDER = 11
    const val RIGHT_SHOULDER = 12
    const val LEFT_WRIST = 15
    const val RIGHT_WRIST = 16
    const val LEFT_HIP = 23
    const val RIGHT_HIP = 24

    private const val RAISED_THRESHOLD = 0.18f
    private const val LOWERED_THRESHOLD = 0.08f

    data class Landmark(
        val x: Float,
        val y: Float,
        val visibility: Float = 1f,
        val presence: Float = 1f
    ) {
        fun isUsable(minConfidence: Float): Boolean =
            x.isFinite() && y.isFinite() &&
                visibility.isFinite() && presence.isFinite() &&
                visibility >= minConfidence && presence >= minConfidence
    }

    /** One detected person in one frame. trackId must come from a pose tracker. */
    data class PoseFrame(
        val timestampMs: Long,
        val trackId: String,
        val landmarks: List<Landmark?>
    )

    enum class EventType {
        LEFT_ARM_RAISED,
        LEFT_ARM_LOWERED,
        RIGHT_ARM_RAISED,
        RIGHT_ARM_LOWERED
    }

    data class MovementEvent(
        val trackId: String,
        val type: EventType,
        val startedAtMs: Long,
        val confirmedAtMs: Long,
        val confidence: Float
    )

    private data class ArmSample(
        val relativeHeight: Float,
        val confidence: Float
    )

    private data class PendingTransition(
        val raised: Boolean,
        val startedAtMs: Long,
        val count: Int,
        val confidence: Float
    )

    private data class ArmState(
        var stableRaised: Boolean? = null,
        var pending: PendingTransition? = null
    )

    /**
     * Analyze each supplied person track independently. The caller is
     * responsible for using VIDEO-mode pose tracking and stable track IDs.
     */
    fun analyze(
        frames: List<PoseFrame>,
        minConfidence: Float = 0.55f,
        requiredConsecutiveSamples: Int = 2
    ): List<MovementEvent> {
        require(minConfidence in 0f..1f)
        require(requiredConsecutiveSamples >= 2)
        if (frames.isEmpty()) return emptyList()

        return frames.asSequence()
            .filter { it.timestampMs >= 0L && it.trackId.isNotBlank() }
            .groupBy { it.trackId }
            .flatMap { (trackId, trackFrames) ->
                analyzeTrack(
                    trackId,
                    trackFrames.sortedBy { it.timestampMs },
                    minConfidence,
                    requiredConsecutiveSamples
                )
            }
            .sortedWith(compareBy<MovementEvent> { it.confirmedAtMs }.thenBy { it.trackId })
    }

    private fun analyzeTrack(
        trackId: String,
        frames: List<PoseFrame>,
        minConfidence: Float,
        requiredSamples: Int
    ): List<MovementEvent> {
        val events = mutableListOf<MovementEvent>()
        var lastTimestamp = -1L
        val left = ArmState()
        val right = ArmState()

        frames.forEach { frame ->
            // Duplicate or out-of-order timestamps cannot confirm a transition.
            if (frame.timestampMs <= lastTimestamp) return@forEach
            lastTimestamp = frame.timestampMs

            reduceArm(
                trackId, frame.timestampMs, left,
                armSample(frame, LEFT_SHOULDER, LEFT_WRIST, minConfidence),
                EventType.LEFT_ARM_RAISED, EventType.LEFT_ARM_LOWERED,
                requiredSamples, events
            )
            reduceArm(
                trackId, frame.timestampMs, right,
                armSample(frame, RIGHT_SHOULDER, RIGHT_WRIST, minConfidence),
                EventType.RIGHT_ARM_RAISED, EventType.RIGHT_ARM_LOWERED,
                requiredSamples, events
            )
        }
        return events
    }

    private fun armSample(
        frame: PoseFrame,
        shoulderIndex: Int,
        wristIndex: Int,
        minConfidence: Float
    ): ArmSample? {
        fun point(index: Int): Landmark? =
            frame.landmarks.getOrNull(index)?.takeIf { it.isUsable(minConfidence) }

        val shoulder = point(shoulderIndex) ?: return null
        val wrist = point(if (shoulderIndex == LEFT_SHOULDER) LEFT_WRIST else RIGHT_WRIST)
            ?: return null
        val leftShoulder = point(LEFT_SHOULDER) ?: return null
        val rightShoulder = point(RIGHT_SHOULDER) ?: return null
        val leftHip = point(LEFT_HIP) ?: return null
        val rightHip = point(RIGHT_HIP) ?: return null

        val shoulderCenterX = (leftShoulder.x + rightShoulder.x) / 2f
        val shoulderCenterY = (leftShoulder.y + rightShoulder.y) / 2f
        val hipCenterX = (leftHip.x + rightHip.x) / 2f
        val hipCenterY = (leftHip.y + rightHip.y) / 2f
        val torsoLength = hypot(
            (shoulderCenterX - hipCenterX).toDouble(),
            (shoulderCenterY - hipCenterY).toDouble()
        ).toFloat()
        if (!torsoLength.isFinite() || torsoLength < 0.05f) return null

        val confidence = minOf(
            shoulder.visibility, shoulder.presence,
            wrist.visibility, wrist.presence,
            leftShoulder.visibility, leftShoulder.presence,
            rightShoulder.visibility, rightShoulder.presence,
            leftHip.visibility, leftHip.presence,
            rightHip.visibility, rightHip.presence
        )
        return ArmSample(
            relativeHeight = (shoulder.y - wrist.y) / torsoLength,
            confidence = confidence
        )
    }

    private fun reduceArm(
        trackId: String,
        timestampMs: Long,
        state: ArmState,
        sample: ArmSample?,
        raisedEvent: EventType,
        loweredEvent: EventType,
        requiredSamples: Int,
        events: MutableList<MovementEvent>
    ) {
        if (sample == null) {
            // An occluded joint interrupts a streak; it is not a lowered arm.
            state.pending = null
            return
        }

        val stable = state.stableRaised
        if (stable == null) {
            // Establish a baseline without inventing an event at clip start.
            state.stableRaised = sample.relativeHeight >= RAISED_THRESHOLD
            return
        }

        val candidate = when {
            !stable && sample.relativeHeight >= RAISED_THRESHOLD -> true
            stable && sample.relativeHeight <= LOWERED_THRESHOLD -> false
            else -> stable // hysteresis prevents threshold jitter
        }
        if (candidate == stable) {
            state.pending = null
            return
        }

        val pending = state.pending
        val next = if (pending?.raised == candidate) {
            pending.copy(
                count = pending.count + 1,
                confidence = minOf(pending.confidence, sample.confidence)
            )
        } else {
            PendingTransition(candidate, timestampMs, 1, sample.confidence)
        }
        state.pending = next

        if (next.count >= requiredSamples) {
            events += MovementEvent(
                trackId = trackId,
                type = if (candidate) raisedEvent else loweredEvent,
                startedAtMs = next.startedAtMs,
                confirmedAtMs = timestampMs,
                confidence = next.confidence
            )
            state.stableRaised = candidate
            state.pending = null
        }
    }
}
