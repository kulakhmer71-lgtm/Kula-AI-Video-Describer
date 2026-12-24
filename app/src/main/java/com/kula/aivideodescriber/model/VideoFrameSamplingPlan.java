package com.kula.aivideodescriber.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Deterministic frame-sampling requests planned from video duration and
 * analyzer-reported timeline events.
 *
 * This is a planning/data component only. It does not decode video frames,
 * detect scene changes, or decide whether an event is true.
 */
public final class VideoFrameSamplingPlan {
    public enum Reason {
        UNIFORM_COVERAGE,
        SCENE_TRANSITION,
        HIGH_PRIORITY_EVENT
    }

    public static final class FrameRequest {
        private final long timestampMs;
        private final List<Reason> reasons;
        private final int priority;

        private FrameRequest(long timestampMs, EnumSet<Reason> reasons, int priority) {
            this.timestampMs = timestampMs;
            this.reasons = Collections.unmodifiableList(new ArrayList<>(reasons));
            this.priority = priority;
        }

        public long getTimestampMs() { return timestampMs; }
        public List<Reason> getReasons() { return reasons; }
        public int getPriority() { return priority; }
    }

    private static final class Candidate {
        private final long timestampMs;
        private final EnumSet<Reason> reasons = EnumSet.noneOf(Reason.class);
        private int priority;

        private Candidate(long timestampMs) {
            this.timestampMs = timestampMs;
        }

        private void add(Reason reason, int candidatePriority) {
            reasons.add(reason);
            priority = Math.max(priority, candidatePriority);
        }

        private FrameRequest freeze() {
            return new FrameRequest(timestampMs, reasons, priority);
        }
    }

    private final long durationMs;
    private final List<FrameRequest> requests;

    private VideoFrameSamplingPlan(long durationMs, List<FrameRequest> requests) {
        this.durationMs = durationMs;
        this.requests = Collections.unmodifiableList(new ArrayList<>(requests));
    }

    /**
     * Plans uniform coverage plus extra samples around known scene transitions
     * and analyzer-reported high-priority events. If the budget is exceeded,
     * higher-priority requests are retained first, then returned chronologically.
     */
    public static VideoFrameSamplingPlan create(VideoTimeline timeline,
                                                long uniformIntervalMs,
                                                long transitionWindowMs,
                                                int maxSamples,
                                                int highPriorityThreshold) {
        if (timeline == null) {
            throw new IllegalArgumentException("timeline must not be null.");
        }
        if (uniformIntervalMs <= 0) {
            throw new IllegalArgumentException("uniformIntervalMs must be positive.");
        }
        if (transitionWindowMs < 0) {
            throw new IllegalArgumentException("transitionWindowMs must not be negative.");
        }
        if (maxSamples <= 0) {
            throw new IllegalArgumentException("maxSamples must be positive.");
        }
        if (highPriorityThreshold < 0 || highPriorityThreshold > 5) {
            throw new IllegalArgumentException("highPriorityThreshold must be between 0 and 5.");
        }

        long durationMs = timeline.getDurationMs();
        Map<Long, Candidate> candidates = new TreeMap<>();

        add(candidates, 0, Reason.UNIFORM_COVERAGE, 1);
        long timestamp = 0;
        while (durationMs - timestamp > uniformIntervalMs) {
            timestamp += uniformIntervalMs;
            add(candidates, timestamp, Reason.UNIFORM_COVERAGE, 1);
        }
        add(candidates, durationMs, Reason.UNIFORM_COVERAGE, 1);

        for (VideoEvent event : timeline.getEvents()) {
            if (event.getKind() == VideoEvent.Kind.SCENE_CHANGE) {
                long before = Math.max(0, event.getStartMs() - transitionWindowMs);
                long after = Math.min(durationMs, safeAdd(event.getStartMs(), transitionWindowMs));
                add(candidates, before, Reason.SCENE_TRANSITION, 5);
                add(candidates, event.getStartMs(), Reason.SCENE_TRANSITION, 5);
                add(candidates, after, Reason.SCENE_TRANSITION, 5);
            }
            if (event.getNarrationPriority() >= highPriorityThreshold) {
                long midpoint = event.getStartMs()
                        + (event.getEndMs() - event.getStartMs()) / 2;
                int priority = Math.max(2, event.getNarrationPriority());
                add(candidates, event.getStartMs(), Reason.HIGH_PRIORITY_EVENT, priority);
                add(candidates, midpoint, Reason.HIGH_PRIORITY_EVENT, priority);
                add(candidates, event.getEndMs(), Reason.HIGH_PRIORITY_EVENT, priority);
            }
        }

        List<Candidate> ranked = new ArrayList<>(candidates.values());
        ranked.sort(Comparator.comparingInt((Candidate item) -> item.priority).reversed()
                .thenComparingLong(item -> item.timestampMs));
        if (ranked.size() > maxSamples) {
            ranked = new ArrayList<>(ranked.subList(0, maxSamples));
        }
        ranked.sort(Comparator.comparingLong(item -> item.timestampMs));

        List<FrameRequest> requests = new ArrayList<>(ranked.size());
        for (Candidate candidate : ranked) {
            requests.add(candidate.freeze());
        }
        return new VideoFrameSamplingPlan(durationMs, requests);
    }

    private static void add(Map<Long, Candidate> candidates, long timestampMs,
                            Reason reason, int priority) {
        Candidate candidate = candidates.get(timestampMs);
        if (candidate == null) {
            candidate = new Candidate(timestampMs);
            candidates.put(timestampMs, candidate);
        }
        candidate.add(reason, priority);
    }

    private static long safeAdd(long value, long increment) {
        if (increment > Long.MAX_VALUE - value) {
            return Long.MAX_VALUE;
        }
        return value + increment;
    }

    public long getDurationMs() { return durationMs; }
    public List<FrameRequest> getRequests() { return requests; }
    public int getSampleCount() { return requests.size(); }
}
