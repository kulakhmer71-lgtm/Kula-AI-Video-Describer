package com.kula.aivideodescriber.model;

import org.junit.Test;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import static org.junit.Assert.*;

public class VideoTimelineTest {
    private VideoEvent event(String id, long start, long end, VideoEvent.Kind kind) {
        return new VideoEvent(id, start, end, kind, "Observed event " + id,
                null, Collections.singletonList("evidence-" + id), 0.9,
                null, null, 2);
    }

    @Test
    public void sortsEventsByStartThenEndThenId() {
        VideoEvent later = event("b", 2000, 2500, VideoEvent.Kind.ACTION);
        VideoEvent sameStartLonger = event("c", 1000, 1800, VideoEvent.Kind.SOUND);
        VideoEvent sameStartShorter = event("a", 1000, 1200, VideoEvent.Kind.DIALOGUE);

        VideoTimeline timeline = VideoTimeline.create(5000,
                Arrays.asList(later, sameStartLonger, sameStartShorter));

        assertEquals(Arrays.asList("a", "c", "b"), Arrays.asList(
                timeline.getEvents().get(0).getId(),
                timeline.getEvents().get(1).getId(),
                timeline.getEvents().get(2).getId()));
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsEventPastVideoDuration() {
        VideoTimeline.create(1000,
                Collections.singletonList(event("late", 900, 1200, VideoEvent.Kind.ACTION)));
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsDuplicateEventIds() {
        VideoTimeline.create(3000, Arrays.asList(
                event("same", 0, 500, VideoEvent.Kind.ACTION),
                event("same", 700, 900, VideoEvent.Kind.SOUND)));
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsNegativeDuration() {
        VideoTimeline.create(-1, Collections.<VideoEvent>emptyList());
    }

    @Test
    public void filtersEventsByKindWithoutChangingChronology() {
        VideoTimeline timeline = VideoTimeline.create(4000, Arrays.asList(
                event("sound", 2000, 2500, VideoEvent.Kind.SOUND),
                event("dialogue", 500, 900, VideoEvent.Kind.DIALOGUE),
                event("action", 1000, 1800, VideoEvent.Kind.ACTION)));

        List<VideoEvent> dialogue = timeline.getEventsOfKind(VideoEvent.Kind.DIALOGUE);
        assertEquals(1, dialogue.size());
        assertEquals("dialogue", dialogue.get(0).getId());
    }

    @Test(expected = UnsupportedOperationException.class)
    public void timelineEventsAreImmutable() {
        VideoTimeline timeline = VideoTimeline.create(1000,
                Collections.singletonList(event("one", 0, 500, VideoEvent.Kind.ACTION)));
        timeline.getEvents().clear();
    }
}
