package com.kula.aivideodescriber.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.TreeSet;

/**
 * Evidence-grounded scene grouping for one complete video.
 * Scene boundaries come only from explicit SCENE_CHANGE events; this class
 * does not summarize, interpret, or invent story meaning.
 */
public final class VideoStoryContext {
    public static final class Scene {
        private final int index;
        private final long startMs;
        private final long endMs;
        private final List<VideoEvent> events;

        private Scene(int index, long startMs, long endMs, List<VideoEvent> events) {
            this.index = index;
            this.startMs = startMs;
            this.endMs = endMs;
            this.events = Collections.unmodifiableList(new ArrayList<>(events));
        }

        public int getIndex() { return index; }
        public long getStartMs() { return startMs; }
        public long getEndMs() { return endMs; }
        public List<VideoEvent> getEvents() { return events; }
    }

    private final long durationMs;
    private final List<Scene> scenes;
    private final VideoContextIndex continuityIndex;

    private VideoStoryContext(long durationMs, List<Scene> scenes,
                              VideoContextIndex continuityIndex) {
        this.durationMs = durationMs;
        this.scenes = Collections.unmodifiableList(new ArrayList<>(scenes));
        this.continuityIndex = continuityIndex;
    }

    public static VideoStoryContext from(VideoTimeline timeline) {
        if (timeline == null) {
            throw new IllegalArgumentException("timeline must not be null.");
        }

        long duration = timeline.getDurationMs();
        if (duration == 0L && timeline.getEvents().isEmpty()) {
            return new VideoStoryContext(0L, Collections.<Scene>emptyList(),
                    VideoContextIndex.from(timeline));
        }
        TreeSet<Long> boundaries = new TreeSet<>();
        boundaries.add(0L);
        for (VideoEvent event : timeline.getEvents()) {
            if (event.getKind() == VideoEvent.Kind.SCENE_CHANGE
                    && event.getStartMs() > 0L) {
                boundaries.add(event.getStartMs());
            }
        }

        List<Long> starts = new ArrayList<>(boundaries);
        List<Scene> scenes = new ArrayList<>(starts.size());
        for (int i = 0; i < starts.size(); i++) {
            long start = starts.get(i);
            long end = i + 1 < starts.size() ? starts.get(i + 1) : duration;
            List<VideoEvent> sceneEvents = new ArrayList<>();
            for (VideoEvent event : timeline.getEvents()) {
                // An event belongs to the scene containing its start timestamp.
                if (event.getStartMs() >= start
                        && (event.getStartMs() < end
                        || (i == starts.size() - 1 && event.getStartMs() == duration))) {
                    sceneEvents.add(event);
                }
            }
            scenes.add(new Scene(i, start, end, sceneEvents));
        }
        return new VideoStoryContext(duration, scenes, VideoContextIndex.from(timeline));
    }

    public long getDurationMs() { return durationMs; }

    public List<Scene> getScenes() { return scenes; }

    public VideoContextIndex getContinuityIndex() { return continuityIndex; }

    /** Returns the scene containing the timestamp, or null outside the video. */
    public Scene getSceneAt(long timestampMs) {
        if (timestampMs < 0L || timestampMs >= durationMs) {
            return null;
        }
        for (Scene scene : scenes) {
            if (timestampMs >= scene.getStartMs() && timestampMs < scene.getEndMs()) {
                return scene;
            }
        }
        return null;
    }
}
