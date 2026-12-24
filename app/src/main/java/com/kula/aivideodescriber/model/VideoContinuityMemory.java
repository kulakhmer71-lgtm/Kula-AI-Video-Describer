package com.kula.aivideodescriber.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Immutable, job-local cross-scene memory for analyzer-assigned entity and
 * speaker references. It links only identical opaque refs; it never performs
 * identity recognition, merges refs, or invents missing links.
 */
public final class VideoContinuityMemory {
    public static final class Track {
        private final String reference;
        private final long firstSeenMs;
        private final long lastSeenMs;
        private final List<Integer> sceneIndices;
        private final List<String> eventIds;
        private final List<String> evidenceIds;
        private final double averageConfidence;

        private Track(String reference, long firstSeenMs, long lastSeenMs,
                      List<Integer> sceneIndices, List<String> eventIds,
                      List<String> evidenceIds, double averageConfidence) {
            this.reference = reference;
            this.firstSeenMs = firstSeenMs;
            this.lastSeenMs = lastSeenMs;
            this.sceneIndices = Collections.unmodifiableList(new ArrayList<>(sceneIndices));
            this.eventIds = Collections.unmodifiableList(new ArrayList<>(eventIds));
            this.evidenceIds = Collections.unmodifiableList(new ArrayList<>(evidenceIds));
            this.averageConfidence = averageConfidence;
        }

        public String getReference() { return reference; }
        public long getFirstSeenMs() { return firstSeenMs; }
        public long getLastSeenMs() { return lastSeenMs; }
        public List<Integer> getSceneIndices() { return sceneIndices; }
        public List<String> getEventIds() { return eventIds; }
        public List<String> getEvidenceIds() { return evidenceIds; }
        public double getAverageConfidence() { return averageConfidence; }
        public boolean appearsAcrossScenes() { return sceneIndices.size() > 1; }
    }

    private static final class Builder {
        final String ref;
        long first = Long.MAX_VALUE;
        long last = Long.MIN_VALUE;
        double confidenceTotal;
        int confidenceCount;
        final Set<Integer> scenes = new LinkedHashSet<>();
        final List<String> events = new ArrayList<>();
        final Set<String> evidence = new LinkedHashSet<>();

        Builder(String ref) { this.ref = ref; }

        void add(VideoEvent event, int sceneIndex) {
            first = Math.min(first, event.getStartMs());
            last = Math.max(last, event.getEndMs());
            confidenceTotal += event.getConfidence();
            confidenceCount++;
            if (sceneIndex >= 0) scenes.add(sceneIndex);
            events.add(event.getId());
            evidence.addAll(event.getEvidenceIds());
        }

        Track build() {
            return new Track(ref, first, last, new ArrayList<>(scenes), events,
                    new ArrayList<>(evidence), confidenceTotal / confidenceCount);
        }
    }

    private final Map<String, Track> entities;
    private final Map<String, Track> speakers;

    private VideoContinuityMemory(Map<String, Track> entities, Map<String, Track> speakers) {
        this.entities = Collections.unmodifiableMap(new LinkedHashMap<>(entities));
        this.speakers = Collections.unmodifiableMap(new LinkedHashMap<>(speakers));
    }

    public static VideoContinuityMemory from(VideoStoryContext story) {
        if (story == null) throw new IllegalArgumentException("story must not be null.");
        Map<String, Builder> entities = new LinkedHashMap<>();
        Map<String, Builder> speakers = new LinkedHashMap<>();
        for (VideoStoryContext.Scene scene : story.getScenes()) {
            for (VideoEvent event : scene.getEvents()) {
                add(entities, event.getEntityRef(), event, scene.getIndex());
                add(speakers, event.getSpeakerRef(), event, scene.getIndex());
            }
        }
        return new VideoContinuityMemory(finish(entities), finish(speakers));
    }

    private static void add(Map<String, Builder> target, String ref,
                            VideoEvent event, int sceneIndex) {
        if (ref == null || ref.trim().isEmpty()) return;
        Builder builder = target.get(ref);
        if (builder == null) {
            builder = new Builder(ref);
            target.put(ref, builder);
        }
        builder.add(event, sceneIndex);
    }

    private static Map<String, Track> finish(Map<String, Builder> source) {
        Map<String, Track> result = new LinkedHashMap<>();
        for (Map.Entry<String, Builder> entry : source.entrySet()) {
            result.put(entry.getKey(), entry.getValue().build());
        }
        return result;
    }

    public Map<String, Track> getEntities() { return entities; }
    public Map<String, Track> getSpeakers() { return speakers; }
    public Track getEntity(String ref) { return ref == null ? null : entities.get(ref); }
    public Track getSpeaker(String ref) { return ref == null ? null : speakers.get(ref); }
}
