package com.kula.aivideodescriber.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Index of analyzer-assigned participant tracks across a video.
 *
 * A track is keyed only by an opaque reference supplied by a future tracking
 * adapter. This class never matches faces, merges similar-looking people, or
 * claims that a reference is a real-world identity.
 */
public final class VideoPersonTrackIndex {
    public static final class Track {
        private final String personRef;
        private final long firstSeenMs;
        private final long lastSeenMs;
        private final List<VideoPersonAppearance> appearances;
        private final List<VideoHumanMotion> motions;
        private final List<VideoHumanAffect> affects;
        private final List<VideoApparentAge> apparentAges;
        private final List<VideoHumanInteraction> interactions;

        private Track(String personRef, long firstSeenMs, long lastSeenMs,
                List<VideoPersonAppearance> appearances,
                List<VideoHumanMotion> motions,
                List<VideoHumanAffect> affects,
                List<VideoApparentAge> apparentAges,
                List<VideoHumanInteraction> interactions) {
            this.personRef = personRef;
            this.firstSeenMs = firstSeenMs;
            this.lastSeenMs = lastSeenMs;
            this.appearances = immutable(appearances);
            this.motions = immutable(motions);
            this.affects = immutable(affects);
            this.apparentAges = immutable(apparentAges);
            this.interactions = immutable(interactions);
        }

        public String getPersonRef() { return personRef; }
        public long getFirstSeenMs() { return firstSeenMs; }
        public long getLastSeenMs() { return lastSeenMs; }
        public List<VideoPersonAppearance> getAppearances() { return appearances; }
        public List<VideoHumanMotion> getMotions() { return motions; }
        public List<VideoHumanAffect> getAffects() { return affects; }
        public List<VideoApparentAge> getApparentAges() { return apparentAges; }
        public List<VideoHumanInteraction> getInteractions() { return interactions; }
        public boolean appearsInMultipleTimeRanges() {
            int ranges = appearances.size() + motions.size() + affects.size()
                    + apparentAges.size() + interactions.size();
            return ranges > 1 && firstSeenMs < lastSeenMs;
        }
    }

    private static final class Builder {
        final String personRef;
        long first = Long.MAX_VALUE;
        long last = Long.MIN_VALUE;
        final List<VideoPersonAppearance> appearances = new ArrayList<>();
        final List<VideoHumanMotion> motions = new ArrayList<>();
        final List<VideoHumanAffect> affects = new ArrayList<>();
        final List<VideoApparentAge> ages = new ArrayList<>();
        final List<VideoHumanInteraction> interactions = new ArrayList<>();

        Builder(String personRef) { this.personRef = personRef; }

        void include(long startMs, long endMs) {
            first = Math.min(first, startMs);
            last = Math.max(last, endMs);
        }

        Track build() {
            return new Track(personRef, first, last, appearances, motions,
                    affects, ages, interactions);
        }
    }

    private final Map<String, Track> tracks;

    private VideoPersonTrackIndex(Map<String, Track> tracks) {
        this.tracks = Collections.unmodifiableMap(new LinkedHashMap<>(tracks));
    }

    /**
     * Builds tracks from an already validated snapshot. Only exact analyzer-
     * assigned person references are joined; no visual identity matching occurs.
     */
    public static VideoPersonTrackIndex from(VideoAnalysisSnapshot snapshot) {
        if (snapshot == null) {
            throw new IllegalArgumentException("snapshot must not be null.");
        }
        Map<String, Builder> builders = new LinkedHashMap<>();
        for (VideoPersonAppearance item : snapshot.getPersonAppearances()) {
            Builder builder = get(builders, item.getPersonRef());
            builder.appearances.add(item);
            builder.include(item.getStartMs(), item.getEndMs());
        }
        for (VideoHumanMotion item : snapshot.getHumanMotions()) {
            Builder builder = get(builders, item.getPersonRef());
            builder.motions.add(item);
            builder.include(item.getStartMs(), item.getEndMs());
        }
        for (VideoHumanAffect item : snapshot.getHumanAffects()) {
            Builder builder = get(builders, item.getPersonRef());
            builder.affects.add(item);
            builder.include(item.getStartMs(), item.getEndMs());
        }
        for (VideoApparentAge item : snapshot.getApparentAges()) {
            Builder builder = get(builders, item.getPersonRef());
            builder.ages.add(item);
            builder.include(item.getStartMs(), item.getEndMs());
        }
        for (VideoHumanInteraction item : snapshot.getHumanInteractions()) {
            Builder first = get(builders, item.getFirstPersonRef());
            first.interactions.add(item);
            first.include(item.getStartMs(), item.getEndMs());
            Builder second = get(builders, item.getSecondPersonRef());
            second.interactions.add(item);
            second.include(item.getStartMs(), item.getEndMs());
        }

        Map<String, Track> result = new LinkedHashMap<>();
        for (Map.Entry<String, Builder> entry : builders.entrySet()) {
            result.put(entry.getKey(), entry.getValue().build());
        }
        return new VideoPersonTrackIndex(result);
    }

    private static Builder get(Map<String, Builder> builders, String personRef) {
        Builder builder = builders.get(personRef);
        if (builder == null) {
            builder = new Builder(personRef);
            builders.put(personRef, builder);
        }
        return builder;
    }

    private static <T> List<T> immutable(List<T> source) {
        return Collections.unmodifiableList(new ArrayList<>(source));
    }

    public Map<String, Track> getTracks() { return tracks; }

    public Track getTrack(String personRef) {
        return personRef == null ? null : tracks.get(personRef);
    }

    public int size() { return tracks.size(); }
}
