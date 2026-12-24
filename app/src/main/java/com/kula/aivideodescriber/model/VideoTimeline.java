package com.kula.aivideodescriber.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Validated chronological view of the events extracted from one video.
 * This class organizes evidence; it does not infer facts or merge events.
 */
public final class VideoTimeline {
    private static final Comparator<VideoEvent> CHRONOLOGICAL_ORDER =
            Comparator.comparingLong(VideoEvent::getStartMs)
                    .thenComparingLong(VideoEvent::getEndMs)
                    .thenComparing(VideoEvent::getId);

    private final long durationMs;
    private final List<VideoEvent> events;

    private VideoTimeline(long durationMs, List<VideoEvent> events) {
        this.durationMs = durationMs;
        this.events = events;
    }

    public static VideoTimeline create(long durationMs, List<VideoEvent> sourceEvents) {
        if (durationMs < 0) {
            throw new IllegalArgumentException("durationMs must not be negative.");
        }
        if (sourceEvents == null) {
            throw new IllegalArgumentException("sourceEvents must not be null.");
        }

        List<VideoEvent> ordered = new ArrayList<>(sourceEvents.size());
        Set<String> eventIds = new HashSet<>();
        for (VideoEvent event : sourceEvents) {
            if (event == null) {
                throw new IllegalArgumentException("Timeline must not contain null events.");
            }
            if (event.getEndMs() > durationMs) {
                throw new IllegalArgumentException("Event must not extend beyond the video duration: " + event.getId());
            }
            if (!eventIds.add(event.getId())) {
                throw new IllegalArgumentException("Duplicate event id: " + event.getId());
            }
            ordered.add(event);
        }

        ordered.sort(CHRONOLOGICAL_ORDER);
        return new VideoTimeline(
                durationMs,
                Collections.unmodifiableList(new ArrayList<>(ordered))
        );
    }

    public long getDurationMs() {
        return durationMs;
    }

    public List<VideoEvent> getEvents() {
        return events;
    }

    public List<VideoEvent> getEventsOfKind(VideoEvent.Kind kind) {
        if (kind == null) {
            throw new IllegalArgumentException("kind must not be null.");
        }
        List<VideoEvent> matching = new ArrayList<>();
        for (VideoEvent event : events) {
            if (event.getKind() == kind) {
                matching.add(event);
            }
        }
        return Collections.unmodifiableList(matching);
    }
}
