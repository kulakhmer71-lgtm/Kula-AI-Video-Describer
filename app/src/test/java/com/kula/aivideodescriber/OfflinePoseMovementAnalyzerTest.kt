package com.kula.aivideodescriber

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflinePoseMovementAnalyzerTest {
    private fun frame(
        timestampMs: Long,
        leftWristY: Float,
        rightWristY: Float = 0.55f,
        trackId: String = "person-1",
        wristVisibility: Float = 1f
    ): OfflinePoseMovementAnalyzer.PoseFrame {
        val points = MutableList<OfflinePoseMovementAnalyzer.Landmark?>(33) { null }
        fun put(index: Int, x: Float, y: Float, visibility: Float = 1f) {
            points[index] = OfflinePoseMovementAnalyzer.Landmark(
                x = x, y = y, visibility = visibility, presence = visibility
            )
        }
        put(11, 0.40f, 0.40f)
        put(12, 0.60f, 0.40f)
        put(15, 0.35f, leftWristY, wristVisibility)
        put(16, 0.65f, rightWristY)
        put(23, 0.43f, 0.80f)
        put(24, 0.57f, 0.80f)
        return OfflinePoseMovementAnalyzer.PoseFrame(timestampMs, trackId, points)
    }

    @Test
    fun confirmsArmRaiseOnlyAfterTwoConsecutiveSamples() {
        val events = OfflinePoseMovementAnalyzer.analyze(
            listOf(frame(0, 0.55f), frame(1_000, 0.20f), frame(2_000, 0.20f))
        )

        assertEquals(1, events.size)
        assertEquals(OfflinePoseMovementAnalyzer.EventType.LEFT_ARM_RAISED, events.single().type)
        assertEquals(1_000L, events.single().startedAtMs)
        assertEquals(2_000L, events.single().confirmedAtMs)
    }

    @Test
    fun ignoresOneSampleArmPositionSpike() {
        val events = OfflinePoseMovementAnalyzer.analyze(
            listOf(frame(0, 0.55f), frame(1_000, 0.20f), frame(2_000, 0.55f))
        )

        assertTrue(events.isEmpty())
    }

    @Test
    fun detectsLoweringAfterRaisedBaselinePersists() {
        val events = OfflinePoseMovementAnalyzer.analyze(
            listOf(frame(0, 0.20f), frame(1_000, 0.20f), frame(2_000, 0.55f), frame(3_000, 0.55f))
        )

        assertEquals(1, events.size)
        assertEquals(OfflinePoseMovementAnalyzer.EventType.LEFT_ARM_LOWERED, events.single().type)
        assertEquals(2_000L, events.single().startedAtMs)
        assertEquals(3_000L, events.single().confirmedAtMs)
    }

    @Test
    fun lowConfidenceJointBreaksPendingTransition() {
        val events = OfflinePoseMovementAnalyzer.analyze(
            listOf(
                frame(0, 0.55f),
                frame(1_000, 0.20f),
                frame(2_000, 0.20f, wristVisibility = 0.2f),
                frame(3_000, 0.20f)
            )
        )

        assertTrue(events.isEmpty())
    }

    @Test
    fun keepsEventsSeparatedByPersonTrackId() {
        val events = OfflinePoseMovementAnalyzer.analyze(
            listOf(
                frame(0, 0.55f, trackId = "person-a"),
                frame(1_000, 0.20f, trackId = "person-a"),
                frame(2_000, 0.20f, trackId = "person-a"),
                frame(0, 0.55f, trackId = "person-b"),
                frame(1_000, 0.55f, trackId = "person-b")
            )
        )

        assertEquals(1, events.size)
        assertEquals("person-a", events.single().trackId)
    }
}
