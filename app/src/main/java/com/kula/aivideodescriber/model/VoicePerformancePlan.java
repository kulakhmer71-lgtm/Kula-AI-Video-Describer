package com.kula.aivideodescriber.model;

/**
 * Capability-aware synthesis controls derived from an evidence-backed source delivery profile.
 * This is a deterministic planning model; it does not synthesize audio itself.
 */
public final class VoicePerformancePlan {
    public static final class Capabilities {
        private final boolean delivery;
        private final boolean style;
        private final boolean rate;
        private final boolean pitch;
        private final boolean intensity;
        private final double minRate;
        private final double maxRate;
        private final double minPitch;
        private final double maxPitch;

        public Capabilities(boolean delivery, boolean style, boolean rate, boolean pitch,
                boolean intensity, double minRate, double maxRate,
                double minPitch, double maxPitch) {
            requireRange(minRate, 0.5, 2.0, "minRate");
            requireRange(maxRate, 0.5, 2.0, "maxRate");
            requireRange(minPitch, -6.0, 6.0, "minPitch");
            requireRange(maxPitch, -6.0, 6.0, "maxPitch");
            if (minRate > maxRate || minPitch > maxPitch) {
                throw new IllegalArgumentException("Capability minimum must not exceed maximum.");
            }
            this.delivery = delivery;
            this.style = style;
            this.rate = rate;
            this.pitch = pitch;
            this.intensity = intensity;
            this.minRate = minRate;
            this.maxRate = maxRate;
            this.minPitch = minPitch;
            this.maxPitch = maxPitch;
        }
    }

    private final String speakerRef;
    private final VoiceDeliveryProfile.Delivery delivery;
    private final VoiceDeliveryProfile.Style style;
    private final double speakingRate;
    private final double pitchShiftSemitones;
    private final double intensity;
    private final boolean usedNeutralFallback;

    private VoicePerformancePlan(String speakerRef, VoiceDeliveryProfile.Delivery delivery,
            VoiceDeliveryProfile.Style style, double speakingRate,
            double pitchShiftSemitones, double intensity, boolean usedNeutralFallback) {
        this.speakerRef = speakerRef;
        this.delivery = delivery;
        this.style = style;
        this.speakingRate = speakingRate;
        this.pitchShiftSemitones = pitchShiftSemitones;
        this.intensity = intensity;
        this.usedNeutralFallback = usedNeutralFallback;
    }

    public static VoicePerformancePlan from(VoiceDeliveryProfile source, Capabilities capabilities) {
        if (source == null || capabilities == null) {
            throw new IllegalArgumentException("source and capabilities must not be null.");
        }
        boolean fallback = false;
        VoiceDeliveryProfile.Delivery delivery = source.getDelivery();
        VoiceDeliveryProfile.Style style = source.getStyle();
        double rate = 1.0;
        double pitch = 0.0;
        double intensity = 0.5;

        if (capabilities.delivery) {
            if (delivery == VoiceDeliveryProfile.Delivery.UNCLEAR) {
                delivery = VoiceDeliveryProfile.Delivery.NEUTRAL;
                fallback = true;
            }
        } else {
            delivery = VoiceDeliveryProfile.Delivery.NEUTRAL;
            fallback |= source.getDelivery() != VoiceDeliveryProfile.Delivery.NEUTRAL;
        }
        if (!capabilities.style || style == VoiceDeliveryProfile.Style.UNSPECIFIED) {
            style = VoiceDeliveryProfile.Style.NEUTRAL;
            fallback |= source.getStyle() != VoiceDeliveryProfile.Style.NEUTRAL;
        }
        if (capabilities.rate) {
            rate = clamp(source.getSpeakingRate(), capabilities.minRate, capabilities.maxRate);
            fallback |= rate != source.getSpeakingRate();
        } else {
            fallback |= source.getSpeakingRate() != 1.0;
        }
        if (capabilities.pitch) {
            pitch = clamp(source.getPitchShiftSemitones(), capabilities.minPitch, capabilities.maxPitch);
            fallback |= pitch != source.getPitchShiftSemitones();
        } else {
            fallback |= source.getPitchShiftSemitones() != 0.0;
        }
        if (capabilities.intensity) {
            intensity = source.getIntensity();
        } else {
            fallback |= source.getIntensity() != 0.5;
        }
        return new VoicePerformancePlan(source.getSpeakerRef(), delivery, style,
                rate, pitch, intensity, fallback);
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
    private static void requireRange(double value, double min, double max, String field) {
        if (!Double.isFinite(value) || value < min || value > max) {
            throw new IllegalArgumentException(field + " must be finite and between " + min + " and " + max + ".");
        }
    }
    public String getSpeakerRef() { return speakerRef; }
    public VoiceDeliveryProfile.Delivery getDelivery() { return delivery; }
    public VoiceDeliveryProfile.Style getStyle() { return style; }
    public double getSpeakingRate() { return speakingRate; }
    public double getPitchShiftSemitones() { return pitchShiftSemitones; }
    public double getIntensity() { return intensity; }
    public boolean usedNeutralFallback() { return usedNeutralFallback; }
}
