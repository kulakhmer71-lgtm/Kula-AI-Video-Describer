package com.kula.aivideodescriber.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Immutable, validated package of one video-analysis job.
 *
 * It joins the chronological event timeline, source evidence, scene grouping,
 * continuity references, and analyzer-reported uncertainty review. It is a
 * data boundary for future analyzers and narration services, not an AI engine.
 */
public final class VideoAnalysisSnapshot {
    private final VideoTimeline timeline;
    private final VideoEvidenceIndex evidenceIndex;
    private final VideoStoryContext storyContext;
    private final VideoEvidenceReview evidenceReview;
    private final VideoNarrativeContext narrativeContext;
    private final VideoTerminologyGlossary terminologyGlossary;
    private final VideoContinuityMemory continuityMemory;
    private final VideoEventRelationGraph relationGraph;
    private final List<VideoPersonAppearance> personAppearances;
    private final List<VideoHumanMotion> humanMotions;
    private final List<VideoHumanAffect> humanAffects;
    private final List<VideoApparentAge> apparentAges;
    private final List<VideoHumanInteraction> humanInteractions;
    private final List<String> eventIds;

    private VideoAnalysisSnapshot(VideoTimeline timeline,
                                  VideoEvidenceIndex evidenceIndex,
                                  VideoStoryContext storyContext,
                                  VideoEvidenceReview evidenceReview,
                                  VideoNarrativeContext narrativeContext,
                                  VideoTerminologyGlossary terminologyGlossary,
                                  VideoEventRelationGraph relationGraph,
                                  List<VideoPersonAppearance> personAppearances,
                                  List<VideoHumanMotion> humanMotions,
                                  List<VideoHumanAffect> humanAffects,
                                  List<VideoApparentAge> apparentAges,
                                  List<VideoHumanInteraction> humanInteractions) {
        this.timeline = timeline;
        this.evidenceIndex = evidenceIndex;
        this.storyContext = storyContext;
        this.evidenceReview = evidenceReview;
        this.narrativeContext = narrativeContext;
        this.terminologyGlossary = terminologyGlossary;
        this.continuityMemory = VideoContinuityMemory.from(storyContext);
        this.relationGraph = relationGraph;
        this.personAppearances = Collections.unmodifiableList(
                new ArrayList<>(personAppearances));
        this.humanMotions = Collections.unmodifiableList(new ArrayList<>(humanMotions));
        this.humanAffects = Collections.unmodifiableList(new ArrayList<>(humanAffects));
        this.apparentAges = Collections.unmodifiableList(new ArrayList<>(apparentAges));
        this.humanInteractions = Collections.unmodifiableList(new ArrayList<>(humanInteractions));
        List<String> ids = new ArrayList<>();
        for (VideoEvent event : timeline.getEvents()) {
            ids.add(event.getId());
        }
        this.eventIds = Collections.unmodifiableList(ids);
    }

    /**
     * Builds a complete snapshot and validates all cross-references together.
     * Empty evidence or review lists are allowed, but do not imply certainty.
     */
    public static VideoAnalysisSnapshot create(
            long durationMs,
            List<VideoEvent> events,
            List<EvidenceReference> evidence,
            List<VideoEvidenceReview.Finding> findings) {
        return create(durationMs, events, evidence, findings,
                Collections.<VideoNarrativeContext.Claim>emptyList(),
                Collections.<VideoTerminologyGlossary.Entry>emptyList());
    }

    /** Creates a snapshot with optional analyzer-supplied narrative claims. */
    public static VideoAnalysisSnapshot create(
            long durationMs,
            List<VideoEvent> events,
            List<EvidenceReference> evidence,
            List<VideoEvidenceReview.Finding> findings,
            List<VideoNarrativeContext.Claim> claims) {
        return create(durationMs, events, evidence, findings, claims,
                Collections.<VideoTerminologyGlossary.Entry>emptyList());
    }

    /** Creates a snapshot with narrative claims and approved terminology mappings. */
    public static VideoAnalysisSnapshot create(
            long durationMs,
            List<VideoEvent> events,
            List<EvidenceReference> evidence,
            List<VideoEvidenceReview.Finding> findings,
            List<VideoNarrativeContext.Claim> claims,
            List<VideoTerminologyGlossary.Entry> glossaryEntries) {
        return create(durationMs, events, evidence, findings, claims, glossaryEntries,
                Collections.<VideoEventRelationGraph.Relation>emptyList());
    }

    /** Creates a snapshot with explicitly analyzer-reported event relationships. */
    public static VideoAnalysisSnapshot create(
            long durationMs,
            List<VideoEvent> events,
            List<EvidenceReference> evidence,
            List<VideoEvidenceReview.Finding> findings,
            List<VideoNarrativeContext.Claim> claims,
            List<VideoTerminologyGlossary.Entry> glossaryEntries,
            List<VideoEventRelationGraph.Relation> relations) {
        VideoTimeline timeline = VideoTimeline.create(durationMs, events);
        VideoEvidenceIndex evidenceIndex = VideoEvidenceIndex.create(timeline, evidence);
        VideoStoryContext storyContext = VideoStoryContext.from(timeline);
        VideoEvidenceReview evidenceReview = VideoEvidenceReview.create(timeline, findings);
        VideoNarrativeContext narrativeContext = VideoNarrativeContext.create(
                storyContext, evidenceReview, claims);
        VideoTerminologyGlossary terminologyGlossary = VideoTerminologyGlossary.create(
                timeline, glossaryEntries);
        return create(durationMs, events, evidence, findings, claims, glossaryEntries,
                relations, Collections.<VideoPersonAppearance>emptyList(),
                Collections.<VideoHumanMotion>emptyList(),
                Collections.<VideoHumanAffect>emptyList(),
                Collections.<VideoApparentAge>emptyList());
    }

    /** Creates a snapshot with evidence-grounded person appearance descriptions. */
    public static VideoAnalysisSnapshot create(
            long durationMs,
            List<VideoEvent> events,
            List<EvidenceReference> evidence,
            List<VideoEvidenceReview.Finding> findings,
            List<VideoNarrativeContext.Claim> claims,
            List<VideoTerminologyGlossary.Entry> glossaryEntries,
            List<VideoEventRelationGraph.Relation> relations,
            List<VideoPersonAppearance> personAppearances) {
        return create(durationMs, events, evidence, findings, claims, glossaryEntries,
                relations, personAppearances, Collections.<VideoHumanMotion>emptyList());
    }

    /** Creates a snapshot with person appearance and human motion observations. */
    public static VideoAnalysisSnapshot create(
            long durationMs,
            List<VideoEvent> events,
            List<EvidenceReference> evidence,
            List<VideoEvidenceReview.Finding> findings,
            List<VideoNarrativeContext.Claim> claims,
            List<VideoTerminologyGlossary.Entry> glossaryEntries,
            List<VideoEventRelationGraph.Relation> relations,
            List<VideoPersonAppearance> personAppearances,
            List<VideoHumanMotion> humanMotions) {
        return create(durationMs, events, evidence, findings, claims, glossaryEntries,
                relations, personAppearances, humanMotions,
                Collections.<VideoHumanAffect>emptyList(),
                Collections.<VideoApparentAge>emptyList());
    }

    /** Creates a snapshot with appearance, motion, affect, and broad age observations. */
    public static VideoAnalysisSnapshot create(
            long durationMs,
            List<VideoEvent> events,
            List<EvidenceReference> evidence,
            List<VideoEvidenceReview.Finding> findings,
            List<VideoNarrativeContext.Claim> claims,
            List<VideoTerminologyGlossary.Entry> glossaryEntries,
            List<VideoEventRelationGraph.Relation> relations,
            List<VideoPersonAppearance> personAppearances,
            List<VideoHumanMotion> humanMotions,
            List<VideoHumanAffect> humanAffects,
            List<VideoApparentAge> apparentAges) {
        return create(durationMs, events, evidence, findings, claims, glossaryEntries,
                relations, personAppearances, humanMotions, humanAffects, apparentAges,
                Collections.<VideoHumanInteraction>emptyList());
    }

    /** Creates a snapshot including evidence-grounded interactions between tracked people. */
    public static VideoAnalysisSnapshot create(
            long durationMs,
            List<VideoEvent> events,
            List<EvidenceReference> evidence,
            List<VideoEvidenceReview.Finding> findings,
            List<VideoNarrativeContext.Claim> claims,
            List<VideoTerminologyGlossary.Entry> glossaryEntries,
            List<VideoEventRelationGraph.Relation> relations,
            List<VideoPersonAppearance> personAppearances,
            List<VideoHumanMotion> humanMotions,
            List<VideoHumanAffect> humanAffects,
            List<VideoApparentAge> apparentAges,
            List<VideoHumanInteraction> humanInteractions) {
        VideoTimeline timeline = VideoTimeline.create(durationMs, events);
        VideoEvidenceIndex evidenceIndex = VideoEvidenceIndex.create(timeline, evidence);
        VideoStoryContext storyContext = VideoStoryContext.from(timeline);
        VideoEvidenceReview evidenceReview = VideoEvidenceReview.create(timeline, findings);
        VideoNarrativeContext narrativeContext = VideoNarrativeContext.create(
                storyContext, evidenceReview, claims);
        VideoTerminologyGlossary terminologyGlossary = VideoTerminologyGlossary.create(
                timeline, glossaryEntries);
        VideoEventRelationGraph relationGraph = VideoEventRelationGraph.create(timeline, relations);
        if (personAppearances == null) {
            throw new IllegalArgumentException("personAppearances must not be null.");
        }
        for (VideoPersonAppearance appearance : personAppearances) {
            if (appearance == null || appearance.getEndMs() > durationMs) {
                throw new IllegalArgumentException("Person appearance must be non-null and within video duration.");
            }
            for (String evidenceId : appearance.getEvidenceIds()) {
                EvidenceReference reference = evidenceIndex.getEvidence(evidenceId);
                if (reference == null || reference.getModality() != EvidenceReference.Modality.VISUAL_FRAME) {
                    throw new IllegalArgumentException("Person appearance must reference known visual-frame evidence: " + evidenceId);
                }
                if (appearance.getStartMs() > reference.getEndMs()
                        || reference.getStartMs() > appearance.getEndMs()) {
                    throw new IllegalArgumentException("Person appearance evidence must overlap its time range: " + evidenceId);
                }
            }
        }
        if (humanMotions == null) {
            throw new IllegalArgumentException("humanMotions must not be null.");
        }
        for (VideoHumanMotion motion : humanMotions) {
            if (motion == null || motion.getEndMs() > durationMs) {
                throw new IllegalArgumentException("Human motion must be non-null and within video duration.");
            }
            for (String evidenceId : motion.getEvidenceIds()) {
                EvidenceReference reference = evidenceIndex.getEvidence(evidenceId);
                if (reference == null || reference.getModality() != EvidenceReference.Modality.VISUAL_FRAME) {
                    throw new IllegalArgumentException("Human motion must reference known visual-frame evidence: " + evidenceId);
                }
                if (motion.getStartMs() > reference.getEndMs()
                        || reference.getStartMs() > motion.getEndMs()) {
                    throw new IllegalArgumentException("Human motion evidence must overlap its time range: " + evidenceId);
                }
            }
        }
        if (humanAffects == null || apparentAges == null) {
            throw new IllegalArgumentException("Human affect and apparent age lists must not be null.");
        }
        for (VideoHumanAffect affect : humanAffects) {
            if (affect == null || affect.getEndMs() > durationMs) {
                throw new IllegalArgumentException("Human affect must be non-null and within video duration.");
            }
            for (String evidenceId : affect.getEvidenceIds()) {
                EvidenceReference reference = evidenceIndex.getEvidence(evidenceId);
                if (reference == null || !isCompatibleAffectEvidence(
                        affect.getEvidenceModality(), reference.getModality())) {
                    throw new IllegalArgumentException("Human affect references incompatible evidence: " + evidenceId);
                }
                if (affect.getStartMs() > reference.getEndMs()
                        || reference.getStartMs() > affect.getEndMs()) {
                    throw new IllegalArgumentException("Human affect evidence must overlap its time range: " + evidenceId);
                }
            }
        }
        for (VideoApparentAge age : apparentAges) {
            if (age == null || age.getEndMs() > durationMs) {
                throw new IllegalArgumentException("Apparent age must be non-null and within video duration.");
            }
            for (String evidenceId : age.getEvidenceIds()) {
                EvidenceReference reference = evidenceIndex.getEvidence(evidenceId);
                if (reference == null || reference.getModality() != EvidenceReference.Modality.VISUAL_FRAME) {
                    throw new IllegalArgumentException("Apparent age must reference visual-frame evidence: " + evidenceId);
                }
                if (age.getStartMs() > reference.getEndMs()
                        || reference.getStartMs() > age.getEndMs()) {
                    throw new IllegalArgumentException("Apparent age evidence must overlap its time range: " + evidenceId);
                }
            }
        }
        if (humanInteractions == null) {
            throw new IllegalArgumentException("humanInteractions must not be null.");
        }
        for (VideoHumanInteraction interaction : humanInteractions) {
            if (interaction == null || interaction.getEndMs() > durationMs) {
                throw new IllegalArgumentException("Human interaction must be non-null and within video duration.");
            }
            for (String evidenceId : interaction.getEvidenceIds()) {
                EvidenceReference reference = evidenceIndex.getEvidence(evidenceId);
                if (reference == null || reference.getModality() != EvidenceReference.Modality.VISUAL_FRAME) {
                    throw new IllegalArgumentException("Human interaction must reference visual-frame evidence: " + evidenceId);
                }
                if (interaction.getStartMs() > reference.getEndMs()
                        || reference.getStartMs() > interaction.getEndMs()) {
                    throw new IllegalArgumentException("Human interaction evidence must overlap its time range: " + evidenceId);
                }
            }
        }
        return new VideoAnalysisSnapshot(timeline, evidenceIndex, storyContext,
                evidenceReview, narrativeContext, terminologyGlossary, relationGraph,
                personAppearances, humanMotions, humanAffects, apparentAges, humanInteractions);
    }

    public VideoTimeline getTimeline() { return timeline; }
    public VideoEvidenceIndex getEvidenceIndex() { return evidenceIndex; }
    public VideoStoryContext getStoryContext() { return storyContext; }
    public VideoEvidenceReview getEvidenceReview() { return evidenceReview; }
    public VideoNarrativeContext getNarrativeContext() { return narrativeContext; }
    public VideoTerminologyGlossary getTerminologyGlossary() { return terminologyGlossary; }
    public VideoContinuityMemory getContinuityMemory() { return continuityMemory; }
    public VideoEventRelationGraph getRelationGraph() { return relationGraph; }
    public List<VideoPersonAppearance> getPersonAppearances() { return personAppearances; }
    public List<VideoHumanMotion> getHumanMotions() { return humanMotions; }
    public List<VideoHumanAffect> getHumanAffects() { return humanAffects; }
    public List<VideoApparentAge> getApparentAges() { return apparentAges; }
    public List<VideoHumanInteraction> getHumanInteractions() { return humanInteractions; }
    public List<String> getEventIds() { return eventIds; }
    public long getDurationMs() { return timeline.getDurationMs(); }

    private static boolean isCompatibleAffectEvidence(
            VideoHumanAffect.EvidenceModality requested,
            EvidenceReference.Modality actual) {
        if (requested == VideoHumanAffect.EvidenceModality.VISUAL) {
            return actual == EvidenceReference.Modality.VISUAL_FRAME;
        }
        if (requested == VideoHumanAffect.EvidenceModality.AUDIO) {
            return actual == EvidenceReference.Modality.AUDIO_SEGMENT
                    || actual == EvidenceReference.Modality.SPEECH_TRANSCRIPT;
        }
        return actual == EvidenceReference.Modality.VISUAL_FRAME
                || actual == EvidenceReference.Modality.AUDIO_SEGMENT
                || actual == EvidenceReference.Modality.SPEECH_TRANSCRIPT;
    }
}
