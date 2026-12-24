package com.kula.aivideodescriber.model;

import org.junit.Test;
import java.util.Arrays;
import java.util.Collections;
import static org.junit.Assert.*;

public class VideoEvidenceIndexTest {
    private VideoEvent event(String id, long start, long end, String... evidenceIds) {
        return new VideoEvent(id, start, end, VideoEvent.Kind.ACTION,
                "Observed " + id, null, Arrays.asList(evidenceIds), 0.9,
                null, null, 2);
    }

    private EvidenceReference evidence(String id, EvidenceReference.Modality modality,
                                       long start, long end) {
        return new EvidenceReference(id, modality, start, end, "opaque://" + id, 0.9, null);
    }

    private VideoTimeline timeline() {
        return VideoTimeline.create(5000, Arrays.asList(
                event("event_a", 100, 300, "frame_a", "speech_a", "ocr_a"),
                event("event_b", 800, 1100, "audio_b")));
    }

    private java.util.List<EvidenceReference> evidenceSet() {
        return Arrays.asList(
                evidence("frame_a", EvidenceReference.Modality.VISUAL_FRAME, 100, 100),
                evidence("speech_a", EvidenceReference.Modality.SPEECH_TRANSCRIPT, 150, 280),
                evidence("ocr_a", EvidenceReference.Modality.OCR_TEXT, 200, 250),
                evidence("audio_b", EvidenceReference.Modality.AUDIO_SEGMENT, 800, 1100));
    }

    @Test
    public void linksVisualSpeechOcrAndAudioEvidenceToChronologicalEvents() {
        VideoEvidenceIndex index = VideoEvidenceIndex.create(timeline(), evidenceSet());

        assertEquals(3, index.getEvidenceForEvent("event_a").size());
        assertEquals(1, index.getEvidenceForEvent("event_b").size());
        assertEquals("event_a", index.getEventsForEvidence("frame_a").get(0).getId());
        assertEquals(1, index.getEvidenceOfModality(
                EvidenceReference.Modality.VISUAL_FRAME).size());
        assertEquals(1, index.getEvidenceOfModality(
                EvidenceReference.Modality.SPEECH_TRANSCRIPT).size());
        assertEquals(1, index.getEvidenceOfModality(
                EvidenceReference.Modality.OCR_TEXT).size());
        assertEquals(1, index.getEvidenceOfModality(
                EvidenceReference.Modality.AUDIO_SEGMENT).size());
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsEventReferenceToMissingEvidence() {
        VideoEvidenceIndex.create(VideoTimeline.create(1000,
                Collections.singletonList(event("event", 100, 200, "missing"))),
                Collections.<EvidenceReference>emptyList());
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsEvidenceOutsideVideoDuration() {
        VideoEvidenceIndex.create(VideoTimeline.create(1000,
                Collections.singletonList(event("event", 100, 200, "late"))),
                Collections.singletonList(evidence("late",
                        EvidenceReference.Modality.VISUAL_FRAME, 1001, 1001)));
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsEvidenceThatDoesNotOverlapLinkedEvent() {
        VideoEvidenceIndex.create(VideoTimeline.create(1000,
                Collections.singletonList(event("event", 100, 200, "late"))),
                Collections.singletonList(evidence("late",
                        EvidenceReference.Modality.AUDIO_SEGMENT, 300, 400)));
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsDuplicateEvidenceIds() {
        EvidenceReference first = evidence("same",
                EvidenceReference.Modality.VISUAL_FRAME, 100, 100);
        EvidenceReference second = evidence("same",
                EvidenceReference.Modality.OCR_TEXT, 100, 100);
        VideoEvidenceIndex.create(VideoTimeline.create(1000,
                Collections.singletonList(event("event", 100, 200, "same"))),
                Arrays.asList(first, second));
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsDuplicateEvidenceLinkWithinEvent() {
        VideoEvidenceIndex.create(VideoTimeline.create(1000,
                Collections.singletonList(event("event", 100, 200, "frame", "frame"))),
                Collections.singletonList(evidence("frame",
                        EvidenceReference.Modality.VISUAL_FRAME, 100, 200)));
    }

    @Test
    public void leavesUnlinkedEvidenceAvailableWithoutInventingEvent() {
        VideoEvidenceIndex index = VideoEvidenceIndex.create(timeline(),
                Arrays.asList(evidenceSet().get(0), evidenceSet().get(1),
                        evidenceSet().get(2), evidenceSet().get(3),
                        evidence("extra", EvidenceReference.Modality.MEDIA_METADATA, 0, 0)));

        assertNotNull(index.getEvidence("extra"));
        assertTrue(index.getEventsForEvidence("extra").isEmpty());
    }

    @Test(expected = UnsupportedOperationException.class)
    public void evidenceListsAreImmutable() {
        VideoEvidenceIndex.create(timeline(), evidenceSet())
                .getEvidenceForEvent("event_a").clear();
    }
}
