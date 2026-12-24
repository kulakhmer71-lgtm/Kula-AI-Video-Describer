package com.kula.aivideodescriber.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Validates and indexes the source evidence linked by timeline events.
 * It links analyzer-provided references; it does not interpret media.
 */
public final class VideoEvidenceIndex {
    private final Map<String, EvidenceReference> evidenceById;
    private final Map<String, List<EvidenceReference>> evidenceByEvent;
    private final Map<String, List<VideoEvent>> eventsByEvidence;
    private final Map<EvidenceReference.Modality, List<EvidenceReference>> evidenceByModality;

    private VideoEvidenceIndex(
            Map<String, EvidenceReference> evidenceById,
            Map<String, List<EvidenceReference>> evidenceByEvent,
            Map<String, List<VideoEvent>> eventsByEvidence,
            Map<EvidenceReference.Modality, List<EvidenceReference>> evidenceByModality) {
        this.evidenceById = Collections.unmodifiableMap(new LinkedHashMap<>(evidenceById));
        this.evidenceByEvent = freeze(evidenceByEvent);
        this.eventsByEvidence = freeze(eventsByEvidence);
        this.evidenceByModality = freezeModalities(evidenceByModality);
    }

    public static VideoEvidenceIndex create(VideoTimeline timeline,
                                            List<EvidenceReference> sourceEvidence) {
        if (timeline == null) {
            throw new IllegalArgumentException("timeline must not be null.");
        }
        if (sourceEvidence == null) {
            throw new IllegalArgumentException("sourceEvidence must not be null.");
        }

        Map<String, EvidenceReference> byId = new LinkedHashMap<>();
        Map<EvidenceReference.Modality, List<EvidenceReference>> byModality =
                new EnumMap<>(EvidenceReference.Modality.class);
        for (EvidenceReference evidence : sourceEvidence) {
            if (evidence == null) {
                throw new IllegalArgumentException("Evidence list must not contain null items.");
            }
            if (evidence.getEndMs() > timeline.getDurationMs()) {
                throw new IllegalArgumentException("Evidence must not extend beyond video duration: " + evidence.getId());
            }
            if (byId.put(evidence.getId(), evidence) != null) {
                throw new IllegalArgumentException("Duplicate evidence id: " + evidence.getId());
            }
            List<EvidenceReference> modalityItems = byModality.get(evidence.getModality());
            if (modalityItems == null) {
                modalityItems = new ArrayList<>();
                byModality.put(evidence.getModality(), modalityItems);
            }
            modalityItems.add(evidence);
        }

        Map<String, List<EvidenceReference>> byEvent = new LinkedHashMap<>();
        Map<String, List<VideoEvent>> reverse = new LinkedHashMap<>();
        for (VideoEvent event : timeline.getEvents()) {
            List<EvidenceReference> linked = new ArrayList<>();
            Set<String> seenForEvent = new HashSet<>();
            for (String evidenceId : event.getEvidenceIds()) {
                if (!seenForEvent.add(evidenceId)) {
                    throw new IllegalArgumentException("Event contains duplicate evidence id: " + evidenceId);
                }
                EvidenceReference evidence = byId.get(evidenceId);
                if (evidence == null) {
                    throw new IllegalArgumentException("Event references unknown evidence id: " + evidenceId);
                }
                if (!overlaps(event.getStartMs(), event.getEndMs(),
                        evidence.getStartMs(), evidence.getEndMs())) {
                    throw new IllegalArgumentException("Evidence timestamps do not overlap event: "
                            + evidenceId + " -> " + event.getId());
                }
                linked.add(evidence);
                List<VideoEvent> linkedEvents = reverse.get(evidenceId);
                if (linkedEvents == null) {
                    linkedEvents = new ArrayList<>();
                    reverse.put(evidenceId, linkedEvents);
                }
                linkedEvents.add(event);
            }
            byEvent.put(event.getId(), linked);
        }

        return new VideoEvidenceIndex(byId, byEvent, reverse, byModality);
    }

    private static boolean overlaps(long aStart, long aEnd, long bStart, long bEnd) {
        return aStart <= bEnd && bStart <= aEnd;
    }

    private static <T> Map<String, List<T>> freeze(Map<String, List<T>> source) {
        Map<String, List<T>> result = new LinkedHashMap<>();
        for (Map.Entry<String, List<T>> entry : source.entrySet()) {
            result.put(entry.getKey(),
                    Collections.unmodifiableList(new ArrayList<>(entry.getValue())));
        }
        return Collections.unmodifiableMap(result);
    }

    private static Map<EvidenceReference.Modality, List<EvidenceReference>> freezeModalities(
            Map<EvidenceReference.Modality, List<EvidenceReference>> source) {
        Map<EvidenceReference.Modality, List<EvidenceReference>> result =
                new EnumMap<>(EvidenceReference.Modality.class);
        for (Map.Entry<EvidenceReference.Modality, List<EvidenceReference>> entry : source.entrySet()) {
            result.put(entry.getKey(),
                    Collections.unmodifiableList(new ArrayList<>(entry.getValue())));
        }
        return Collections.unmodifiableMap(result);
    }

    public Map<String, EvidenceReference> getEvidenceById() { return evidenceById; }

    public EvidenceReference getEvidence(String evidenceId) {
        return evidenceById.get(evidenceId);
    }

    public List<EvidenceReference> getEvidenceForEvent(String eventId) {
        List<EvidenceReference> result = evidenceByEvent.get(eventId);
        return result == null ? Collections.<EvidenceReference>emptyList() : result;
    }

    public List<VideoEvent> getEventsForEvidence(String evidenceId) {
        List<VideoEvent> result = eventsByEvidence.get(evidenceId);
        return result == null ? Collections.<VideoEvent>emptyList() : result;
    }

    public List<EvidenceReference> getEvidenceOfModality(EvidenceReference.Modality modality) {
        if (modality == null) {
            throw new IllegalArgumentException("modality must not be null.");
        }
        List<EvidenceReference> result = evidenceByModality.get(modality);
        return result == null ? Collections.<EvidenceReference>emptyList() : result;
    }
}
