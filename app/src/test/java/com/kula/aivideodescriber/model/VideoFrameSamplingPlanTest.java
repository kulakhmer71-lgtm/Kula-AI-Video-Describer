package com.kula.aivideodescriber.model;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.*;

public class VideoFrameSamplingPlanTest {
    private VideoEvent event(String id, long start, long end, VideoEvent.Kind kind, int priority) {
        return new VideoEvent(id, start, end, kind, "Observed " + id,
                null, Collections.singletonList("evidence-" + id), 0.9,
                null, null, priority);
    }

    @Test
    public void plansUniformCoverageIncludingVideoEndpoints() {
        VideoTimeline timeline = VideoTimeline.create(10000,
                Collections.<VideoEvent>emptyList());

        VideoFrameSamplingPlan plan = VideoFrameSamplingPlan.create(
                timeline, 3000, 500, 20, 4);

        assertEquals(Arrays.asList(0L, 3000L, 6000L, 9000L, 10000L),
                timestamps(plan.getRequests()));
    }

    @Test
    public void addsSamplesAroundSceneTransitionsAndMergesReasons() {
        VideoTimeline timeline = VideoTimeline.create(10000,
                Collections.singletonList(event("cut", 5000, 5000,
                        VideoEvent.Kind.SCENE_CHANGE, 1)));

        VideoFrameSamplingPlan plan = VideoFrameSamplingPlan.create(
                timeline, 10000, 400, 20, 4);

        assertEquals(Arrays.asList(0L, 4600L, 5000L, 5400L, 10000L),
                timestamps(plan.getRequests()));
        VideoFrameSamplingPlan.FrameRequest transition = plan.getRequests().get(2);
        assertTrue(transition.getReasons().contains(
                VideoFrameSamplingPlan.Reason.SCENE_TRANSITION));
        assertFalse(transition.getReasons().contains(
                VideoFrameSamplingPlan.Reason.UNIFORM_COVERAGE));
        assertEquals(5, transition.getPriority());
    }

    @Test
    public void prioritizesHighPriorityEventSamplesWhenBudgetIsLimited() {
        VideoTimeline timeline = VideoTimeline.create(10000,
                Collections.singletonList(event("important", 4000, 6000,
                        VideoEvent.Kind.ACTION, 5)));

        VideoFrameSamplingPlan plan = VideoFrameSamplingPlan.create(
                timeline, 1000, 250, 4, 4);

        assertEquals(4, plan.getSampleCount());
        assertTrue(timestamps(plan.getRequests()).contains(4000L));
        assertTrue(timestamps(plan.getRequests()).contains(5000L));
        assertTrue(timestamps(plan.getRequests()).contains(6000L));
        assertChronological(plan.getRequests());
    }

    @Test
    public void deduplicatesRequestsAtSameTimestamp() {
        VideoTimeline timeline = VideoTimeline.create(5000,
                Collections.singletonList(event("cut", 2500, 2500,
                        VideoEvent.Kind.SCENE_CHANGE, 5)));

        VideoFrameSamplingPlan plan = VideoFrameSamplingPlan.create(
                timeline, 2500, 0, 20, 4);

        assertEquals(3, plan.getSampleCount());
        assertEquals(Arrays.asList(0L, 2500L, 5000L), timestamps(plan.getRequests()));
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsZeroUniformInterval() {
        VideoFrameSamplingPlan.create(VideoTimeline.create(1000,
                Collections.<VideoEvent>emptyList()), 0, 0, 10, 4);
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsInvalidPriorityThreshold() {
        VideoFrameSamplingPlan.create(VideoTimeline.create(1000,
                Collections.<VideoEvent>emptyList()), 100, 0, 10, 6);
    }

    @Test(expected = UnsupportedOperationException.class)
    public void requestsAreImmutable() {
        VideoFrameSamplingPlan plan = VideoFrameSamplingPlan.create(
                VideoTimeline.create(1000, Collections.<VideoEvent>emptyList()),
                500, 0, 10, 4);
        plan.getRequests().clear();
    }

    private List<Long> timestamps(List<VideoFrameSamplingPlan.FrameRequest> requests) {
        java.util.ArrayList<Long> result = new java.util.ArrayList<>();
        for (VideoFrameSamplingPlan.FrameRequest request : requests) {
            result.add(request.getTimestampMs());
        }
        return result;
    }

    private void assertChronological(List<VideoFrameSamplingPlan.FrameRequest> requests) {
        long previous = -1;
        for (VideoFrameSamplingPlan.FrameRequest request : requests) {
            assertTrue(request.getTimestampMs() >= previous);
            previous = request.getTimestampMs();
        }
    }
}
