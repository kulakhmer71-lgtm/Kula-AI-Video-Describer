package com.kula.aivideodescriber.model;

import org.junit.Test;
import static org.junit.Assert.*;

public class SpeakerVoiceAssignmentTest {
    @Test public void keepsDistinctVoiceChoiceForSpeaker() {
        SpeakerVoiceAssignment a = new SpeakerVoiceAssignment("speaker-2", "km-female-02",
                SpeakerVoiceAssignment.VoicePresentation.FEMININE,
                SpeakerVoiceAssignment.SelectionSource.USER_SELECTED);
        assertEquals("speaker-2", a.getSpeakerRef());
        assertEquals("km-female-02", a.getVoiceId());
        assertEquals(SpeakerVoiceAssignment.VoicePresentation.FEMININE, a.getPresentation());
    }
    @Test(expected=IllegalArgumentException.class) public void rejectsBlankSpeakerReference() {
        new SpeakerVoiceAssignment(" ", "voice-1",
                SpeakerVoiceAssignment.VoicePresentation.NEUTRAL,
                SpeakerVoiceAssignment.SelectionSource.APP_DEFAULT);
    }
}
