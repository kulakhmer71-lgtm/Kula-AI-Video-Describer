package com.kula.aivideodescriber

/**
 * Decodes the documented MoveNet MultiPose [1, 6, 56] output into the
 * canonical landmark indices consumed by OfflinePoseMovementAnalyzer.
 *
 * This class does not run ONNX inference, resize/crop frames, or assign person
 * identities. Those responsibilities stay in the model adapter and temporal
 * tracker. Coordinates are normalized y/x values in the original image frame.
 */
object MoveNetMultiPoseDecoder {
    const val MAX_PEOPLE = 6
    const val VALUES_PER_PERSON = 56
    const val KEYPOINT_COUNT = 17
    const val VALUES_PER_KEYPOINT = 3
    const val BOX_OFFSET = 51
    const val EXPECTED_VALUE_COUNT = MAX_PEOPLE * VALUES_PER_PERSON

    data class BoundingBox(
        val top: Float,
        val left: Float,
        val bottom: Float,
        val right: Float,
        val confidence: Float
    )

    data class DetectedPerson(
        val detectionIndex: Int,
        val landmarks: List<OfflinePoseMovementAnalyzer.Landmark?>,
        val boundingBox: BoundingBox,
        val confidence: Float
    )

    /** Reverses aspect-preserving resize and centered padding back to source pixels. */
    data class CoordinateTransform(
        val inputWidth: Int,
        val inputHeight: Int,
        val resizedWidth: Int,
        val resizedHeight: Int,
        val padLeft: Int,
        val padTop: Int
    ) {
        init {
            require(inputWidth > 0 && inputHeight > 0)
            require(resizedWidth > 0 && resizedHeight > 0)
            require(padLeft >= 0 && padTop >= 0)
            require(padLeft + resizedWidth <= inputWidth)
            require(padTop + resizedHeight <= inputHeight)
        }

        fun mapX(normalizedX: Float): Float =
            ((normalizedX * inputWidth - padLeft) / resizedWidth).coerceIn(0f, 1f)

        fun mapY(normalizedY: Float): Float =
            ((normalizedY * inputHeight - padTop) / resizedHeight).coerceIn(0f, 1f)
    }

    /**
     * The ONNX output is row-major [1, 6, 56]. Each row contains 17 triples
     * (y, x, score), followed by (yMin, xMin, yMax, xMax, boxScore).
     */
    fun decode(
        values: FloatArray,
        shape: LongArray,
        minPersonConfidence: Float = 0.35f,
        minKeypointConfidence: Float = 0.25f,
        coordinateTransform: CoordinateTransform? = null
    ): List<DetectedPerson> {
        require(minPersonConfidence in 0f..1f)
        require(minKeypointConfidence in 0f..1f)
        require(shape.contentEquals(longArrayOf(1L, MAX_PEOPLE.toLong(), VALUES_PER_PERSON.toLong()))) {
            "Unexpected MoveNet MultiPose output shape."
        }
        require(values.size == EXPECTED_VALUE_COUNT) {
            "Unexpected MoveNet MultiPose output value count."
        }

        return (0 until MAX_PEOPLE).mapNotNull { personIndex ->
            val base = personIndex * VALUES_PER_PERSON
            val boxConfidence = values[base + BOX_OFFSET + 4]
            if (!boxConfidence.isFinite() || boxConfidence < minPersonConfidence) {
                return@mapNotNull null
            }

            val rawTop = values[base + BOX_OFFSET]
            val rawLeft = values[base + BOX_OFFSET + 1]
            val rawBottom = values[base + BOX_OFFSET + 2]
            val rawRight = values[base + BOX_OFFSET + 3]
            if (!rawTop.isFinite() || !rawLeft.isFinite() ||
                !rawBottom.isFinite() || !rawRight.isFinite() ||
                rawBottom <= rawTop || rawRight <= rawLeft
            ) {
                return@mapNotNull null
            }
            val box = BoundingBox(
                top = (coordinateTransform?.mapY(rawTop) ?: rawTop).coerceIn(0f, 1f),
                left = (coordinateTransform?.mapX(rawLeft) ?: rawLeft).coerceIn(0f, 1f),
                bottom = (coordinateTransform?.mapY(rawBottom) ?: rawBottom).coerceIn(0f, 1f),
                right = (coordinateTransform?.mapX(rawRight) ?: rawRight).coerceIn(0f, 1f),
                confidence = boxConfidence.coerceIn(0f, 1f)
            )
            if (box.bottom <= box.top || box.right <= box.left) {
                return@mapNotNull null
            }

            val landmarks = MutableList<OfflinePoseMovementAnalyzer.Landmark?>(33) { null }
            COCO_TO_MEDIAPIPE.forEach { (cocoIndex, mediapipeIndex) ->
                val offset = base + cocoIndex * VALUES_PER_KEYPOINT
                val y = values[offset]
                val x = values[offset + 1]
                val score = values[offset + 2]
                if (x.isFinite() && y.isFinite() && score.isFinite() &&
                    score >= minKeypointConfidence
                ) {
                    landmarks[mediapipeIndex] =
                        OfflinePoseMovementAnalyzer.Landmark(
                            x = (coordinateTransform?.mapX(x) ?: x).coerceIn(0f, 1f),
                            y = (coordinateTransform?.mapY(y) ?: y).coerceIn(0f, 1f),
                            visibility = score.coerceIn(0f, 1f),
                            presence = score.coerceIn(0f, 1f)
                        )
                }
            }

            DetectedPerson(
                detectionIndex = personIndex,
                landmarks = landmarks,
                boundingBox = box,
                confidence = box.confidence
            )
        }
    }

    /**
     * COCO-17 order to the subset of MediaPipe-33 indices currently used by
     * the temporal reducer: shoulders, elbows, wrists, and hips.
     */
    private val COCO_TO_MEDIAPIPE = mapOf(
        5 to 11,  // left shoulder
        6 to 12,  // right shoulder
        7 to 13,  // left elbow
        8 to 14,  // right elbow
        9 to 15,  // left wrist
        10 to 16, // right wrist
        11 to 23, // left hip
        12 to 24  // right hip
    )
}
