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
    private final List<String> eventIds;

    private VideoAnalysisSnapshot(VideoTimeline timeline,
                                  VideoEvidenceIndex evidenceIndex,
                                  VideoStoryContext storyContext,
                                  VideoEvidenceReview evidenceReview) {
        this.timeline = timeline;
        this.evidenceIndex = evidenceIndex;
        this.storyContext = storyContext;
        this.evidenceReview = evidenceReview;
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
        VideoTimeline timeline = VideoTimeline.create(durationMs, events);
        VideoEvidenceIndex evidenceIndex = VideoEvidenceIndex.create(timeline, evidence);
        VideoStoryContext storyContext = VideoStoryContext.from(timeline);
        VideoEvidenceReview evidenceReview = VideoEvidenceReview.create(timeline, findings);
        return new VideoAnalysisSnapshot(timeline, evidenceIndex, storyContext, evidenceReview);
    }

    public VideoTimeline getTimeline() { return timeline; }
    public VideoEvidenceIndex getEvidenceIndex() { return evidenceIndex; }
    public VideoStoryContext getStoryContext() { return storyContext; }
    public VideoEvidenceReview getEvidenceReview() { return evidenceReview; }
    public List<String> getEventIds() { return eventIds; }
    public long getDurationMs() { return timeline.getDurationMs(); }
}
