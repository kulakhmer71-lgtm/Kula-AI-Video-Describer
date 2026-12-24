package com.kula.aivideodescriber.model;

import org.junit.Test;
import java.util.Arrays;
import static org.junit.Assert.*;

public class VideoHumanAffectTest {
    @Test
    public void storesCautiousAffectAndInteractionTone() {
        VideoHumanAffect value = new VideoHumanAffect("person_1", 100, 800,
                VideoHumanAffect.Affect.JOY,
                VideoHumanAffect.InteractionTone.AFFECTIONATE,
                VideoHumanAffect.EvidenceModality.AUDIO_VISUAL,
                "Smiling, relaxed posture, and warm conversational tone.",
                Arrays.asList("frame_1", "audio_1"), 0.82);
        assertEquals(VideoHumanAffect.Affect.JOY, value.getApparentAffect());
        assertEquals(VideoHumanAffect.InteractionTone.AFFECTIONATE, value.getInteractionTone());
        assertEquals(2, value.getEvidenceIds().size());
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsMissingEvidence() {
        new VideoHumanAffect("person_1", 0, 100,
                VideoHumanAffect.Affect.SADNESS, null,
                VideoHumanAffect.EvidenceModality.VISUAL, "downcast gaze",
                java.util.Collections.<String>emptyList(), 0.7);
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsConfidenceOutsideRange() {
        new VideoHumanAffect("person_1", 0, 100,
                VideoHumanAffect.Affect.ANGER, null,
                VideoHumanAffect.EvidenceModality.AUDIO, "raised voice",
                java.util.Collections.singletonList("audio_1"), 1.1);
    }

    @Test(expected = UnsupportedOperationException.class)
    public void evidenceIdsAreImmutable() {
        new VideoHumanAffect("person_1", 0, 100,
                VideoHumanAffect.Affect.CALM, null,
                VideoHumanAffect.EvidenceModality.VISUAL, "relaxed expression",
                java.util.Collections.singletonList("frame_1"), 0.8)
                .getEvidenceIds().clear();
    }
}
