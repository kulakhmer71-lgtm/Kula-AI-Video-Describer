package com.kula.aivideodescriber.model;

import org.junit.Test;
import java.util.Arrays;
import java.util.Collections;
import static org.junit.Assert.*;

public class VideoEvidenceReviewTest {
    private VideoEvent event(String id, long start) {
        return new VideoEvent(id, start, start + 100, VideoEvent.Kind.ACTION,
                "Observed " + id, null, Collections.singletonList("frame-" + id),
                0.8, null, null, 2);
    }

    private VideoTimeline timeline() {
        return VideoTimeline.create(5000, Arrays.asList(event("event_a", 100),
                event("event_b", 500), event("event_c", 900)));
    }

    @Test
    public void storesUncertaintyAndContradictionAgainstKnownEvents() {
        VideoEvidenceReview.Finding uncertain = new VideoEvidenceReview.Finding(
                "finding_1", VideoEvidenceReview.FindingType.UNCERTAINTY,
                VideoEvidenceReview.Severity.MEDIUM,
                "The object is partly hidden.", Collections.singletonList("event_a"));
        VideoEvidenceReview.Finding conflict = new VideoEvidenceReview.Finding(
                "finding_2", VideoEvidenceReview.FindingType.CONTRADICTION,
                VideoEvidenceReview.Severity.HIGH,
                "Visual and spoken descriptions disagree.",
                Arrays.asList("event_b", "event_c"));

        VideoEvidenceReview review = VideoEvidenceReview.create(
                timeline(), Arrays.asList(uncertain, conflict));

        assertEquals(2, review.getFindings().size());
        assertEquals(1, review.getFindingsForEvent("event_a").size());
        assertEquals(1, review.getFindingsForEvent("event_c").size());
        assertEquals(VideoEvidenceReview.FindingType.CONTRADICTION,
                review.getFindingsForEvent("event_c").get(0).getType());
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsFindingForUnknownEvent() {
        VideoEvidenceReview.Finding finding = new VideoEvidenceReview.Finding(
                "finding_1", VideoEvidenceReview.FindingType.UNCERTAINTY,
                VideoEvidenceReview.Severity.LOW, "Not enough detail.",
                Collections.singletonList("missing_event"));
        VideoEvidenceReview.create(timeline(), Collections.singletonList(finding));
    }

    @Test(expected = IllegalArgumentException.class)
    public void contradictionRequiresAtLeastTwoEvents() {
        new VideoEvidenceReview.Finding("finding_1",
                VideoEvidenceReview.FindingType.CONTRADICTION,
                VideoEvidenceReview.Severity.HIGH, "Conflicting claims.",
                Collections.singletonList("event_a"));
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsDuplicateFindingIds() {
        VideoEvidenceReview.Finding first = new VideoEvidenceReview.Finding(
                "same", VideoEvidenceReview.FindingType.UNCERTAINTY,
                VideoEvidenceReview.Severity.LOW, "Unclear.", Collections.singletonList("event_a"));
        VideoEvidenceReview.Finding second = new VideoEvidenceReview.Finding(
                "same", VideoEvidenceReview.FindingType.UNCERTAINTY,
                VideoEvidenceReview.Severity.MEDIUM, "Also unclear.", Collections.singletonList("event_b"));
        VideoEvidenceReview.create(timeline(), Arrays.asList(first, second));
    }

    @Test(expected = UnsupportedOperationException.class)
    public void returnedFindingsAreImmutable() {
        VideoEvidenceReview.create(timeline(), Collections.<VideoEvidenceReview.Finding>emptyList())
                .getFindings().clear();
    }

    @Test
    public void emptyReviewDoesNotInventCertainty() {
        VideoEvidenceReview review = VideoEvidenceReview.create(
                timeline(), Collections.<VideoEvidenceReview.Finding>emptyList());
        assertTrue(review.getFindings().isEmpty());
    }
}
