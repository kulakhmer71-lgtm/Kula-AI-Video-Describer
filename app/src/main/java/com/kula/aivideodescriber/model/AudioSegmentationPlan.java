package com.kula.aivideodescriber.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Deterministic bounded audio-window plan for downstream decoding/ASR/diarization.
 * It describes timestamps only; it does not read or decode media bytes.
 */
public final class AudioSegmentationPlan {
    public static final class Segment {
        private final int index;
        private final long startMs;
        private final long endMs;

        private Segment(int index, long startMs, long endMs) {
            this.index = index;
            this.startMs = startMs;
            this.endMs = endMs;
        }
        public int getIndex() { return index; }
        public long getStartMs() { return startMs; }
        public long getEndMs() { return endMs; }
        public long getDurationMs() { return endMs - startMs; }
    }

    private final long mediaDurationMs;
    private final long targetSegmentDurationMs;
    private final long overlapMs;
    private final List<Segment> segments;
    private final boolean complete;

    private AudioSegmentationPlan(long mediaDurationMs, long targetSegmentDurationMs,
            long overlapMs, List<Segment> segments, boolean complete) {
        this.mediaDurationMs = mediaDurationMs;
        this.targetSegmentDurationMs = targetSegmentDurationMs;
        this.overlapMs = overlapMs;
        this.segments = Collections.unmodifiableList(new ArrayList<>(segments));
        this.complete = complete;
    }

    public static AudioSegmentationPlan create(long mediaDurationMs,
            long targetSegmentDurationMs, long overlapMs, int maxSegments) {
        if (mediaDurationMs <= 0) throw new IllegalArgumentException("mediaDurationMs must be positive.");
        if (targetSegmentDurationMs <= 0) throw new IllegalArgumentException("targetSegmentDurationMs must be positive.");
        if (overlapMs < 0 || overlapMs >= targetSegmentDurationMs) {
            throw new IllegalArgumentException("overlapMs must be non-negative and smaller than target segment duration.");
        }
        if (maxSegments <= 0) throw new IllegalArgumentException("maxSegments must be positive.");

        List<Segment> result = new ArrayList<>();
        long stepMs = targetSegmentDurationMs - overlapMs;
        long startMs = 0;
        while (startMs < mediaDurationMs && result.size() < maxSegments) {
            long remaining = mediaDurationMs - startMs;
            long endMs = remaining <= targetSegmentDurationMs
                    ? mediaDurationMs : startMs + targetSegmentDurationMs;
            result.add(new Segment(result.size(), startMs, endMs));
            if (endMs == mediaDurationMs) break;
            startMs += stepMs;
        }
        boolean complete = !result.isEmpty()
                && result.get(result.size() - 1).getEndMs() == mediaDurationMs;
        return new AudioSegmentationPlan(mediaDurationMs, targetSegmentDurationMs,
                overlapMs, result, complete);
    }

    public long getMediaDurationMs() { return mediaDurationMs; }
    public long getTargetSegmentDurationMs() { return targetSegmentDurationMs; }
    public long getOverlapMs() { return overlapMs; }
    public List<Segment> getSegments() { return segments; }
    public boolean isComplete() { return complete; }
}
