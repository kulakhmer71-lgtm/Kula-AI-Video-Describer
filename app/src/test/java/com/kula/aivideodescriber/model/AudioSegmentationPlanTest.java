package com.kula.aivideodescriber.model;

import org.junit.Test;
import static org.junit.Assert.*;

public class AudioSegmentationPlanTest {
    @Test public void createsOverlappingWindowsWithExactFinalBoundary() {
        AudioSegmentationPlan plan = AudioSegmentationPlan.create(25000, 10000, 2000, 10);
        assertEquals(3, plan.getSegments().size());
        assertEquals(0, plan.getSegments().get(0).getStartMs());
        assertEquals(10000, plan.getSegments().get(0).getEndMs());
        assertEquals(8000, plan.getSegments().get(1).getStartMs());
        assertEquals(18000, plan.getSegments().get(1).getEndMs());
        assertEquals(16000, plan.getSegments().get(2).getStartMs());
        assertEquals(25000, plan.getSegments().get(2).getEndMs());
        assertTrue(plan.isComplete());
    }

    @Test public void marksBudgetTruncationAsIncomplete() {
        AudioSegmentationPlan plan = AudioSegmentationPlan.create(60000, 10000, 1000, 2);
        assertEquals(2, plan.getSegments().size());
        assertFalse(plan.isComplete());
    }

    @Test public void handlesMediaShorterThanOneWindow() {
        AudioSegmentationPlan plan = AudioSegmentationPlan.create(2500, 10000, 1000, 4);
        assertEquals(1, plan.getSegments().size());
        assertEquals(2500, plan.getSegments().get(0).getDurationMs());
        assertTrue(plan.isComplete());
    }

    @Test(expected=IllegalArgumentException.class)
    public void rejectsOverlapEqualToWindow() {
        AudioSegmentationPlan.create(10000, 5000, 5000, 4);
    }

    @Test(expected=IllegalArgumentException.class)
    public void rejectsZeroSegmentBudget() {
        AudioSegmentationPlan.create(10000, 5000, 500, 0);
    }
}
