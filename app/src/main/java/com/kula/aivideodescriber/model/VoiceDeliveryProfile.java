package com.kula.aivideodescriber.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Evidence-backed source vocal-delivery characteristics for a dubbing segment. */
public final class VoiceDeliveryProfile {
    public enum Delivery { NEUTRAL, SOFT, WHISPER, LOUD, SHOUT, CRYING, LAUGHING, BREATHLESS, TREMBLING, SINGING, UNCLEAR }
    public enum Style { CONVERSATIONAL, GENTLE, TENDER, FIRM, URGENT, TENSE, PLAYFUL, FORMAL, DRAMATIC, NEUTRAL, UNSPECIFIED }

    private final String speakerRef;
    private final long startMs;
    private final long endMs;
    private final Delivery delivery;
    private final Style style;
    private final double speakingRate;
    private final double pitchShiftSemitones;
    private final double intensity;
    private final double confidence;
    private final List<String> evidenceIds;

    public VoiceDeliveryProfile(String speakerRef, long startMs, long endMs,
            Delivery delivery, Style style, double speakingRate,
            double pitchShiftSemitones, double intensity, double confidence,
            List<String> evidenceIds) {
        this.speakerRef = requireText(speakerRef, "speakerRef");
        if (startMs < 0 || endMs < startMs) throw new IllegalArgumentException("Delivery timestamps must be non-negative and ordered.");
        this.startMs = startMs;
        this.endMs = endMs;
        if (delivery == null || style == null) throw new IllegalArgumentException("delivery and style must not be null.");
        this.delivery = delivery;
        this.style = style;
        requireRange(speakingRate, 0.5, 2.0, "speakingRate");
        requireRange(pitchShiftSemitones, -6.0, 6.0, "pitchShiftSemitones");
        requireRange(intensity, 0.0, 1.0, "intensity");
        requireRange(confidence, 0.0, 1.0, "confidence");
        this.speakingRate = speakingRate;
        this.pitchShiftSemitones = pitchShiftSemitones;
        this.intensity = intensity;
        this.confidence = confidence;
        this.evidenceIds = immutableTextList(evidenceIds);
        if (this.evidenceIds.isEmpty()) throw new IllegalArgumentException("At least one audio evidence reference is required.");
    }

    private static String requireText(String value, String field) {
        if (value == null || value.trim().isEmpty()) throw new IllegalArgumentException(field + " must not be blank.");
        return value.trim();
    }
    private static void requireRange(double value, double min, double max, String field) {
        if (!Double.isFinite(value) || value < min || value > max) throw new IllegalArgumentException(field + " must be finite and between " + min + " and " + max + ".");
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
    public String getSpeakerRef() { return speakerRef; }
    public long getStartMs() { return startMs; }
    public long getEndMs() { return endMs; }
    public Delivery getDelivery() { return delivery; }
    public Style getStyle() { return style; }
    public double getSpeakingRate() { return speakingRate; }
    public double getPitchShiftSemitones() { return pitchShiftSemitones; }
    public double getIntensity() { return intensity; }
    public double getConfidence() { return confidence; }
    public List<String> getEvidenceIds() { return evidenceIds; }
}
