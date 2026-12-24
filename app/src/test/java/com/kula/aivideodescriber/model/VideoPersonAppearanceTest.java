package com.kula.aivideodescriber.model;

import org.junit.Test;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import static org.junit.Assert.*;

public class VideoPersonAppearanceTest {
    private VideoPersonAppearance appearance(Map<VideoPersonAppearance.BodyPart,
            VideoPersonAppearance.Visibility> visibility) {
        return new VideoPersonAppearance("person_1", 100, 500,
                Arrays.asList("frame_1", "frame_2"), 0.92,
                "oval", "short dark hair", "eyes open", "arched eyebrows",
                "straight nose", "closed mouth", "partly visible ears", null,
                "smiling", VideoPersonAppearance.BodyBuild.AVERAGE,
                "average build", "standing upright", "turns head to the left",
                "dark jacket and trousers", visibility);
    }

    @Test
    public void storesDetailedVisibleAppearanceAndBodyPartCoverage() {
        Map<VideoPersonAppearance.BodyPart, VideoPersonAppearance.Visibility> parts =
                new EnumMap<>(VideoPersonAppearance.BodyPart.class);
        parts.put(VideoPersonAppearance.BodyPart.FACE, VideoPersonAppearance.Visibility.CLEAR);
        parts.put(VideoPersonAppearance.BodyPart.HANDS, VideoPersonAppearance.Visibility.CLEAR);
        VideoPersonAppearance value = appearance(parts);
        assertEquals("person_1", value.getPersonRef());
        assertEquals("oval", value.getFaceShape());
        assertEquals(VideoPersonAppearance.BodyBuild.AVERAGE, value.getBodyBuild());
        assertEquals(VideoPersonAppearance.Visibility.CLEAR,
                value.getBodyPartVisibility().get(VideoPersonAppearance.BodyPart.FACE));
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsEmptyEvidence() {
        new VideoPersonAppearance("person", 0, 1, Collections.<String>emptyList(),
                0.8, null, null, null, null, null, null, null, null, null,
                null, null, null, null, null, Collections.<VideoPersonAppearance.BodyPart,
                VideoPersonAppearance.Visibility>emptyMap());
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsDuplicateEvidence() {
        new VideoPersonAppearance("person", 0, 1, Arrays.asList("f1", "f1"),
                0.8, null, null, null, null, null, null, null, null, null,
                null, null, null, null, null, Collections.<VideoPersonAppearance.BodyPart,
                VideoPersonAppearance.Visibility>emptyMap());
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsInvalidConfidence() {
        new VideoPersonAppearance("person", 0, 1, Collections.singletonList("f1"),
                1.2, null, null, null, null, null, null, null, null, null,
                null, null, null, null, null, Collections.<VideoPersonAppearance.BodyPart,
                VideoPersonAppearance.Visibility>emptyMap());
    }

    @Test(expected = UnsupportedOperationException.class)
    public void bodyPartVisibilityIsImmutable() {
        Map<VideoPersonAppearance.BodyPart, VideoPersonAppearance.Visibility> parts =
                new EnumMap<>(VideoPersonAppearance.BodyPart.class);
        parts.put(VideoPersonAppearance.BodyPart.HEAD, VideoPersonAppearance.Visibility.CLEAR);
        appearance(parts).getBodyPartVisibility().clear();
    }

    @Test
    public void completeChecklistIncludesEveryBodyPartAndMarksUnreportedAsUnclear() {
        Map<VideoPersonAppearance.BodyPart, VideoPersonAppearance.Visibility> parts =
                new EnumMap<>(VideoPersonAppearance.BodyPart.class);
        parts.put(VideoPersonAppearance.BodyPart.HEAD, VideoPersonAppearance.Visibility.CLEAR);
        parts.put(VideoPersonAppearance.BodyPart.LEFT_FOOT, VideoPersonAppearance.Visibility.OUT_OF_FRAME);
        VideoPersonAppearance value = appearance(parts);

        assertEquals(VideoPersonAppearance.BodyPart.values().length,
                value.getCompleteBodyPartVisibility().size());
        assertEquals(VideoPersonAppearance.Visibility.CLEAR,
                value.getVisibilityOrUnclear(VideoPersonAppearance.BodyPart.HEAD));
        assertEquals(VideoPersonAppearance.Visibility.OUT_OF_FRAME,
                value.getVisibilityOrUnclear(VideoPersonAppearance.BodyPart.LEFT_FOOT));
        assertEquals(VideoPersonAppearance.Visibility.UNCLEAR,
                value.getVisibilityOrUnclear(VideoPersonAppearance.BodyPart.RIGHT_FOOT));
        assertTrue(value.getUnreportedBodyParts().contains(VideoPersonAppearance.BodyPart.RIGHT_FOOT));
        assertFalse(value.getUnreportedBodyParts().contains(VideoPersonAppearance.BodyPart.HEAD));
    }

    @Test(expected = UnsupportedOperationException.class)
    public void completeChecklistIsImmutable() {
        appearance(Collections.<VideoPersonAppearance.BodyPart,
                VideoPersonAppearance.Visibility>emptyMap())
                .getCompleteBodyPartVisibility().clear();
    }

}
