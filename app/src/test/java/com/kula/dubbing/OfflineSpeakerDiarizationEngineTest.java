package com.kula.dubbing;

import org.junit.Test;
import java.util.Arrays;
import java.util.Collections;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class OfflineSpeakerDiarizationEngineTest {
    @Test public void appliesDetectedSpeakersByMaximumTimelineOverlap() {
        String input = "[0-1000] hello\n[1000-2000] world\n[2000-3000] again";
        String actual = OfflineSpeakerDiarizationEngine.applyToTranscript(input, Arrays.asList(
                new OfflineSpeakerDiarizationEngine.SpeakerTurn(0, 900, 4, 0.9f),
                new OfflineSpeakerDiarizationEngine.SpeakerTurn(1100, 1900, 8, 0.8f),
                new OfflineSpeakerDiarizationEngine.SpeakerTurn(2100, 2900, 4, 0.9f)));
        assertEquals("[0-1000] [speaker=A] hello\n"
                + "[1000-2000] [speaker=B] world\n"
                + "[2000-3000] [speaker=A] again\n", actual);
    }

    @Test public void leavesTranscriptUnchangedWhenNoSpeakerTurnsExist() {
        String input = "[0-1000] hello";
        assertEquals(input, OfflineSpeakerDiarizationEngine.applyToTranscript(input,
                Collections.emptyList()));
    }

    @Test public void mapsMoreThanThreeClustersToThirdAvailableVoice() {
        String input = "[0-100] one\n[100-200] two\n[200-300] three\n[300-400] four";
        String actual = OfflineSpeakerDiarizationEngine.applyToTranscript(input, Arrays.asList(
                new OfflineSpeakerDiarizationEngine.SpeakerTurn(0, 100, 0, 1f),
                new OfflineSpeakerDiarizationEngine.SpeakerTurn(100, 200, 1, 1f),
                new OfflineSpeakerDiarizationEngine.SpeakerTurn(200, 300, 2, 1f),
                new OfflineSpeakerDiarizationEngine.SpeakerTurn(300, 400, 3, 1f)));
        assertTrue(actual.contains("[300-400] [speaker=C] four"));
    }
}
