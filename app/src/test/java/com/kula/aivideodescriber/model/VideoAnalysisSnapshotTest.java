package com.kula.aivideodescriber.model;

import org.junit.Test;
import java.util.Arrays;
import java.util.Collections;
import static org.junit.Assert.*;

public class VideoAnalysisSnapshotTest {
    private VideoEvent event(String id, long start, long end,
                             VideoEvent.Kind kind, String... evidenceIds) {
        return new VideoEvent(id, start, end, kind, "Observed " + id, null,
                Arrays.asList(evidenceIds), 0.9, null, null, 2);
    }

    private EvidenceReference evidence(String id, EvidenceReference.Modality modality,
                                       long start, long end) {
        return new EvidenceReference(id, modality, start, end,
                "job-ref://" + id, 0.9, null);
    }

    @Test
    public void createsOneConsistentSnapshotAcrossAllFoundationModels() {
        VideoEvent scene = event("scene_1", 0, 0, VideoEvent.Kind.SCENE_CHANGE, "frame_1");
        VideoEvent action = event("action_1", 100, 400, VideoEvent.Kind.ACTION,
                "frame_2", "speech_1", "ocr_1");
        VideoEvidenceReview.Finding uncertainty = new VideoEvidenceReview.Finding(
                "review_1", VideoEvidenceReview.FindingType.UNCERTAINTY,
                VideoEvidenceReview.Severity.LOW, "The sign is partly obscured.",
                Collections.singletonList("action_1"));

        VideoAnalysisSnapshot snapshot = VideoAnalysisSnapshot.create(
                1000,
                Arrays.asList(action, scene),
                Arrays.asList(
                        evidence("frame_1", EvidenceReference.Modality.VISUAL_FRAME, 0, 0),
                        evidence("frame_2", EvidenceReference.Modality.VISUAL_FRAME, 100, 400),
                        evidence("speech_1", EvidenceReference.Modality.SPEECH_TRANSCRIPT, 150, 350),
                        evidence("ocr_1", EvidenceReference.Modality.OCR_TEXT, 200, 250)),
                Collections.singletonList(uncertainty));

        assertEquals(1000, snapshot.getDurationMs());
        assertEquals(Arrays.asList("scene_1", "action_1"), snapshot.getEventIds());
        assertEquals(4, snapshot.getEvidenceIndex().getEvidenceById().size());
        assertEquals(3, snapshot.getEvidenceIndex().getEvidenceForEvent("action_1").size());
        assertEquals(1, snapshot.getStoryContext().getScenes().size());
        assertEquals(1, snapshot.getEvidenceReview().getFindings().size());
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsSnapshotWhenEventHasMissingEvidence() {
        VideoAnalysisSnapshot.create(1000,
                Collections.singletonList(event("action", 100, 200,
                        VideoEvent.Kind.ACTION, "missing")),
                Collections.<EvidenceReference>emptyList(),
                Collections.<VideoEvidenceReview.Finding>emptyList());
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsSnapshotWhenReviewReferencesUnknownEvent() {
        VideoEvidenceReview.Finding finding = new VideoEvidenceReview.Finding(
                "finding", VideoEvidenceReview.FindingType.UNCERTAINTY,
                VideoEvidenceReview.Severity.LOW, "Unclear.",
                Collections.singletonList("not_in_timeline"));
        VideoAnalysisSnapshot.create(1000,
                Collections.<VideoEvent>emptyList(),
                Collections.<EvidenceReference>emptyList(),
                Collections.singletonList(finding));
    }

    @Test
    public void permitsAnEmptyButExplicitlyUnanalyzedJob() {
        VideoAnalysisSnapshot snapshot = VideoAnalysisSnapshot.create(
                0, Collections.<VideoEvent>emptyList(),
                Collections.<EvidenceReference>emptyList(),
                Collections.<VideoEvidenceReview.Finding>emptyList());

        assertTrue(snapshot.getEventIds().isEmpty());
        assertTrue(snapshot.getEvidenceIndex().getEvidenceById().isEmpty());
        assertTrue(snapshot.getEvidenceReview().getFindings().isEmpty());
        assertTrue(snapshot.getStoryContext().getScenes().isEmpty());
    }

    @Test(expected = UnsupportedOperationException.class)
    public void eventIdListIsImmutable() {
        VideoAnalysisSnapshot.create(1000,
                Collections.<VideoEvent>emptyList(),
                Collections.<EvidenceReference>emptyList(),
                Collections.<VideoEvidenceReview.Finding>emptyList())
                .getEventIds().add("fake");
    }
    @Test
    public void includesValidatedNarrativeClaimsWhenProvided() {
        VideoEvent scene = event("scene", 0, 0, VideoEvent.Kind.SCENE_CHANGE, "evidence_scene");
        VideoEvent action = event("action", 100, 300, VideoEvent.Kind.ACTION, "evidence_action");
        VideoNarrativeContext.Claim claim = new VideoNarrativeContext.Claim(
                "claim", VideoNarrativeContext.ClaimType.OBSERVATION,
                VideoNarrativeContext.Scope.SCENE, 0, "A person opens a box.", 0.95,
                Collections.singletonList("action"), Collections.<String>emptyList());
        VideoAnalysisSnapshot snapshot = VideoAnalysisSnapshot.create(1000,
                Arrays.asList(scene, action), Arrays.asList(
                        evidence("evidence_scene", EvidenceReference.Modality.VISUAL_FRAME, 0, 0),
                        evidence("evidence_action", EvidenceReference.Modality.VISUAL_FRAME, 100, 300)),
                Collections.<VideoEvidenceReview.Finding>emptyList(),
                Collections.singletonList(claim),
                Collections.singletonList(new VideoTerminologyGlossary.Entry(
                        "person_name", "Sokha", "សុខា", "km",
                        VideoTerminologyGlossary.Category.PERSON_NAME,
                        Collections.<String>emptyList(), Collections.singletonList("action"), 0.9)));
        assertEquals(1, snapshot.getNarrativeContext().getClaimsForScene(0).size());
        assertEquals("claim", snapshot.getNarrativeContext().getClaimsForScene(0).get(0).getId());
        assertEquals("សុខា", snapshot.getTerminologyGlossary().find("Sokha").getKhmerTerm());
    }


    @Test
    public void includesValidatedEventRelationshipsInSnapshot() {
        VideoEvent first = event("approach", 100, 200, VideoEvent.Kind.ACTION, "e1");
        VideoEvent second = event("open", 300, 400, VideoEvent.Kind.ACTION, "e2");
        VideoEventRelationGraph.Relation relation = new VideoEventRelationGraph.Relation(
                "relation_1", "approach", "open",
                VideoEventRelationGraph.RelationType.PRECEDES,
                "The approach happens before the door opens.", 0.9);
        VideoAnalysisSnapshot snapshot = VideoAnalysisSnapshot.create(
                1000, Arrays.asList(first, second),
                Arrays.asList(
                        evidence("e1", EvidenceReference.Modality.VISUAL_FRAME, 100, 200),
                        evidence("e2", EvidenceReference.Modality.VISUAL_FRAME, 300, 400)),
                Collections.<VideoEvidenceReview.Finding>emptyList(),
                Collections.<VideoNarrativeContext.Claim>emptyList(),
                Collections.<VideoTerminologyGlossary.Entry>emptyList(),
                Collections.singletonList(relation));
        assertEquals(1, snapshot.getRelationGraph().getOutgoing("approach").size());
        assertEquals("relation_1",
                snapshot.getRelationGraph().getIncoming("open").get(0).getId());
    }


    @Test
    public void includesPersonAppearanceOnlyWithMatchingVisualEvidence() {
        VideoEvent action = event("person_action", 100, 500, VideoEvent.Kind.ACTION, "visual_1");
        VideoPersonAppearance appearance = new VideoPersonAppearance(
                "person_1", 100, 500, Collections.singletonList("visual_1"), 0.94,
                "oval", "short dark hair", "eyes open", "arched eyebrows",
                "straight nose", "smiling", "ears partly visible", null,
                "smiling", VideoPersonAppearance.BodyBuild.AVERAGE,
                "average build", "standing upright", "raises the left hand",
                "blue shirt and dark trousers",
                Collections.singletonMap(VideoPersonAppearance.BodyPart.LEFT_HAND,
                        VideoPersonAppearance.Visibility.CLEAR));
        VideoAnalysisSnapshot snapshot = VideoAnalysisSnapshot.create(
                1000, Collections.singletonList(action),
                Collections.singletonList(evidence("visual_1",
                        EvidenceReference.Modality.VISUAL_FRAME, 100, 500)),
                Collections.<VideoEvidenceReview.Finding>emptyList(),
                Collections.<VideoNarrativeContext.Claim>emptyList(),
                Collections.<VideoTerminologyGlossary.Entry>emptyList(),
                Collections.<VideoEventRelationGraph.Relation>emptyList(),
                Collections.singletonList(appearance));
        assertEquals(1, snapshot.getPersonAppearances().size());
        assertEquals("person_1", snapshot.getPersonAppearances().get(0).getPersonRef());
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsPersonAppearanceWithoutVisualEvidence() {
        VideoPersonAppearance appearance = new VideoPersonAppearance(
                "person_1", 100, 500, Collections.singletonList("audio_1"), 0.9,
                null, null, null, null, null, null, null, null, null,
                null, null, null, null, null,
                Collections.<VideoPersonAppearance.BodyPart,
                        VideoPersonAppearance.Visibility>emptyMap());
        VideoAnalysisSnapshot.create(1000,
                Collections.<VideoEvent>emptyList(),
                Collections.singletonList(evidence("audio_1",
                        EvidenceReference.Modality.AUDIO_SEGMENT, 100, 500)),
                Collections.<VideoEvidenceReview.Finding>emptyList(),
                Collections.<VideoNarrativeContext.Claim>emptyList(),
                Collections.<VideoTerminologyGlossary.Entry>emptyList(),
                Collections.<VideoEventRelationGraph.Relation>emptyList(),
                Collections.singletonList(appearance));
    }


    @Test
    public void includesHumanMotionOnlyWithMatchingVisualEvidence() {
        VideoHumanMotion motion = new VideoHumanMotion(
                "person_1", 100, 700,
                Arrays.asList(VideoHumanMotion.Action.WALKING, VideoHumanMotion.Action.JUMPING),
                VideoHumanMotion.Posture.UPRIGHT_STANDING,
                VideoHumanMotion.Posture.MID_AIR,
                VideoHumanMotion.Phase.CONTINUING,
                Arrays.asList(VideoPersonAppearance.BodyPart.LEFT_LEG,
                        VideoPersonAppearance.BodyPart.RIGHT_LEG),
                Collections.<String>emptyList(),
                Collections.singletonList("motion_frame"), 0.95,
                "The person runs and jumps forward.");
        VideoAnalysisSnapshot snapshot = VideoAnalysisSnapshot.create(
                1000, Collections.<VideoEvent>emptyList(),
                Collections.singletonList(evidence("motion_frame",
                        EvidenceReference.Modality.VISUAL_FRAME, 100, 700)),
                Collections.<VideoEvidenceReview.Finding>emptyList(),
                Collections.<VideoNarrativeContext.Claim>emptyList(),
                Collections.<VideoTerminologyGlossary.Entry>emptyList(),
                Collections.<VideoEventRelationGraph.Relation>emptyList(),
                Collections.<VideoPersonAppearance>emptyList(),
                Collections.singletonList(motion));
        assertEquals(1, snapshot.getHumanMotions().size());
        assertEquals(VideoHumanMotion.Action.JUMPING,
                snapshot.getHumanMotions().get(0).getActions().get(1));
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsHumanMotionWithoutVisualEvidence() {
        VideoHumanMotion motion = new VideoHumanMotion(
                "person_1", 100, 700,
                Collections.singletonList(VideoHumanMotion.Action.WALKING),
                null, null, null,
                Collections.<VideoPersonAppearance.BodyPart>emptyList(),
                Collections.<String>emptyList(), Collections.singletonList("audio_only"),
                0.9, null);
        VideoAnalysisSnapshot.create(
                1000, Collections.<VideoEvent>emptyList(),
                Collections.singletonList(evidence("audio_only",
                        EvidenceReference.Modality.AUDIO_SEGMENT, 100, 700)),
                Collections.<VideoEvidenceReview.Finding>emptyList(),
                Collections.<VideoNarrativeContext.Claim>emptyList(),
                Collections.<VideoTerminologyGlossary.Entry>emptyList(),
                Collections.<VideoEventRelationGraph.Relation>emptyList(),
                Collections.<VideoPersonAppearance>emptyList(),
                Collections.singletonList(motion));
    }


    @Test
    public void includesAffectAndBroadAgeWithMatchingEvidence() {
        VideoHumanAffect affect = new VideoHumanAffect(
                "person_1", 100, 500,
                VideoHumanAffect.Affect.JOY,
                VideoHumanAffect.InteractionTone.ROMANTIC_TONE,
                VideoHumanAffect.EvidenceModality.AUDIO_VISUAL,
                "Smiling and speaking gently while holding hands.",
                Arrays.asList("affect_frame", "affect_audio"), 0.78);
        VideoApparentAge age = new VideoApparentAge(
                "person_1", 100, 500, VideoApparentAge.AgeBand.YOUNG_ADULT,
                Collections.singletonList("age_frame"), 0.62, "Approximate visual range only.");
        VideoAnalysisSnapshot snapshot = VideoAnalysisSnapshot.create(
                1000, Collections.<VideoEvent>emptyList(),
                Arrays.asList(
                        evidence("affect_frame", EvidenceReference.Modality.VISUAL_FRAME, 100, 500),
                        evidence("affect_audio", EvidenceReference.Modality.AUDIO_SEGMENT, 100, 500),
                        evidence("age_frame", EvidenceReference.Modality.VISUAL_FRAME, 100, 500)),
                Collections.<VideoEvidenceReview.Finding>emptyList(),
                Collections.<VideoNarrativeContext.Claim>emptyList(),
                Collections.<VideoTerminologyGlossary.Entry>emptyList(),
                Collections.<VideoEventRelationGraph.Relation>emptyList(),
                Collections.<VideoPersonAppearance>emptyList(),
                Collections.<VideoHumanMotion>emptyList(),
                Collections.singletonList(affect),
                Collections.singletonList(age));
        assertEquals(VideoHumanAffect.Affect.JOY,
                snapshot.getHumanAffects().get(0).getApparentAffect());
        assertEquals(VideoHumanAffect.InteractionTone.ROMANTIC_TONE,
                snapshot.getHumanAffects().get(0).getInteractionTone());
        assertEquals(VideoApparentAge.AgeBand.YOUNG_ADULT,
                snapshot.getApparentAges().get(0).getAgeBand());
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsVisualAgeEstimateBasedOnlyOnAudioEvidence() {
        VideoApparentAge age = new VideoApparentAge(
                "person_1", 100, 500, VideoApparentAge.AgeBand.ADULT,
                Collections.singletonList("audio_only"), 0.7, null);
        VideoAnalysisSnapshot.create(
                1000, Collections.<VideoEvent>emptyList(),
                Collections.singletonList(evidence("audio_only",
                        EvidenceReference.Modality.AUDIO_SEGMENT, 100, 500)),
                Collections.<VideoEvidenceReview.Finding>emptyList(),
                Collections.<VideoNarrativeContext.Claim>emptyList(),
                Collections.<VideoTerminologyGlossary.Entry>emptyList(),
                Collections.<VideoEventRelationGraph.Relation>emptyList(),
                Collections.<VideoPersonAppearance>emptyList(),
                Collections.<VideoHumanMotion>emptyList(),
                Collections.<VideoHumanAffect>emptyList(),
                Collections.singletonList(age));
    }


    @Test
    public void includesEvidenceGroundedInteractionBetweenTwoPeople() {
        VideoHumanInteraction interaction = new VideoHumanInteraction(
                "person_a", "person_b", 100, 600,
                VideoHumanInteraction.Type.HOLDING_HANDS,
                VideoHumanInteraction.ContactArea.HAND,
                VideoHumanInteraction.Response.RECIPROCAL,
                "Both people hold hands while walking together.",
                Collections.singletonList("interaction_frame"), 0.9);
        VideoAnalysisSnapshot snapshot = VideoAnalysisSnapshot.create(
                1000, Collections.<VideoEvent>emptyList(),
                Collections.singletonList(evidence("interaction_frame",
                        EvidenceReference.Modality.VISUAL_FRAME, 100, 600)),
                Collections.<VideoEvidenceReview.Finding>emptyList(),
                Collections.<VideoNarrativeContext.Claim>emptyList(),
                Collections.<VideoTerminologyGlossary.Entry>emptyList(),
                Collections.<VideoEventRelationGraph.Relation>emptyList(),
                Collections.<VideoPersonAppearance>emptyList(),
                Collections.<VideoHumanMotion>emptyList(),
                Collections.<VideoHumanAffect>emptyList(),
                Collections.<VideoApparentAge>emptyList(),
                Collections.singletonList(interaction));
        assertEquals(1, snapshot.getHumanInteractions().size());
        assertEquals(VideoHumanInteraction.Type.HOLDING_HANDS,
                snapshot.getHumanInteractions().get(0).getType());
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsHumanInteractionWithoutVisualEvidence() {
        VideoHumanInteraction interaction = new VideoHumanInteraction(
                "person_a", "person_b", 100, 600,
                VideoHumanInteraction.Type.HUGGING, null, null, null,
                Collections.singletonList("audio_only"), 0.9);
        VideoAnalysisSnapshot.create(
                1000, Collections.<VideoEvent>emptyList(),
                Collections.singletonList(evidence("audio_only",
                        EvidenceReference.Modality.AUDIO_SEGMENT, 100, 600)),
                Collections.<VideoEvidenceReview.Finding>emptyList(),
                Collections.<VideoNarrativeContext.Claim>emptyList(),
                Collections.<VideoTerminologyGlossary.Entry>emptyList(),
                Collections.<VideoEventRelationGraph.Relation>emptyList(),
                Collections.<VideoPersonAppearance>emptyList(),
                Collections.<VideoHumanMotion>emptyList(),
                Collections.<VideoHumanAffect>emptyList(),
                Collections.<VideoApparentAge>emptyList(),
                Collections.singletonList(interaction));
    }

}
