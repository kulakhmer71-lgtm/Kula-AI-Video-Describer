package com.kula.aivideodescriber.model;

/**
 * One timestamped speech turn or vocal event detected in source audio.
 * Speaker references are temporary, job-local labels and are not identities.
 * Overlapping turns are valid and must remain independently represented.
 */
public final class AudioSpeechTurn {
    public enum Kind { SPEECH, LAUGHTER, CRYING, SCREAM, SIGH, COUGH, OTHER_VOCALIZATION, UNCLEAR }

    private final String id;
    private final long startMs;
    private final long endMs;
    private final Kind kind;
    private final String speakerRef;
    private final String transcript;
    private final String language;
    private final String audioEvidenceId;
    private final double confidence;
    private final double speakerConfidence;

    public AudioSpeechTurn(String id, long startMs, long endMs, Kind kind,
            String speakerRef, String transcript, String language,
            String audioEvidenceId, double confidence, double speakerConfidence) {
        this.id = requireText(id, "id");
        if (startMs < 0 || endMs <= startMs) {
            throw new IllegalArgumentException("Audio turn must have non-negative start and endMs > startMs.");
        }
        this.startMs = startMs;
        this.endMs = endMs;
        if (kind == null) throw new IllegalArgumentException("kind must not be null.");
        this.kind = kind;
        this.speakerRef = blankToNull(speakerRef);
        this.transcript = blankToNull(transcript);
        this.language = blankToNull(language);
        this.audioEvidenceId = requireText(audioEvidenceId, "audioEvidenceId");
        requireConfidence(confidence, "confidence");
        requireConfidence(speakerConfidence, "speakerConfidence");
        this.confidence = confidence;
        this.speakerConfidence = speakerConfidence;
        if (kind != Kind.SPEECH && this.transcript != null) {
            throw new IllegalArgumentException("Non-speech vocal events must not contain a speech transcript.");
        }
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
    private static void requireConfidence(double value, String field) {
        if (!Double.isFinite(value) || value < 0.0 || value > 1.0) {
            throw new IllegalArgumentException(field + " must be finite and between 0 and 1.");
        }
    }

    public String getId() { return id; }
    public long getStartMs() { return startMs; }
    public long getEndMs() { return endMs; }
    public Kind getKind() { return kind; }
    public String getSpeakerRef() { return speakerRef; }
    public String getTranscript() { return transcript; }
    public String getLanguage() { return language; }
    public String getAudioEvidenceId() { return audioEvidenceId; }
    public double getConfidence() { return confidence; }
    public double getSpeakerConfidence() { return speakerConfidence; }
    public boolean hasAssignedSpeaker(double minimumConfidence) {
        requireConfidence(minimumConfidence, "minimumConfidence");
        return speakerRef != null && speakerConfidence >= minimumConfidence;
    }
}
