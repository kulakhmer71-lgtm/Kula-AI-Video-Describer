package com.kula.aivideodescriber.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Immutable graph of explicitly analyzer-reported relationships between
 * timestamped events. Relations describe ordering or contextual links; they
 * do not assert causation or establish facts beyond their supplied evidence.
 */
public final class VideoEventRelationGraph {
    public enum RelationType {
        PRECEDES,
        CONTINUES,
        RESPONDS_TO,
        SAME_ACTIVITY,
        CONTRASTS_WITH
    }

    public static final class Relation {
        private final String id;
        private final String fromEventId;
        private final String toEventId;
        private final RelationType type;
        private final String explanation;
        private final double confidence;

        public Relation(String id, String fromEventId, String toEventId,
                        RelationType type, String explanation, double confidence) {
            this.id = requireText(id, "id");
            this.fromEventId = requireText(fromEventId, "fromEventId");
            this.toEventId = requireText(toEventId, "toEventId");
            if (this.fromEventId.equals(this.toEventId)) {
                throw new IllegalArgumentException("A relation cannot link an event to itself.");
            }
            this.type = java.util.Objects.requireNonNull(type, "type");
            this.explanation = requireText(explanation, "explanation");
            if (!Double.isFinite(confidence) || confidence < 0.0 || confidence > 1.0) {
                throw new IllegalArgumentException("confidence must be between 0 and 1.");
            }
            this.confidence = confidence;
        }

        public String getId() { return id; }
        public String getFromEventId() { return fromEventId; }
        public String getToEventId() { return toEventId; }
        public RelationType getType() { return type; }
        public String getExplanation() { return explanation; }
        public double getConfidence() { return confidence; }
    }

    private final Map<String, Relation> relationsById;
    private final Map<String, List<Relation>> outgoing;
    private final Map<String, List<Relation>> incoming;

    private VideoEventRelationGraph(Map<String, Relation> relations,
                                    Map<String, List<Relation>> outgoing,
                                    Map<String, List<Relation>> incoming) {
        this.relationsById = Collections.unmodifiableMap(new LinkedHashMap<>(relations));
        this.outgoing = freeze(outgoing);
        this.incoming = freeze(incoming);
    }

    public static VideoEventRelationGraph create(VideoTimeline timeline,
                                                  List<Relation> relations) {
        if (timeline == null) throw new IllegalArgumentException("timeline must not be null.");
        if (relations == null) throw new IllegalArgumentException("relations must not be null.");
        Map<String, VideoEvent> events = new LinkedHashMap<>();
        for (VideoEvent event : timeline.getEvents()) events.put(event.getId(), event);

        Map<String, Relation> byId = new LinkedHashMap<>();
        Map<String, List<Relation>> outgoing = new LinkedHashMap<>();
        Map<String, List<Relation>> incoming = new LinkedHashMap<>();
        for (Relation relation : relations) {
            if (relation == null) throw new IllegalArgumentException("relation must not be null.");
            if (!events.containsKey(relation.getFromEventId())
                    || !events.containsKey(relation.getToEventId())) {
                throw new IllegalArgumentException("Relation references an unknown event.");
            }
            if (relation.getType() == RelationType.PRECEDES
                    && events.get(relation.getFromEventId()).getEndMs()
                    > events.get(relation.getToEventId()).getStartMs()) {
                throw new IllegalArgumentException("PRECEDES relation must follow event timestamps.");
            }
            if (byId.put(relation.getId(), relation) != null) {
                throw new IllegalArgumentException("Duplicate relation id: " + relation.getId());
            }
            add(outgoing, relation.getFromEventId(), relation);
            add(incoming, relation.getToEventId(), relation);
        }
        return new VideoEventRelationGraph(byId, outgoing, incoming);
    }

    private static String requireText(String value, String field) {
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException(field + " must not be blank.");
        }
        return value.trim();
    }

    private static void add(Map<String, List<Relation>> map, String key, Relation relation) {
        List<Relation> list = map.get(key);
        if (list == null) {
            list = new ArrayList<>();
            map.put(key, list);
        }
        list.add(relation);
    }

    private static Map<String, List<Relation>> freeze(Map<String, List<Relation>> source) {
        Map<String, List<Relation>> result = new LinkedHashMap<>();
        for (Map.Entry<String, List<Relation>> entry : source.entrySet()) {
            result.put(entry.getKey(),
                    Collections.unmodifiableList(new ArrayList<>(entry.getValue())));
        }
        return Collections.unmodifiableMap(result);
    }

    public Map<String, Relation> getRelationsById() { return relationsById; }
    public List<Relation> getOutgoing(String eventId) {
        List<Relation> result = outgoing.get(eventId);
        return result == null ? Collections.<Relation>emptyList() : result;
    }
    public List<Relation> getIncoming(String eventId) {
        List<Relation> result = incoming.get(eventId);
        return result == null ? Collections.<Relation>emptyList() : result;
    }
}
