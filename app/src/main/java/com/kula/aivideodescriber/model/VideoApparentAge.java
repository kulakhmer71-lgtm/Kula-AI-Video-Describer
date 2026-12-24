package com.kula.aivideodescriber.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Broad, uncertain visual age-band estimate. Never represents exact age or identity.
 */
public final class VideoApparentAge {
    public enum AgeBand {
        CHILD, TEENAGER, YOUNG_ADULT, ADULT, OLDER_ADULT, UNCLEAR
    }

    private final String personRef;
    private final long startMs;
    private final long endMs;
    private final AgeBand ageBand;
    private final List<String> evidenceIds;
    private final double confidence;
    private final String uncertaintyNote;

    public VideoApparentAge(String personRef, long startMs, long endMs,
            AgeBand ageBand, List<String> evidenceIds,
            double confidence, String uncertaintyNote) {
        if (personRef == null || personRef.trim().isEmpty()) {
            throw new IllegalArgumentException("personRef must not be blank.");
        }
        this.personRef = personRef.trim();
        if (startMs < 0 || endMs < startMs) {
            throw new IllegalArgumentException("Age estimate timestamps must be non-negative and ordered.");
        }
        this.startMs = startMs;
        this.endMs = endMs;
        this.ageBand = ageBand == null ? AgeBand.UNCLEAR : ageBand;
        if (evidenceIds == null || evidenceIds.isEmpty()) {
            throw new IllegalArgumentException("At least one supporting visual evidence reference is required.");
        }
        List<String> copy = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (String id : evidenceIds) {
            if (id == null || id.trim().isEmpty() || !seen.add(id.trim())) {
                throw new IllegalArgumentException("Evidence IDs must be nonblank and unique.");
            }
            copy.add(id.trim());
        }
        this.evidenceIds = Collections.unmodifiableList(copy);
        if (!Double.isFinite(confidence) || confidence < 0.0 || confidence > 1.0) {
            throw new IllegalArgumentException("confidence must be between 0 and 1.");
        }
        this.confidence = confidence;
        this.uncertaintyNote = uncertaintyNote == null || uncertaintyNote.trim().isEmpty()
                ? "Visual age range is uncertain; do not treat as a verified age."
                : uncertaintyNote.trim();
    }

    public String getPersonRef() { return personRef; }
    public long getStartMs() { return startMs; }
    public long getEndMs() { return endMs; }
    public AgeBand getAgeBand() { return ageBand; }
    public List<String> getEvidenceIds() { return evidenceIds; }
    public double getConfidence() { return confidence; }
    public String getUncertaintyNote() { return uncertaintyNote; }
}
