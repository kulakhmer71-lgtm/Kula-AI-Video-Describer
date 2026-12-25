package com.kula.aivideodescriber

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class MoveNetPoseTrackAssociatorTest {
    private fun person(
        index: Int,
        left: Float,
        top: Float = 0.1f,
        right: Float = left + 0.2f,
        bottom: Float = 0.7f
    ) = MoveNetMultiPoseDecoder.DetectedPerson(
        detectionIndex = index,
        landmarks = List(33) { null },
        boundingBox = MoveNetMultiPoseDecoder.BoundingBox(
            top, left, bottom, right, 0.95f
        ),
        confidence = 0.95f
    )

    @Test
    fun preservesTrackWhenPersonMovesSlightly() {
        val tracker = MoveNetPoseTrackAssociator()
        val first = tracker.associate(0L, listOf(person(0, 0.10f))).single()
        val next = tracker.associate(500L, listOf(person(0, 0.12f))).single()

        assertEquals(first.trackId, next.trackId)
    }

    @Test
    fun associatesTwoSeparatedPeopleIndependently() {
        val tracker = MoveNetPoseTrackAssociator()
        val first = tracker.associate(
            0L, listOf(person(0, 0.08f), person(1, 0.68f))
        )
        val next = tracker.associate(
            500L, listOf(person(0, 0.10f), person(1, 0.66f))
        )

        assertEquals(first[0].trackId, next[0].trackId)
        assertEquals(first[1].trackId, next[1].trackId)
        assertNotEquals(next[0].trackId, next[1].trackId)
    }

    @Test
    fun ambiguousDetectionStartsNewTrackInsteadOfGuessingIdentity() {
        val tracker = MoveNetPoseTrackAssociator()
        tracker.associate(0L, listOf(person(0, 0.30f), person(1, 0.30f)))
        val next = tracker.associate(500L, listOf(person(0, 0.30f)))

        assertEquals("person-3", next.single().trackId)
    }

    @Test
    fun expiredTrackIsNotReusedAfterLongGap() {
        val tracker = MoveNetPoseTrackAssociator(maxTrackGapMs = 1_000L)
        val first = tracker.associate(0L, listOf(person(0, 0.10f))).single()
        val next = tracker.associate(1_500L, listOf(person(0, 0.10f))).single()

        assertNotEquals(first.trackId, next.trackId)
    }

    @Test
    fun ambiguousTracksAreRetiredAndNewTrackRemainsStable() {
        val tracker = MoveNetPoseTrackAssociator()
        tracker.associate(0L, listOf(person(0, 0.30f), person(1, 0.30f)))
        val afterAmbiguity = tracker.associate(500L, listOf(person(0, 0.30f))).single()
        val nextFrame = tracker.associate(1_000L, listOf(person(0, 0.30f))).single()

        assertEquals("person-3", afterAmbiguity.trackId)
        assertEquals(afterAmbiguity.trackId, nextFrame.trackId)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsNonIncreasingFrameTimestamps() {
        val tracker = MoveNetPoseTrackAssociator()
        tracker.associate(500L, listOf(person(0, 0.10f)))
        tracker.associate(500L, listOf(person(0, 0.10f)))
    }
}
