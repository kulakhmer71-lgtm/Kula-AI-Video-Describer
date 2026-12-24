package com.kula.aivideodescriber.model;

/**
 * Stable synthetic voice selection for one analyzer-assigned speaker.
 * Voice presentation describes the output voice, not a person's gender identity.
 */
public final class SpeakerVoiceAssignment {
    public enum VoicePresentation { MASCULINE, FEMININE, ANDROGYNOUS, NEUTRAL, UNSPECIFIED }
    public enum SelectionSource { USER_SELECTED, EXPLICIT_SOURCE_VOICE_CUE, APP_DEFAULT }

    private final String speakerRef;
    private final String voiceId;
    private final VoicePresentation presentation;
    private final SelectionSource selectionSource;

    public SpeakerVoiceAssignment(String speakerRef, String voiceId,
            VoicePresentation presentation, SelectionSource selectionSource) {
        this.speakerRef = requireText(speakerRef, "speakerRef");
        this.voiceId = requireText(voiceId, "voiceId");
        if (presentation == null || selectionSource == null) throw new IllegalArgumentException("presentation and selectionSource must not be null.");
        this.presentation = presentation;
        this.selectionSource = selectionSource;
    }
    private static String requireText(String value, String field) {
        if (value == null || value.trim().isEmpty()) throw new IllegalArgumentException(field + " must not be blank.");
        return value.trim();
    }
    public String getSpeakerRef() { return speakerRef; }
    public String getVoiceId() { return voiceId; }
    public VoicePresentation getPresentation() { return presentation; }
    public SelectionSource getSelectionSource() { return selectionSource; }
}
