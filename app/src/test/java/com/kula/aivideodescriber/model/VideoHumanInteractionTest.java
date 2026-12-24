package com.kula.aivideodescriber.model;

import org.junit.Test;
import java.util.Arrays;
import java.util.Collections;
import static org.junit.Assert.*;

public class VideoHumanInteractionTest {
    @Test
    public void storesObservableAffectionateInteractionWithoutRelationshipClaim() {
        VideoHumanInteraction value = new VideoHumanInteraction(
                "person_a", "person_b", 100, 900,
                VideoHumanInteraction.Type.HUGGING,
                VideoHumanInteraction.ContactArea.MULTIPLE_AREAS,
                VideoHumanInteraction.Response.RECIPROCAL,
                "Both participants move closer and wrap their arms around each other.",
                Arrays.asList("frame_1", "frame_2"), 0.91);
        assertEquals(VideoHumanInteraction.Type.HUGGING, value.getType());
        assertEquals(VideoHumanInteraction.Response.RECIPROCAL, value.getResponse());
        assertEquals("person_b", value.getSecondPersonRef());
    }

    @Test
    public void supportsKissingAndGentleTouchAsSeparateActions() {
        VideoHumanInteraction kiss = new VideoHumanInteraction("a", "b", 0, 100,
                VideoHumanInteraction.Type.KISSING, VideoHumanInteraction.ContactArea.FACE,
                VideoHumanInteraction.Response.UNCLEAR, "Brief visible kiss.",
                Collections.singletonList("frame"), 0.8);
        VideoHumanInteraction touch = new VideoHumanInteraction("a", "b", 0, 100,
                VideoHumanInteraction.Type.CARESSING, VideoHumanInteraction.ContactArea.HAND,
                VideoHumanInteraction.Response.NOT_OBSERVED, "Gentle hand movement.",
                Collections.singletonList("frame"), 0.8);
        assertEquals(VideoHumanInteraction.Type.KISSING, kiss.getType());
        assertEquals(VideoHumanInteraction.Type.CARESSING, touch.getType());
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsSameParticipantOnBothSides() {
        new VideoHumanInteraction("same", "same", 0, 100,
                VideoHumanInteraction.Type.HUGGING, null, null, null,
                Collections.singletonList("frame"), 0.8);
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsMissingEvidence() {
        new VideoHumanInteraction("a", "b", 0, 100,
                VideoHumanInteraction.Type.HOLDING_HANDS, null, null, null,
                Collections.<String>emptyList(), 0.8);
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsInvalidConfidence() {
        new VideoHumanInteraction("a", "b", 0, 100,
                VideoHumanInteraction.Type.HOLDING_HANDS, null, null, null,
                Collections.singletonList("frame"), 1.5);
    }

    @Test(expected = UnsupportedOperationException.class)
    public void evidenceIdsAreImmutable() {
        new VideoHumanInteraction("a", "b", 0, 100,
                VideoHumanInteraction.Type.HOLDING_HANDS, null, null, null,
                Collections.singletonList("frame"), 0.8).getEvidenceIds().clear();
    }
}
