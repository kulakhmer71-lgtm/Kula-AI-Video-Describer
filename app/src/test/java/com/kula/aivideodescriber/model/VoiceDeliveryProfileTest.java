package com.kula.aivideodescriber.model;

import org.junit.Test;
import java.util.Arrays;
import static org.junit.Assert.*;

public class VoiceDeliveryProfileTest {
    @Test public void preservesExpressiveDeliveryAndTiming() {
        VoiceDeliveryProfile p = new VoiceDeliveryProfile("speaker-1", 1200, 2400,
                VoiceDeliveryProfile.Delivery.SHOUT, VoiceDeliveryProfile.Style.URGENT,
                1.25, 1.5, 0.95, 0.92, Arrays.asList("audio-1"));
        assertEquals(VoiceDeliveryProfile.Delivery.SHOUT, p.getDelivery());
        assertEquals(VoiceDeliveryProfile.Style.URGENT, p.getStyle());
        assertEquals(1.25, p.getSpeakingRate(), 0.0);
        assertEquals(1200, p.getStartMs());
        assertEquals(2400, p.getEndMs());
    }
    @Test(expected=IllegalArgumentException.class) public void rejectsPitchOutsideSafeRange() {
        new VoiceDeliveryProfile("speaker-1", 0, 100, VoiceDeliveryProfile.Delivery.SOFT,
                VoiceDeliveryProfile.Style.GENTLE, 1.0, 7.0, 0.2, 0.8, Arrays.asList("audio-1"));
    }
    @Test(expected=IllegalArgumentException.class) public void requiresEvidence() {
        new VoiceDeliveryProfile("speaker-1", 0, 100, VoiceDeliveryProfile.Delivery.NEUTRAL,
                VoiceDeliveryProfile.Style.NEUTRAL, 1.0, 0.0, 0.5, 0.8,
                java.util.Collections.<String>emptyList());
    }
    @Test(expected=UnsupportedOperationException.class) public void evidenceIsImmutable() {
        VoiceDeliveryProfile p = new VoiceDeliveryProfile("speaker-1", 0, 100,
                VoiceDeliveryProfile.Delivery.WHISPER, VoiceDeliveryProfile.Style.GENTLE,
                0.8, -1.0, 0.1, 0.9, Arrays.asList("audio-1"));
        p.getEvidenceIds().clear();
    }
}
