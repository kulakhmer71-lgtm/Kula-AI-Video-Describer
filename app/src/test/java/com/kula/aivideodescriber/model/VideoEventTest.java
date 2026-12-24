package com.kula.aivideodescriber.model;

import org.junit.Test;
import java.util.List;
import static org.junit.Assert.*;

public class VideoEventTest {
    @Test
    public void acceptsGroundedEventAndNormalizesOptionalFields() {
        VideoEvent event = new VideoEvent(
                "event-1", 1200, 2400, VideoEvent.Kind.ACTION,
                "A person opens a door.", "The person may be entering the room.",
                List.of("frame-12", "audio-3"), 0.92, "speaker-1", "entity-1", 4
        );

        assertEquals("event-1", event.getId());
        assertEquals(1200, event.getStartMs());
        assertEquals(2400, event.getEndMs());
        assertEquals(2, event.getEvidenceIds().size());
        assertEquals(0.92, event.getConfidence(), 0.0001);
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsReversedTimestamps() {
        new VideoEvent("event-1", 3000, 2000, VideoEvent.Kind.ACTION,
                "A person moves.", null, List.of("frame-1"), 0.8, null, null, 2);
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsEventsWithoutEvidence() {
        new VideoEvent("event-1", 0, 1000, VideoEvent.Kind.CONTEXT,
                "A room is visible.", null, List.of(), 0.8, null, null, 1);
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsConfidenceOutsideRange() {
        new VideoEvent("event-1", 0, 1000, VideoEvent.Kind.ACTION,
                "A person moves.", null, List.of("frame-1"), 1.2, null, null, 1);
    }

    @Test(expected = UnsupportedOperationException.class)
    public void evidenceListIsImmutable() {
        VideoEvent event = new VideoEvent("event-1", 0, 1000, VideoEvent.Kind.ACTION,
                "A person moves.", null, List.of("frame-1"), 0.8, null, null, 1);
        event.getEvidenceIds().add("frame-2");
    }
}
