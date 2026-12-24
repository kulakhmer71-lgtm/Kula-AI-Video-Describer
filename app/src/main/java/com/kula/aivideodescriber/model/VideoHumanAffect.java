package com.kula.aivideodescriber.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Cautious, time-bounded affect interpretation grounded in visible/audio cues.
 * It describes an apparent emotional tone, not a person's internal state.
 */
public final class VideoHumanAffect {
    public enum Affect {
        JOY, HAPPINESS, SADNESS, MELANCHOLY, ANGER, FRUSTRATION,
        FEAR, ANXIETY, SURPRISE, DISGUST, CALM, CONFUSION,
        EXCITEMENT, AFFECTION, TENDERNESS, NEUTRAL, MIXED, UNCLEAR
    }

    public enum InteractionTone {
        ROMANTIC_TONE, AFFECTIONATE, FRIENDLY, HOSTILE,
        FORMAL, PLAYFUL, SUPPORTIVE, UNKNOWN
    }

    public enum EvidenceModality { VISUAL, AUDIO, AUDIO_VISUAL }

    private final String personRef;
    private final long startMs;
    private final long endMs;
    private final Affect apparentAffect;
    private final InteractionTone interactionTone;
    private final EvidenceModality evidenceModality;
    private final String observableCues;
    private final List<String> evidenceIds;
    private final double confidence;

    public VideoHumanAffect(String personRef, long startMs, long endMs,
            Affect apparentAffect, InteractionTone interactionTone,
            EvidenceModality evidenceModality, String observableCues,
            List<String> evidenceIds, double confidence) {
        this.personRef = requireText(personRef, "personRef");
        if (startMs < 0 || endMs < startMs) {
            throw new IllegalArgumentException("Affect timestamps must be non-negative and ordered.");
        }
        this.startMs = startMs;
        this.endMs = endMs;
        this.apparentAffect = apparentAffect == null ? Affect.UNCLEAR : apparentAffect;
        this.interactionTone = interactionTone == null ? InteractionTone.UNKNOWN : interactionTone;
        if (evidenceModality == null) {
            throw new IllegalArgumentException("evidenceModality must not be null.");
        }
        this.evidenceModality = evidenceModality;
        this.observableCues = blankToNull(observableCues);
        this.evidenceIds = immutableTextList(evidenceIds);
        if (this.evidenceIds.isEmpty()) {
            throw new IllegalArgumentException("At least one supporting evidence reference is required.");
        }
        if (!Double.isFinite(confidence) || confidence < 0.0 || confidence > 1.0) {
            throw new IllegalArgumentException("confidence must be between 0 and 1.");
        }
        this.confidence = confidence;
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

    private static List<String> immutableTextList(List<String> values) {
        if (values == null) throw new IllegalArgumentException("evidenceIds must not be null.");
        List<String> copy = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (String value : values) {
            String item = requireText(value, "evidenceId");
            if (!seen.add(item)) throw new IllegalArgumentException("Duplicate evidence id: " + item);
            copy.add(item);
        }
        return Collections.unmodifiableList(copy);
    }

    public String getPersonRef() { return personRef; }
    public long getStartMs() { return startMs; }
    public long getEndMs() { return endMs; }
    public Affect getApparentAffect() { return apparentAffect; }
    public InteractionTone getInteractionTone() { return interactionTone; }
    public EvidenceModality getEvidenceModality() { return evidenceModality; }
    public String getObservableCues() { return observableCues; }
    public List<String> getEvidenceIds() { return evidenceIds; }
    public double getConfidence() { return confidence; }
}
