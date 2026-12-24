package com.kula.aivideodescriber.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * A grounded, timestamped event extracted from a video.
 * Observation contains directly supported facts; interpretation is optional.
 */
public final class VideoEvent {
    public enum Kind {
        SCENE_CHANGE,
        ACTION,
        DIALOGUE,
        SOUND,
        ON_SCREEN_TEXT,
        CONTEXT
    }

    private final String id;
    private final long startMs;
    private final long endMs;
    private final Kind kind;
    private final String observation;
    private final String interpretation;
    private final List<String> evidenceIds;
    private final double confidence;
    private final String speakerRef;
    private final String entityRef;
    private final int narrationPriority;

    public VideoEvent(
            String id,
            long startMs,
            long endMs,
            Kind kind,
            String observation,
            String interpretation,
            List<String> evidenceIds,
            double confidence,
            String speakerRef,
            String entityRef,
            int narrationPriority
    ) {
        this.id = requireText(id, "id");
        if (startMs < 0 || endMs < startMs) {
            throw new IllegalArgumentException("Event timestamps must be non-negative and endMs must be >= startMs.");
        }
        this.startMs = startMs;
        this.endMs = endMs;
        this.kind = Objects.requireNonNull(kind, "kind");
        this.observation = requireText(observation, "observation");
        this.interpretation = blankToNull(interpretation);
        if (evidenceIds == null || evidenceIds.isEmpty()) {
            throw new IllegalArgumentException("At least one evidence reference is required.");
        }
        for (String evidenceId : evidenceIds) {
            requireText(evidenceId, "evidenceId");
        }
        this.evidenceIds = Collections.unmodifiableList(new ArrayList<>(evidenceIds));
        if (!Double.isFinite(confidence) || confidence < 0.0 || confidence > 1.0) {
            throw new IllegalArgumentException("confidence must be a finite value between 0 and 1.");
        }
        this.confidence = confidence;
        this.speakerRef = blankToNull(speakerRef);
        this.entityRef = blankToNull(entityRef);
        if (narrationPriority < 0 || narrationPriority > 5) {
            throw new IllegalArgumentException("narrationPriority must be between 0 and 5.");
        }
        this.narrationPriority = narrationPriority;
    }

    private static String requireText(String value, String field) {
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException(field + " must not be blank.");
        }
        return value.trim();
    }

    private static String blankToNull(String value) {
        return value == null || value.trim().isEmpty() ? null : value.trim();
    }

    public String getId() { return id; }
    public long getStartMs() { return startMs; }
    public long getEndMs() { return endMs; }
    public Kind getKind() { return kind; }
    public String getObservation() { return observation; }
    public String getInterpretation() { return interpretation; }
    public List<String> getEvidenceIds() { return evidenceIds; }
    public double getConfidence() { return confidence; }
    public String getSpeakerRef() { return speakerRef; }
    public String getEntityRef() { return entityRef; }
    public int getNarrationPriority() { return narrationPriority; }
}
