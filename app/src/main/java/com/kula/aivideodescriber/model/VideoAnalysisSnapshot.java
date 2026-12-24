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
    private final List<String> eventIds;

    private VideoAnalysisSnapshot(VideoTimeline timeline,
                                  VideoEvidenceIndex evidenceIndex,
                                  VideoStoryContext storyContext,
                                  VideoEvidenceReview evidenceReview,
                                  VideoNarrativeContext narrativeContext,
                                  VideoTerminologyGlossary terminologyGlossary,
                                  VideoEventRelationGraph relationGraph) {
        this.timeline = timeline;
        this.evidenceIndex = evidenceIndex;
        this.storyContext = storyContext;
        this.evidenceReview = evidenceReview;
        this.narrativeContext = narrativeContext;
        this.terminologyGlossary = terminologyGlossary;
        this.continuityMemory = VideoContinuityMemory.from(storyContext);
        this.relationGraph = relationGraph;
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
        VideoEventRelationGraph relationGraph = VideoEventRelationGraph.create(timeline, relations);
        return new VideoAnalysisSnapshot(timeline, evidenceIndex, storyContext,
                evidenceReview, narrativeContext, terminologyGlossary, relationGraph);
    }

    public VideoTimeline getTimeline() { return timeline; }
    public VideoEvidenceIndex getEvidenceIndex() { return evidenceIndex; }
    public VideoStoryContext getStoryContext() { return storyContext; }
    public VideoEvidenceReview getEvidenceReview() { return evidenceReview; }
    public VideoNarrativeContext getNarrativeContext() { return narrativeContext; }
    public VideoTerminologyGlossary getTerminologyGlossary() { return terminologyGlossary; }
    public VideoContinuityMemory getContinuityMemory() { return continuityMemory; }
    public VideoEventRelationGraph getRelationGraph() { return relationGraph; }
    public List<String> getEventIds() { return eventIds; }
    public long getDurationMs() { return timeline.getDurationMs(); }
}
