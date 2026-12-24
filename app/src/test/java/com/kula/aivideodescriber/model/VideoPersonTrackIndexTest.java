package com.kula.aivideodescriber.model;

import org.junit.Test;
import java.util.Arrays;
import java.util.Collections;
import static org.junit.Assert.*;

public class VideoPersonTrackIndexTest {
    private EvidenceReference visual(String id, long start, long end) {
        return new EvidenceReference(id, EvidenceReference.Modality.VISUAL_FRAME,
                start, end, "job-ref://" + id, 0.9, null);
    }

    private VideoPersonAppearance appearance(String person, String evidence,
            long start, long end) {
        return new VideoPersonAppearance(person, start, end,
                Collections.singletonList(evidence), 0.9,
                null, "dark hair", null, null, null, null, null, null, null,
                null, null, "standing", null, "dark shirt",
                Collections.<VideoPersonAppearance.BodyPart,
                        VideoPersonAppearance.Visibility>emptyMap());
    }

    private VideoHumanMotion motion(String person, String evidence,
            long start, long end, VideoHumanMotion.Action action) {
        return new VideoHumanMotion(person, start, end,
                Collections.singletonList(action), null, null, null,
                Collections.<VideoPersonAppearance.BodyPart>emptyList(),
                Collections.<String>emptyList(), Collections.singletonList(evidence),
                0.9, "Observed movement.");
    }

    @Test
    public void groupsValidatedObservationsByExactTrackReferenceAcrossTime() {
        VideoAnalysisSnapshot snapshot = VideoAnalysisSnapshot.create(
                2000, Collections.<VideoEvent>emptyList(),
                Arrays.asList(visual("v1", 100, 300), visual("v2", 1200, 1500)),
                Collections.<VideoEvidenceReview.Finding>emptyList(),
                Collections.<VideoNarrativeContext.Claim>emptyList(),
                Collections.<VideoTerminologyGlossary.Entry>emptyList(),
                Collections.<VideoEventRelationGraph.Relation>emptyList(),
                Arrays.asList(appearance("person_a", "v1", 100, 300),
                        appearance("person_a", "v2", 1200, 1500)),
                Collections.singletonList(motion("person_a", "v2", 1200, 1500,
                        VideoHumanMotion.Action.WALKING)));
        VideoPersonTrackIndex index = VideoPersonTrackIndex.from(snapshot);

        assertEquals(1, index.size());
        VideoPersonTrackIndex.Track track = index.getTrack("person_a");
        assertNotNull(track);
        assertEquals(100, track.getFirstSeenMs());
        assertEquals(1500, track.getLastSeenMs());
        assertEquals(2, track.getAppearances().size());
        assertEquals(1, track.getMotions().size());
        assertTrue(track.appearsInMultipleTimeRanges());
    }

    @Test
    public void doesNotMergeDifferentReferencesEvenWhenTheirDescriptionsMatch() {
        VideoAnalysisSnapshot snapshot = VideoAnalysisSnapshot.create(
                1000, Collections.<VideoEvent>emptyList(),
                Arrays.asList(visual("v1", 100, 300), visual("v2", 500, 700)),
                Collections.<VideoEvidenceReview.Finding>emptyList(),
                Collections.<VideoNarrativeContext.Claim>emptyList(),
                Collections.<VideoTerminologyGlossary.Entry>emptyList(),
                Collections.<VideoEventRelationGraph.Relation>emptyList(),
                Arrays.asList(appearance("person_a", "v1", 100, 300),
                        appearance("person_b", "v2", 500, 700)));
        VideoPersonTrackIndex index = VideoPersonTrackIndex.from(snapshot);

        assertEquals(2, index.size());
        assertNotNull(index.getTrack("person_a"));
        assertNotNull(index.getTrack("person_b"));
    }

    @Test
    public void interactionIsLinkedToBothParticipantTracks() {
        VideoHumanInteraction interaction = new VideoHumanInteraction(
                "person_a", "person_b", 400, 600,
                VideoHumanInteraction.Type.HUGGING,
                VideoHumanInteraction.ContactArea.MULTIPLE_AREAS,
                VideoHumanInteraction.Response.UNCLEAR,
                "Two people are in close physical contact.",
                Collections.singletonList("interaction_frame"), 0.85);
        VideoAnalysisSnapshot snapshot = VideoAnalysisSnapshot.create(
                1000, Collections.<VideoEvent>emptyList(),
                Collections.singletonList(visual("interaction_frame", 400, 600)),
                Collections.<VideoEvidenceReview.Finding>emptyList(),
                Collections.<VideoNarrativeContext.Claim>emptyList(),
                Collections.<VideoTerminologyGlossary.Entry>emptyList(),
                Collections.<VideoEventRelationGraph.Relation>emptyList(),
                Collections.<VideoPersonAppearance>emptyList(),
                Collections.<VideoHumanMotion>emptyList(),
                Collections.<VideoHumanAffect>emptyList(),
                Collections.<VideoApparentAge>emptyList(),
                Collections.singletonList(interaction));
        VideoPersonTrackIndex index = VideoPersonTrackIndex.from(snapshot);

        assertEquals(1, index.getTrack("person_a").getInteractions().size());
        assertEquals(1, index.getTrack("person_b").getInteractions().size());
        assertEquals(400, index.getTrack("person_a").getFirstSeenMs());
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsNullSnapshot() {
        VideoPersonTrackIndex.from(null);
    }

    @Test(expected = UnsupportedOperationException.class)
    public void trackCollectionsAreImmutable() {
        VideoAnalysisSnapshot snapshot = VideoAnalysisSnapshot.create(
                1000, Collections.<VideoEvent>emptyList(),
                Collections.singletonList(visual("v1", 100, 300)),
                Collections.<VideoEvidenceReview.Finding>emptyList(),
                Collections.<VideoNarrativeContext.Claim>emptyList(),
                Collections.<VideoTerminologyGlossary.Entry>emptyList(),
                Collections.<VideoEventRelationGraph.Relation>emptyList(),
                Collections.singletonList(appearance("person_a", "v1", 100, 300)));
        VideoPersonTrackIndex.from(snapshot).getTrack("person_a")
                .getAppearances().clear();
    }
}
