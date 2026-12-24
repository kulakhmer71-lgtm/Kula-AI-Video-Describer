package com.kula.aivideodescriber.model;

import org.junit.Test;
import java.util.Arrays;
import java.util.Collections;
import static org.junit.Assert.*;

public class VideoContextIndexTest {
    private VideoEvent event(
            String id, long start, String entityRef, String speakerRef) {
        return new VideoEvent(id, start, start + 400, VideoEvent.Kind.ACTION,
                "Observed " + id, null, Collections.singletonList("evidence-" + id),
                0.9, speakerRef, entityRef, 2);
    }

    @Test
    public void groupsEntityAcrossSeparateEventsInChronologicalOrder() {
        VideoTimeline timeline = VideoTimeline.create(5000, Arrays.asList(
                event("later", 3000, "person_1", null),
                event("earlier", 500, "person_1", null),
                event("other", 1800, "person_2", null)));

        VideoContextIndex index = VideoContextIndex.from(timeline);

        assertEquals(2, index.getEntityEvents("person_1").size());
        assertEquals("earlier", index.getEntityEvents("person_1").get(0).getId());
        assertEquals("later", index.getEntityEvents("person_1").get(1).getId());
        assertEquals(1, index.getEntityEvents("person_2").size());
    }

    @Test
    public void groupsSpeakerTurnsWithoutAssumingIdentityFromAppearance() {
        VideoTimeline timeline = VideoTimeline.create(4000, Arrays.asList(
                event("turn2", 2000, null, "speaker_a"),
                event("turn1", 400, null, "speaker_a"),
                event("turn3", 3000, null, "speaker_b")));

        VideoContextIndex index = VideoContextIndex.from(timeline);

        assertEquals(2, index.getSpeakerEvents("speaker_a").size());
        assertEquals("turn1", index.getSpeakerEvents("speaker_a").get(0).getId());
        assertEquals(1, index.getSpeakerEvents("speaker_b").size());
    }

    @Test
    public void ignoresEventsWithoutContinuityReferences() {
        VideoTimeline timeline = VideoTimeline.create(2000,
                Collections.singletonList(event("unlinked", 0, null, null)));

        VideoContextIndex index = VideoContextIndex.from(timeline);

        assertTrue(index.getEventsByEntity().isEmpty());
        assertTrue(index.getEventsBySpeaker().isEmpty());
        assertTrue(index.getEntityEvents("missing").isEmpty());
        assertTrue(index.getSpeakerEvents(null).isEmpty());
    }

    @Test(expected = UnsupportedOperationException.class)
    public void entityGroupsAreImmutable() {
        VideoTimeline timeline = VideoTimeline.create(1000,
                Collections.singletonList(event("one", 0, "person_1", null)));
        VideoContextIndex.from(timeline).getEntityEvents("person_1").clear();
    }

    @Test(expected = UnsupportedOperationException.class)
    public void entityIndexMapIsImmutable() {
        VideoTimeline timeline = VideoTimeline.create(1000,
                Collections.singletonList(event("one", 0, "person_1", null)));
        VideoContextIndex.from(timeline).getEventsByEntity().clear();
    }
}
