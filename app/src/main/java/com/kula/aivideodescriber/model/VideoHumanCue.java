package com.kula.aivideodescriber.model;

import java.util.Objects;

/**
 * A timestamped, observable facial, gaze, posture, gesture, interaction, or
 * vocal cue. This model stores evidence; it does not infer emotion or intent.
 */
public final class VideoHumanCue {
    public enum Family {
        FACIAL_MOVEMENT,
        GAZE_AND_HEAD,
        POSTURE_AND_MOTION,
        HAND_AND_GESTURE,
        INTERACTION_RESPONSE,
        VOCAL_PROSODY
    }

    public enum Quality {
        CLEAR,
        PARTLY_VISIBLE,
        OCCLUDED,
        OUT_OF_FRAME,
        BLURRED,
        LOW_LIGHT,
        OFF_AXIS,
        UNCLEAR
    }

    private final String id;
    private final String personRef;
    private final long startMs;
    private final long endMs;
    private final Family family;
    private final String label;
    private final String observation;
    private final Quality quality;
    private final EvidenceReference.Modality evidenceModality;
    private final String evidenceId;
    private final double confidence;

    public VideoHumanCue(String id, String personRef, long startMs, long endMs,
            Family family, String label, String observation, Quality quality,
            EvidenceReference.Modality evidenceModality, String evidenceId,
            double confidence) {
        this.id = requireText(id, "id");
        this.personRef = requireText(personRef, "personRef");
        if (startMs < 0 || endMs < startMs) {
            throw new IllegalArgumentException("Cue timestamps must be non-negative and ordered.");
        }
        this.startMs = startMs;
        this.endMs = endMs;
        this.family = Objects.requireNonNull(family, "family");
        this.label = requireText(label, "label");
        this.observation = requireText(observation, "observation");
        this.quality = Objects.requireNonNull(quality, "quality");
        this.evidenceModality = Objects.requireNonNull(evidenceModality, "evidenceModality");
        this.evidenceId = requireText(evidenceId, "evidenceId");
        if (evidenceModality != EvidenceReference.Modality.VISUAL_FRAME
                && evidenceModality != EvidenceReference.Modality.AUDIO_SEGMENT
                && evidenceModality != EvidenceReference.Modality.SPEECH_TRANSCRIPT) {
            throw new IllegalArgumentException("Cue evidence must be visual, audio, or transcript evidence.");
        }
        if (family == Family.VOCAL_PROSODY
                && evidenceModality == EvidenceReference.Modality.VISUAL_FRAME) {
            throw new IllegalArgumentException("Vocal prosody requires audio evidence.");
        }
        if (family != Family.VOCAL_PROSODY
                && evidenceModality != EvidenceReference.Modality.VISUAL_FRAME) {
            throw new IllegalArgumentException("Non-vocal cues require visual-frame evidence.");
        }
        if (!Double.isFinite(confidence) || confidence < 0.0 || confidence > 1.0) {
            throw new IllegalArgumentException("confidence must be finite and between 0 and 1.");
        }
        this.confidence = confidence;
    }

    private static String requireText(String value, String field) {
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException(field + " must not be blank.");
        }
        return value.trim();
    }

    public String getId() { return id; }
    public String getPersonRef() { return personRef; }
    public long getStartMs() { return startMs; }
    public long getEndMs() { return endMs; }
    public Family getFamily() { return family; }
    public String getLabel() { return label; }
    public String getObservation() { return observation; }
    public Quality getQuality() { return quality; }
    public EvidenceReference.Modality getEvidenceModality() { return evidenceModality; }
    public String getEvidenceId() { return evidenceId; }
    public double getConfidence() { return confidence; }

    public boolean isUsableForInterpretation(double minimumConfidence) {
        if (!Double.isFinite(minimumConfidence)
                || minimumConfidence < 0.0 || minimumConfidence > 1.0) {
            throw new IllegalArgumentException("minimumConfidence must be between 0 and 1.");
        }
        return confidence >= minimumConfidence
                && (quality == Quality.CLEAR || quality == Quality.PARTLY_VISIBLE);
    }
}
