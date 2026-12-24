package com.kula.aivideodescriber.model;

import org.junit.Test;
import java.util.Arrays;
import java.util.Collections;
import static org.junit.Assert.*;

public class VideoHumanCueWindowTest {
    private VideoHumanCue visual(String id, VideoHumanCue.Family family) {
        return new VideoHumanCue(id, "person_1", 100, 200, family, id,
                "Observable movement.", VideoHumanCue.Quality.CLEAR,
                EvidenceReference.Modality.VISUAL_FRAME, "frame_" + id, 0.9);
    }

    @Test
    public void requiresDistinctCueFamiliesRatherThanRepeatedFrames() {
        VideoHumanCueWindow window = new VideoHumanCueWindow("person_1", 0, 500,
                Arrays.asList(
                        visual("a", VideoHumanCue.Family.FACIAL_MOVEMENT),
                        visual("b", VideoHumanCue.Family.FACIAL_MOVEMENT),
                        visual("c", VideoHumanCue.Family.POSTURE_AND_MOTION)));
        assertEquals(2, window.countUsableCueFamilies(0.7));
        assertTrue(window.hasMultiFamilyEvidence(0.7, 2));
        assertFalse(window.hasMultiFamilyEvidence(0.7, 3));
    }

    @Test
    public void emptyWindowHasNoInterpretationEvidence() {
        VideoHumanCueWindow window = new VideoHumanCueWindow("person_1", 0, 500,
                Collections.<VideoHumanCue>emptyList());
        assertFalse(window.hasMultiFamilyEvidence(0.5, 2));
        assertTrue(window.getUsableCues(0.5).isEmpty());
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsCueForAnotherParticipant() {
        VideoHumanCue cue = new VideoHumanCue("a", "person_2", 100, 200,
                VideoHumanCue.Family.FACIAL_MOVEMENT, "smile",
                "Mouth corners move upward.", VideoHumanCue.Quality.CLEAR,
                EvidenceReference.Modality.VISUAL_FRAME, "frame_a", 0.9);
        new VideoHumanCueWindow("person_1", 0, 500,
                Collections.singletonList(cue));
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsCueOutsideWindow() {
        VideoHumanCue cue = new VideoHumanCue("a", "person_1", 100, 600,
                VideoHumanCue.Family.FACIAL_MOVEMENT, "smile",
                "Mouth corners move upward.", VideoHumanCue.Quality.CLEAR,
                EvidenceReference.Modality.VISUAL_FRAME, "frame_a", 0.9);
        new VideoHumanCueWindow("person_1", 0, 500,
                Collections.singletonList(cue));
    }

    @Test(expected = UnsupportedOperationException.class)
    public void cueListIsImmutable() {
        VideoHumanCueWindow window = new VideoHumanCueWindow("person_1", 0, 500,
                Collections.singletonList(visual("a", VideoHumanCue.Family.GAZE_AND_HEAD)));
        window.getCues().clear();
    }
}
