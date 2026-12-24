package com.kula.aivideodescriber.model;

import org.junit.Test;
import java.util.Arrays;
import java.util.Collections;
import static org.junit.Assert.*;

public class AudioTurnTimelineTest {
    private AudioSpeechTurn speech(String id, long start, long end, String speaker) {
        return new AudioSpeechTurn(id, start, end, AudioSpeechTurn.Kind.SPEECH,
                speaker, "hello", "en", "audio-" + id, 0.9, 0.85);
    }

    @Test public void sortsTurnsAndPreservesOverlappingSpeakers() {
        AudioSpeechTurn first = speech("turn-a", 1000, 2600, "speaker-1");
        AudioSpeechTurn second = speech("turn-b", 1800, 3000, "speaker-2");
        AudioTurnTimeline timeline = new AudioTurnTimeline(5000,
                Arrays.asList(second, first));
        assertEquals(2, timeline.getTurnCount());
        assertEquals("turn-a", timeline.getTurns().get(0).getId());
        assertEquals("turn-b", timeline.getTurns().get(1).getId());
        assertTrue(timeline.getTurns().get(0).getEndMs()
                > timeline.getTurns().get(1).getStartMs());
    }

    @Test public void allowsUnknownSpeakerWithoutInventingIdentity() {
        AudioSpeechTurn turn = new AudioSpeechTurn("turn-unknown", 0, 500,
                AudioSpeechTurn.Kind.SPEECH, null, "words", "fr",
                "audio-unknown", 0.7, 0.0);
        assertNull(turn.getSpeakerRef());
        assertFalse(turn.hasAssignedSpeaker(0.5));
    }

    @Test public void representsNonSpeechVocalization() {
        AudioSpeechTurn turn = new AudioSpeechTurn("laugh-1", 700, 1100,
                AudioSpeechTurn.Kind.LAUGHTER, "speaker-1", null, null,
                "audio-laugh", 0.95, 0.9);
        assertEquals(AudioSpeechTurn.Kind.LAUGHTER, turn.getKind());
        assertNull(turn.getTranscript());
    }

    @Test(expected=IllegalArgumentException.class)
    public void rejectsTurnBeyondVideoDuration() {
        new AudioTurnTimeline(1000,
                Collections.singletonList(speech("late", 900, 1200, "speaker-1")));
    }

    @Test(expected=IllegalArgumentException.class)
    public void rejectsDuplicateTurnIds() {
        AudioSpeechTurn a = speech("same", 0, 400, "speaker-1");
        AudioSpeechTurn b = speech("same", 500, 900, "speaker-2");
        new AudioTurnTimeline(1000, Arrays.asList(a, b));
    }

    @Test(expected=IllegalArgumentException.class)
    public void rejectsTranscriptOnNonSpeechEvent() {
        new AudioSpeechTurn("laugh-bad", 0, 200, AudioSpeechTurn.Kind.LAUGHTER,
                "speaker-1", "ha", null, "audio-1", 0.9, 0.9);
    }

    @Test(expected=UnsupportedOperationException.class)
    public void exposesImmutableTurnList() {
        AudioTurnTimeline timeline = new AudioTurnTimeline(1000,
                Collections.singletonList(speech("turn", 0, 300, "speaker-1")));
        timeline.getTurns().clear();
    }
}
