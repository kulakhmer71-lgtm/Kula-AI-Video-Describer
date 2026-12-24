package com.kula.aivideodescriber.model;

import org.junit.Test;
import java.util.Arrays;
import java.util.Collections;
import static org.junit.Assert.*;

public class VideoHumanCueAssessmentTest {
    private VideoHumanCue cue(String id, VideoHumanCue.Family family,
            EvidenceReference.Modality modality, double confidence,
            VideoHumanCue.Quality quality) {
        return new VideoHumanCue(id, "person_1", 100, 200, family, id,
                "Observable cue.", quality, modality, "evidence_" + id, confidence);
    }

    @Test
    public void repeatedFramesDoNotCreateMultiCueReadiness() {
        VideoHumanCueWindow window = new VideoHumanCueWindow("person_1", 0, 500,
                Arrays.asList(
                        cue("a", VideoHumanCue.Family.FACIAL_MOVEMENT,
                                EvidenceReference.Modality.VISUAL_FRAME, 0.95,
                                VideoHumanCue.Quality.CLEAR),
                        cue("b", VideoHumanCue.Family.FACIAL_MOVEMENT,
                                EvidenceReference.Modality.VISUAL_FRAME, 0.90,
                                VideoHumanCue.Quality.CLEAR)));
        VideoHumanCueAssessment result = VideoHumanCueAssessment.assess(window, 0.7, 2);
        assertEquals(VideoHumanCueAssessment.Readiness.LIMITED_EVIDENCE,
                result.getReadiness());
        assertEquals(1, result.getDistinctFamilyCount());
    }

    @Test
    public void reportsMultiFamilyCoverageWithoutAssigningAnEmotion() {
        VideoHumanCueWindow window = new VideoHumanCueWindow("person_1", 0, 500,
                Arrays.asList(
                        cue("face", VideoHumanCue.Family.FACIAL_MOVEMENT,
                                EvidenceReference.Modality.VISUAL_FRAME, 0.9,
                                VideoHumanCue.Quality.CLEAR),
                        cue("voice", VideoHumanCue.Family.VOCAL_PROSODY,
                                EvidenceReference.Modality.AUDIO_SEGMENT, 0.8,
                                VideoHumanCue.Quality.PARTLY_VISIBLE)));
        VideoHumanCueAssessment result = VideoHumanCueAssessment.assess(window, 0.7, 2);
        assertEquals(VideoHumanCueAssessment.Readiness.MULTI_CUE_EVIDENCE,
                result.getReadiness());
        assertTrue(result.hasVisualEvidence());
        assertTrue(result.hasAudioEvidence());
        assertEquals(2, result.getEvidenceIds().size());
    }

    @Test
    public void lowQualityAndLowConfidenceCuesAreExcluded() {
        VideoHumanCueWindow window = new VideoHumanCueWindow("person_1", 0, 500,
                Arrays.asList(
                        cue("blur", VideoHumanCue.Family.FACIAL_MOVEMENT,
                                EvidenceReference.Modality.VISUAL_FRAME, 0.99,
                                VideoHumanCue.Quality.BLURRED),
                        cue("weak", VideoHumanCue.Family.POSTURE_AND_MOTION,
                                EvidenceReference.Modality.VISUAL_FRAME, 0.2,
                                VideoHumanCue.Quality.CLEAR)));
        VideoHumanCueAssessment result = VideoHumanCueAssessment.assess(window, 0.7, 2);
        assertEquals(VideoHumanCueAssessment.Readiness.INSUFFICIENT_EVIDENCE,
                result.getReadiness());
        assertEquals(0, result.getUsableCueCount());
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsNullWindow() {
        VideoHumanCueAssessment.assess(null, 0.7, 2);
    }

    @Test
    public void emptyWindowIsInsufficient() {
        VideoHumanCueWindow window = new VideoHumanCueWindow("person_1", 0, 500,
                Collections.<VideoHumanCue>emptyList());
        assertEquals(VideoHumanCueAssessment.Readiness.INSUFFICIENT_EVIDENCE,
                VideoHumanCueAssessment.assess(window, 0.5, 2).getReadiness());
    }
}
