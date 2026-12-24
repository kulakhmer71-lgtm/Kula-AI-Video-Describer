package com.kula.aivideodescriber.model;

/**
 * Opaque, job-scoped pointer to one source item used by an analyzer.
 * The pointer is not a filesystem path or a copy of media content.
 */
public final class EvidenceReference {
    public enum Modality {
        VISUAL_FRAME,
        AUDIO_SEGMENT,
        SPEECH_TRANSCRIPT,
        OCR_TEXT,
        MEDIA_METADATA
    }

    private final String id;
    private final Modality modality;
    private final long startMs;
    private final long endMs;
    private final String sourceRef;
    private final double confidence;
    private final String language;

    public EvidenceReference(String id, Modality modality, long startMs, long endMs,
                             String sourceRef, double confidence, String language) {
        this.id = requireText(id, "id");
        if (modality == null) {
            throw new IllegalArgumentException("modality must not be null.");
        }
        if (startMs < 0 || endMs < startMs) {
            throw new IllegalArgumentException("Evidence timestamps must be non-negative and endMs must be >= startMs.");
        }
        this.modality = modality;
        this.startMs = startMs;
        this.endMs = endMs;
        this.sourceRef = requireText(sourceRef, "sourceRef");
        if (!Double.isFinite(confidence) || confidence < 0.0 || confidence > 1.0) {
            throw new IllegalArgumentException("confidence must be a finite value between 0 and 1.");
        }
        this.confidence = confidence;
        this.language = blankToNull(language);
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
    public Modality getModality() { return modality; }
    public long getStartMs() { return startMs; }
    public long getEndMs() { return endMs; }
    public String getSourceRef() { return sourceRef; }
    public double getConfidence() { return confidence; }
    public String getLanguage() { return language; }
}
