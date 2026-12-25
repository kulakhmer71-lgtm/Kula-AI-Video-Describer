package com.kula.aivideodescriber

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MoveNetMultiPoseDecoderTest {
    private fun output(): FloatArray {
        val values = FloatArray(MoveNetMultiPoseDecoder.EXPECTED_VALUE_COUNT)
        repeat(MoveNetMultiPoseDecoder.MAX_PEOPLE) { person ->
            val base = person * MoveNetMultiPoseDecoder.VALUES_PER_PERSON
            values[base + MoveNetMultiPoseDecoder.BOX_OFFSET] = 0.1f
            values[base + MoveNetMultiPoseDecoder.BOX_OFFSET + 1] = 0.1f
            values[base + MoveNetMultiPoseDecoder.BOX_OFFSET + 2] = 0.9f
            values[base + MoveNetMultiPoseDecoder.BOX_OFFSET + 3] = 0.9f
            values[base + MoveNetMultiPoseDecoder.BOX_OFFSET + 4] = if (person == 0) 0.9f else 0.1f
        }
        return values
    }

    @Test
    fun mapsCocoShouldersWristsAndHipsToCanonicalLandmarks() {
        val values = output()
        val base = 0
        fun setKeypoint(index: Int, y: Float, x: Float, score: Float) {
            val offset = base + index * 3
            values[offset] = y
            values[offset + 1] = x
            values[offset + 2] = score
        }
        setKeypoint(5, 0.30f, 0.40f, 0.95f)
        setKeypoint(6, 0.30f, 0.60f, 0.94f)
        setKeypoint(9, 0.10f, 0.35f, 0.93f)
        setKeypoint(10, 0.50f, 0.65f, 0.92f)
        setKeypoint(11, 0.70f, 0.43f, 0.91f)
        setKeypoint(12, 0.70f, 0.57f, 0.90f)

        val people = MoveNetMultiPoseDecoder.decode(
            values, longArrayOf(1, 6, 56)
        )

        assertEquals(1, people.size)
        val landmarks = people.single().landmarks
        assertEquals(0.30f, landmarks[11]!!.y, 0.0001f)
        assertEquals(0.35f, landmarks[15]!!.x, 0.0001f)
        assertEquals(0.70f, landmarks[23]!!.y, 0.0001f)
        assertNull(landmarks[0])
        assertEquals(0, people.single().detectionIndex)
    }

    @Test
    fun dropsLowConfidencePersonDetections() {
        val values = output()
        values[MoveNetMultiPoseDecoder.BOX_OFFSET + 4] = 0.1f
        val people = MoveNetMultiPoseDecoder.decode(
            values, longArrayOf(1, 6, 56), minPersonConfidence = 0.35f
        )
        assertTrue(people.isEmpty())
    }

    @Test
    fun dropsKeypointsBelowConfidenceThreshold() {
        val values = output()
        val wristOffset = 9 * 3
        values[wristOffset] = 0.2f
        values[wristOffset + 1] = 0.3f
        values[wristOffset + 2] = 0.1f

        val person = MoveNetMultiPoseDecoder.decode(
            values, longArrayOf(1, 6, 56)
        ).single()

        assertNull(person.landmarks[15])
    }

    @Test
    fun mapsLetterboxedCoordinatesBackToOriginalFrame() {
        val values = output()
        values[5 * 3] = 0.5f
        values[5 * 3 + 1] = 0.5f
        values[5 * 3 + 2] = 0.95f
        val transform = MoveNetMultiPoseDecoder.CoordinateTransform(
            inputWidth = 256,
            inputHeight = 256,
            resizedWidth = 256,
            resizedHeight = 128,
            padLeft = 0,
            padTop = 64
        )

        val person = MoveNetMultiPoseDecoder.decode(
            values,
            longArrayOf(1, 6, 56),
            coordinateTransform = transform
        ).single()

        assertEquals(0.5f, person.landmarks[11]!!.x, 0.0001f)
        assertEquals(0.0f, person.landmarks[11]!!.y, 0.0001f)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsUnexpectedOutputShape() {
        MoveNetMultiPoseDecoder.decode(output(), longArrayOf(1, 1, 17, 3))
    }

    @Test
    fun rejectsInvalidBoundingBoxes() {
        val values = output()
        values[MoveNetMultiPoseDecoder.BOX_OFFSET + 2] = 0.05f
        val people = MoveNetMultiPoseDecoder.decode(
            values, longArrayOf(1, 6, 56)
        )
        assertTrue(people.isEmpty())
    }
}
