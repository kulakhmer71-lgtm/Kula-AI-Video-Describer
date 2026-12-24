package com.kula.aivideodescriber.model;

import org.junit.Test;
import java.util.Arrays;
import static org.junit.Assert.*;

public class VoicePerformancePlanTest {
    private VoiceDeliveryProfile source() {
        return new VoiceDeliveryProfile("speaker-2", 1000, 2200,
                VoiceDeliveryProfile.Delivery.SHOUT, VoiceDeliveryProfile.Style.URGENT,
                1.6, 4.0, 0.95, 0.9, Arrays.asList("audio-turn-2"));
    }

    @Test public void preservesSupportedExpressiveControlsWithinEngineRanges() {
        VoicePerformancePlan plan = VoicePerformancePlan.from(source(),
                new VoicePerformancePlan.Capabilities(true, true, true, true, true,
                        0.8, 1.3, -2.0, 2.0));
        assertEquals(VoiceDeliveryProfile.Delivery.SHOUT, plan.getDelivery());
        assertEquals(VoiceDeliveryProfile.Style.URGENT, plan.getStyle());
        assertEquals(1.3, plan.getSpeakingRate(), 0.0);
        assertEquals(2.0, plan.getPitchShiftSemitones(), 0.0);
        assertEquals(0.95, plan.getIntensity(), 0.0);
        assertTrue(plan.usedNeutralFallback());
        assertEquals("speaker-2", plan.getSpeakerRef());
    }

    @Test public void usesNeutralFallbackWhenEngineOnlySupportsPlainSpeech() {
        VoicePerformancePlan plan = VoicePerformancePlan.from(source(),
                new VoicePerformancePlan.Capabilities(false, false, false, false, false,
                        1.0, 1.0, 0.0, 0.0));
        assertEquals(VoiceDeliveryProfile.Delivery.NEUTRAL, plan.getDelivery());
        assertEquals(VoiceDeliveryProfile.Style.NEUTRAL, plan.getStyle());
        assertEquals(1.0, plan.getSpeakingRate(), 0.0);
        assertEquals(0.0, plan.getPitchShiftSemitones(), 0.0);
        assertEquals(0.5, plan.getIntensity(), 0.0);
        assertTrue(plan.usedNeutralFallback());
    }

    @Test(expected=IllegalArgumentException.class)
    public void rejectsInvertedCapabilityRange() {
        new VoicePerformancePlan.Capabilities(true, true, true, true, true,
                1.4, 0.8, -1.0, 1.0);
    }

    @Test(expected=IllegalArgumentException.class)
    public void rejectsMissingInputs() {
        VoicePerformancePlan.from(null,
                new VoicePerformancePlan.Capabilities(false, false, false, false, false,
                        1.0, 1.0, 0.0, 0.0));
    }
}
