package com.kula.aivideodescriber.model;

import org.junit.Test;
import java.util.Arrays;
import java.util.Collections;
import static org.junit.Assert.*;

public class VideoNarrativeContextTest {
    private VideoEvent event(String id, long start, long end, VideoEvent.Kind kind) {
        return new VideoEvent(id, start, end, kind, "Observed " + id, null,
                Collections.singletonList("evidence_" + id), 0.9, null, null, 2);
    }

    private VideoNarrativeContext.Claim claim(String id,
            VideoNarrativeContext.ClaimType type, VideoNarrativeContext.Scope scope,
            int scene, String text, String... eventIds) {
        return new VideoNarrativeContext.Claim(id, type, scope, scene, text, 0.9,
                Arrays.asList(eventIds), Collections.<String>emptyList());
    }

    private VideoStoryContext story() {
        return VideoStoryContext.from(VideoTimeline.create(1000, Arrays.asList(
                event("scene_1", 0, 0, VideoEvent.Kind.SCENE_CHANGE),
                event("action_1", 100, 200, VideoEvent.Kind.ACTION),
                event("scene_2", 500, 500, VideoEvent.Kind.SCENE_CHANGE),
                event("action_2", 600, 800, VideoEvent.Kind.ACTION))));
    }

    private VideoEvidenceReview review() {
        return VideoEvidenceReview.create(
                VideoTimeline.create(1000, Arrays.asList(
                        event("scene_1", 0, 0, VideoEvent.Kind.SCENE_CHANGE),
                        event("action_1", 100, 200, VideoEvent.Kind.ACTION),
                        event("scene_2", 500, 500, VideoEvent.Kind.SCENE_CHANGE),
                        event("action_2", 600, 800, VideoEvent.Kind.ACTION))),
                Collections.<VideoEvidenceReview.Finding>emptyList());
    }

    @Test
    public void groupsClaimsBySceneAndOrdersThemByEvidenceTime() {
        VideoNarrativeContext context = VideoNarrativeContext.create(story(), review(),
                Arrays.asList(
                        claim("later", VideoNarrativeContext.ClaimType.OBSERVATION,
                                VideoNarrativeContext.Scope.SCENE, 1, "Later action.", "action_2"),
                        claim("earlier", VideoNarrativeContext.ClaimType.OBSERVATION,
                                VideoNarrativeContext.Scope.SCENE, 0, "Earlier action.", "action_1"),
                        claim("whole", VideoNarrativeContext.ClaimType.INTERPRETATION,
                                VideoNarrativeContext.Scope.WHOLE_VIDEO, -1,
                                "The events may be connected.", "action_1", "action_2")));
        assertEquals(1, context.getClaimsForScene(0).size());
        assertEquals("earlier", context.getClaimsForScene(0).get(0).getId());
        assertEquals(1, context.getClaimsForScene(1).size());
        assertEquals(1, context.getWholeVideoClaims().size());
        assertEquals(3, context.getClaims().size());
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsUnknownEventReference() {
        VideoNarrativeContext.create(story(), review(), Collections.singletonList(
                claim("bad", VideoNarrativeContext.ClaimType.OBSERVATION,
                        VideoNarrativeContext.Scope.SCENE, 0, "Unsupported.", "missing")));
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsClaimAssignedToWrongScene() {
        VideoNarrativeContext.create(story(), review(), Collections.singletonList(
                claim("bad", VideoNarrativeContext.ClaimType.OBSERVATION,
                        VideoNarrativeContext.Scope.SCENE, 0, "Wrong scene.", "action_2")));
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsUnknownScene() {
        VideoNarrativeContext.create(story(), review(), Collections.singletonList(
                claim("bad", VideoNarrativeContext.ClaimType.OBSERVATION,
                        VideoNarrativeContext.Scope.SCENE, 8, "Missing scene.", "action_1")));
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsInvalidConfidence() {
        new VideoNarrativeContext.Claim("bad", VideoNarrativeContext.ClaimType.INTERPRETATION,
                VideoNarrativeContext.Scope.WHOLE_VIDEO, -1, "Maybe.", 1.1,
                Collections.singletonList("event"), Collections.<String>emptyList());
    }

    @Test(expected = UnsupportedOperationException.class)
    public void claimsAreImmutable() {
        VideoNarrativeContext.create(story(), review(), Collections.singletonList(
                claim("claim", VideoNarrativeContext.ClaimType.OBSERVATION,
                        VideoNarrativeContext.Scope.SCENE, 0, "A grounded claim.", "action_1")))
                .getClaims().clear();
    }
}
