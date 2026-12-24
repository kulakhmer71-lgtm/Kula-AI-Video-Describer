package com.kula.aivideodescriber.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Job-local continuity index for temporary entity and speaker references.
 * It groups existing evidence only; it does not decide whether two people
 * or objects are the same unless the upstream analyzer supplies the same ref.
 */
public final class VideoContextIndex {
    private final Map<String, List<VideoEvent>> eventsByEntity;
    private final Map<String, List<VideoEvent>> eventsBySpeaker;

    private VideoContextIndex(
            Map<String, List<VideoEvent>> eventsByEntity,
            Map<String, List<VideoEvent>> eventsBySpeaker
    ) {
        this.eventsByEntity = freeze(eventsByEntity);
        this.eventsBySpeaker = freeze(eventsBySpeaker);
    }

    public static VideoContextIndex from(VideoTimeline timeline) {
        if (timeline == null) {
            throw new IllegalArgumentException("timeline must not be null.");
        }

        Map<String, List<VideoEvent>> entities = new LinkedHashMap<>();
        Map<String, List<VideoEvent>> speakers = new LinkedHashMap<>();
        for (VideoEvent event : timeline.getEvents()) {
            add(entities, event.getEntityRef(), event);
            add(speakers, event.getSpeakerRef(), event);
        }
        return new VideoContextIndex(entities, speakers);
    }

    private static void add(Map<String, List<VideoEvent>> index, String ref, VideoEvent event) {
        if (ref == null || ref.trim().isEmpty()) {
            return;
        }
        List<VideoEvent> matching = index.get(ref);
        if (matching == null) {
            matching = new ArrayList<>();
            index.put(ref, matching);
        }
        matching.add(event);
    }

    private static Map<String, List<VideoEvent>> freeze(Map<String, List<VideoEvent>> source) {
        Map<String, List<VideoEvent>> result = new LinkedHashMap<>();
        for (Map.Entry<String, List<VideoEvent>> entry : source.entrySet()) {
            result.put(entry.getKey(),
                    Collections.unmodifiableList(new ArrayList<>(entry.getValue())));
        }
        return Collections.unmodifiableMap(result);
    }

    public Map<String, List<VideoEvent>> getEventsByEntity() {
        return eventsByEntity;
    }

    public Map<String, List<VideoEvent>> getEventsBySpeaker() {
        return eventsBySpeaker;
    }

    public List<VideoEvent> getEntityEvents(String entityRef) {
        return eventsFor(eventsByEntity, entityRef);
    }

    public List<VideoEvent> getSpeakerEvents(String speakerRef) {
        return eventsFor(eventsBySpeaker, speakerRef);
    }

    private static List<VideoEvent> eventsFor(
            Map<String, List<VideoEvent>> index, String ref) {
        if (ref == null) {
            return Collections.emptyList();
        }
        List<VideoEvent> events = index.get(ref);
        return events == null ? Collections.<VideoEvent>emptyList() : events;
    }
}
