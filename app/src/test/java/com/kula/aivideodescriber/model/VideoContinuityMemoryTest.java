package com.kula.aivideodescriber.model;

import org.junit.Test;
import java.util.Arrays;
import java.util.Collections;
import static org.junit.Assert.*;

public class VideoContinuityMemoryTest {
    private VideoEvent event(String id, long start, VideoEvent.Kind kind,
                             String entity, String speaker, String evidence) {
        return new VideoEvent(id, start, start + 100, kind, "Observed " + id, null,
                Collections.singletonList(evidence), 0.8, speaker, entity, 2);
    }

    @Test
    public void tracksSameAnalyzerReferencesAcrossSceneChanges() {
        VideoTimeline timeline = VideoTimeline.create(1000, Arrays.asList(
                event("entity_a", 100, VideoEvent.Kind.ACTION, "entity_1", null, "v1"),
                event("speaker_a", 200, VideoEvent.Kind.DIALOGUE, null, "speaker_1", "a1"),
                event("scene_2", 500, VideoEvent.Kind.SCENE_CHANGE, null, null, "v2"),
                event("entity_b", 600, VideoEvent.Kind.ACTION, "entity_1", null, "v3"),
                event("speaker_b", 700, VideoEvent.Kind.DIALOGUE, null, "speaker_1", "a2")));
        VideoContinuityMemory memory = VideoContinuityMemory.from(VideoStoryContext.from(timeline));

        VideoContinuityMemory.Track entity = memory.getEntity("entity_1");
        assertNotNull(entity);
        assertTrue(entity.appearsAcrossScenes());
        assertEquals(Arrays.asList(0, 1), entity.getSceneIndices());
        assertEquals(Arrays.asList("entity_a", "entity_b"), entity.getEventIds());
        assertEquals(100, entity.getFirstSeenMs());
        assertEquals(700, memory.getSpeaker("speaker_1").getLastSeenMs());
    }

    @Test
    public void doesNotLinkEventsWithoutAnalyzerReferences() {
        VideoTimeline timeline = VideoTimeline.create(500, Collections.singletonList(
                event("unlinked", 100, VideoEvent.Kind.ACTION, null, null, "v1")));
        VideoContinuityMemory memory = VideoContinuityMemory.from(VideoStoryContext.from(timeline));
        assertTrue(memory.getEntities().isEmpty());
        assertTrue(memory.getSpeakers().isEmpty());
    }

    @Test(expected = UnsupportedOperationException.class)
    public void returnedTrackListsAreImmutable() {
        VideoTimeline timeline = VideoTimeline.create(500, Collections.singletonList(
                event("one", 100, VideoEvent.Kind.ACTION, "e1", null, "v1")));
        VideoContinuityMemory.from(VideoStoryContext.from(timeline))
                .getEntity("e1").getEventIds().add("fake");
    }
}
