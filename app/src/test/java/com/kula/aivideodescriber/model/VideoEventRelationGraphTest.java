package com.kula.aivideodescriber.model;

import org.junit.Test;
import java.util.Arrays;
import java.util.Collections;
import static org.junit.Assert.*;

public class VideoEventRelationGraphTest {
    private VideoEvent event(String id, long start, long end) {
        return new VideoEvent(id, start, end, VideoEvent.Kind.ACTION, "Observed " + id,
                null, Collections.singletonList("evidence_" + id), 0.9, null, null, 2);
    }

    @Test
    public void indexesIncomingAndOutgoingRelations() {
        VideoTimeline timeline = VideoTimeline.create(1000, Arrays.asList(
                event("approach", 100, 200), event("open_door", 300, 400)));
        VideoEventRelationGraph.Relation relation = new VideoEventRelationGraph.Relation(
                "r1", "approach", "open_door",
                VideoEventRelationGraph.RelationType.PRECEDES,
                "The approach is observed before the door opens.", 0.95);
        VideoEventRelationGraph graph = VideoEventRelationGraph.create(
                timeline, Collections.singletonList(relation));

        assertEquals(1, graph.getOutgoing("approach").size());
        assertEquals("r1", graph.getIncoming("open_door").get(0).getId());
        assertTrue(graph.getIncoming("approach").isEmpty());
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsUnknownEventReference() {
        VideoTimeline timeline = VideoTimeline.create(500,
                Collections.singletonList(event("known", 100, 200)));
        VideoEventRelationGraph.create(timeline, Collections.singletonList(
                new VideoEventRelationGraph.Relation("r", "known", "missing",
                        VideoEventRelationGraph.RelationType.RESPONDS_TO,
                        "Response link", 0.8)));
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsChronologicallyInvalidPrecedesRelation() {
        VideoTimeline timeline = VideoTimeline.create(500, Arrays.asList(
                event("later", 300, 400), event("earlier", 100, 200)));
        VideoEventRelationGraph.create(timeline, Collections.singletonList(
                new VideoEventRelationGraph.Relation("r", "later", "earlier",
                        VideoEventRelationGraph.RelationType.PRECEDES,
                        "Invalid order", 0.8)));
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsSelfRelations() {
        new VideoEventRelationGraph.Relation("r", "same", "same",
                VideoEventRelationGraph.RelationType.SAME_ACTIVITY, "Self link", 0.8);
    }

    @Test(expected = UnsupportedOperationException.class)
    public void relationIndexIsImmutable() {
        VideoTimeline timeline = VideoTimeline.create(500,
                Collections.singletonList(event("one", 100, 200)));
        VideoEventRelationGraph.create(timeline, Collections.<VideoEventRelationGraph.Relation>emptyList())
                .getOutgoing("one").add(null);
    }
}
