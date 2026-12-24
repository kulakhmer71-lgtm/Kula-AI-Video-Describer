package com.kula.aivideodescriber.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Stores analyzer-reported uncertainty and evidence conflicts for one video.
 * Findings are never inferred automatically by this class.
 */
public final class VideoEvidenceReview {
    public enum FindingType {
        UNCERTAINTY,
        CONTRADICTION
    }

    public enum Severity {
        LOW,
        MEDIUM,
        HIGH
    }

    public static final class Finding {
        private final String id;
        private final FindingType type;
        private final Severity severity;
        private final String explanation;
        private final List<String> eventIds;

        public Finding(String id, FindingType type, Severity severity,
                       String explanation, List<String> eventIds) {
            this.id = requireText(id, "id");
            if (type == null || severity == null) {
                throw new IllegalArgumentException("type and severity are required.");
            }
            this.type = type;
            this.severity = severity;
            this.explanation = requireText(explanation, "explanation");
            if (eventIds == null || eventIds.isEmpty()) {
                throw new IllegalArgumentException("At least one related event is required.");
            }
            Set<String> unique = new HashSet<>();
            List<String> copy = new ArrayList<>();
            for (String eventId : eventIds) {
                String valid = requireText(eventId, "eventId");
                if (!unique.add(valid)) {
                    throw new IllegalArgumentException("Duplicate related event: " + valid);
                }
                copy.add(valid);
            }
            if (type == FindingType.CONTRADICTION && copy.size() < 2) {
                throw new IllegalArgumentException("A contradiction must reference at least two events.");
            }
            this.eventIds = Collections.unmodifiableList(copy);
        }

        public String getId() { return id; }
        public FindingType getType() { return type; }
        public Severity getSeverity() { return severity; }
        public String getExplanation() { return explanation; }
        public List<String> getEventIds() { return eventIds; }
    }

    private final List<Finding> findings;

    private VideoEvidenceReview(List<Finding> findings) {
        this.findings = Collections.unmodifiableList(new ArrayList<>(findings));
    }

    /**
     * Validates analyzer-supplied review findings against the job's timeline.
     * An empty list means no findings were supplied, not proof of certainty.
     */
    public static VideoEvidenceReview create(VideoTimeline timeline, List<Finding> findings) {
        if (timeline == null || findings == null) {
            throw new IllegalArgumentException("timeline and findings must not be null.");
        }
        Set<String> knownEventIds = new HashSet<>();
        for (VideoEvent event : timeline.getEvents()) {
            knownEventIds.add(event.getId());
        }
        Set<String> findingIds = new HashSet<>();
        List<Finding> copy = new ArrayList<>();
        for (Finding finding : findings) {
            if (finding == null) {
                throw new IllegalArgumentException("findings must not contain null.");
            }
            if (!findingIds.add(finding.getId())) {
                throw new IllegalArgumentException("Duplicate finding id: " + finding.getId());
            }
            for (String eventId : finding.getEventIds()) {
                if (!knownEventIds.contains(eventId)) {
                    throw new IllegalArgumentException(
                            "Finding references an unknown event: " + eventId);
                }
            }
            copy.add(finding);
        }
        return new VideoEvidenceReview(copy);
    }

    public List<Finding> getFindings() { return findings; }

    public List<Finding> getFindingsForEvent(String eventId) {
        String target = requireText(eventId, "eventId");
        List<Finding> matching = new ArrayList<>();
        for (Finding finding : findings) {
            if (finding.getEventIds().contains(target)) {
                matching.add(finding);
            }
        }
        return Collections.unmodifiableList(matching);
    }

    private static String requireText(String value, String field) {
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException(field + " must not be blank.");
        }
        return value.trim();
    }
}
