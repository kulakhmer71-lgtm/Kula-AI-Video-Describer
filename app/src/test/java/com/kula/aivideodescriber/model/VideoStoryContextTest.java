package com.kula.aivideodescriber.model;

import org.junit.Test;
import java.util.Arrays;
import java.util.Collections;
import static org.junit.Assert.*;

public class VideoStoryContextTest {
    private VideoEvent event(String id, long start, long end, VideoEvent.Kind kind,
                             String entityRef) {
        return new VideoEvent(id, start, end, kind, "Observed " + id, null,
                Collections.singletonList("evidence-" + id), 0.9,
                null, entityRef, 2);
    }

    @Test
    public void groupsChronologicalEventsByExplicitSceneBoundaries() {
        VideoTimeline timeline = VideoTimeline.create(10000, Arrays.asList(
                event("action2", 6200, 6800, VideoEvent.Kind.ACTION, "person_1"),
                event("scene2", 6000, 6000, VideoEvent.Kind.SCENE_CHANGE, null),
                event("action1", 1000, 1800, VideoEvent.Kind.ACTION, "person_1"),
                event("scene1", 0, 0, VideoEvent.Kind.SCENE_CHANGE, null),
                event("opening", 300, 500, VideoEvent.Kind.DIALOGUE, null)));

        VideoStoryContext story = VideoStoryContext.from(timeline);

        assertEquals(2, story.getScenes().size());
        assertEquals(0L, story.getScenes().get(0).getStartMs());
        assertEquals(6000L, story.getScenes().get(0).getEndMs());
        assertEquals(Arrays.asList("scene1", "opening", "action1"),
                ids(story.getScenes().get(0)));
        assertEquals(6000L, story.getScenes().get(1).getStartMs());
        assertEquals(10000L, story.getScenes().get(1).getEndMs());
        assertEquals(Arrays.asList("scene2", "action2"),
                ids(story.getScenes().get(1)));
    }

    @Test
    public void createsOneWholeVideoSceneWhenNoBoundaryWasDetected() {
        VideoTimeline timeline = VideoTimeline.create(5000,
                Collections.singletonList(event("action", 1200, 2000,
                        VideoEvent.Kind.ACTION, null)));

        VideoStoryContext story = VideoStoryContext.from(timeline);

        assertEquals(1, story.getScenes().size());
        assertEquals(0L, story.getScenes().get(0).getStartMs());
        assertEquals(5000L, story.getScenes().get(0).getEndMs());
    }

    @Test
    public void lookupUsesStartInclusiveAndEndExclusiveBoundaries() {
        VideoTimeline timeline = VideoTimeline.create(9000, Arrays.asList(
                event("scene2", 4000, 4000, VideoEvent.Kind.SCENE_CHANGE, null)));

        VideoStoryContext story = VideoStoryContext.from(timeline);

        assertEquals(0, story.getSceneAt(3999).getIndex());
        assertEquals(1, story.getSceneAt(4000).getIndex());
        assertNull(story.getSceneAt(-1));
        assertNull(story.getSceneAt(9000));
    }

    @Test
    public void exposesExistingEntityAndSpeakerContinuityWithoutInventingRefs() {
        VideoTimeline timeline = VideoTimeline.create(5000, Arrays.asList(
                event("linked", 100, 400, VideoEvent.Kind.ACTION, "entity_1"),
                event("unlinked", 800, 1200, VideoEvent.Kind.ACTION, null)));

        VideoStoryContext story = VideoStoryContext.from(timeline);

        assertEquals(1, story.getContinuityIndex().getEntityEvents("entity_1").size());
        assertTrue(story.getContinuityIndex().getEventsBySpeaker().isEmpty());
    }

    @Test(expected = UnsupportedOperationException.class)
    public void sceneListIsImmutable() {
        VideoStoryContext story = VideoStoryContext.from(
                VideoTimeline.create(1000, Collections.<VideoEvent>emptyList()));
        story.getScenes().clear();
    }

    private java.util.List<String> ids(VideoStoryContext.Scene scene) {
        java.util.List<String> result = new java.util.ArrayList<>();
        for (VideoEvent event : scene.getEvents()) {
            result.add(event.getId());
        }
        return result;
    }
}
