package com.kula.aivideodescriber.model;

import org.junit.Test;
import static org.junit.Assert.*;

public class VideoHumanCueTest {
    @Test
    public void storesTimestampedVisualCueAndEvidence() {
        VideoHumanCue cue = new VideoHumanCue("cue_1", "person_1", 100, 250,
                VideoHumanCue.Family.FACIAL_MOVEMENT, "smile_like_mouth_movement",
                "The corners of the mouth move upward.", VideoHumanCue.Quality.CLEAR,
                EvidenceReference.Modality.VISUAL_FRAME, "frame_1", 0.91);
        assertEquals(100, cue.getStartMs());
        assertEquals("frame_1", cue.getEvidenceId());
        assertTrue(cue.isUsableForInterpretation(0.8));
    }

    @Test
    public void unclearCueIsNotUsableForInterpretation() {
        VideoHumanCue cue = new VideoHumanCue("cue_2", "person_1", 100, 250,
                VideoHumanCue.Family.GAZE_AND_HEAD, "gaze_unclear",
                "Gaze direction cannot be determined.", VideoHumanCue.Quality.UNCLEAR,
                EvidenceReference.Modality.VISUAL_FRAME, "frame_2", 0.99);
        assertFalse(cue.isUsableForInterpretation(0.5));
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsVocalCueWithoutAudioEvidence() {
        new VideoHumanCue("cue_3", "person_1", 0, 100,
                VideoHumanCue.Family.VOCAL_PROSODY, "raised_volume",
                "Voice is louder in this segment.", VideoHumanCue.Quality.CLEAR,
                EvidenceReference.Modality.VISUAL_FRAME, "frame_3", 0.8);
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsVisualCueWithAudioOnlyEvidence() {
        new VideoHumanCue("cue_4", "person_1", 0, 100,
                VideoHumanCue.Family.POSTURE_AND_MOTION, "leaning_forward",
                "Upper body leans forward.", VideoHumanCue.Quality.CLEAR,
                EvidenceReference.Modality.AUDIO_SEGMENT, "audio_4", 0.8);
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsInvalidConfidence() {
        new VideoHumanCue("cue_5", "person_1", 0, 100,
                VideoHumanCue.Family.HAND_AND_GESTURE, "hand_wave",
                "One hand moves side to side.", VideoHumanCue.Quality.CLEAR,
                EvidenceReference.Modality.VISUAL_FRAME, "frame_5", 1.2);
    }
}
