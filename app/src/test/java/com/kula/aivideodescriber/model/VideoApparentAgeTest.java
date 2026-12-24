package com.kula.aivideodescriber.model;

import org.junit.Test;
import java.util.Collections;
import static org.junit.Assert.*;

public class VideoApparentAgeTest {
    @Test
    public void storesBroadAgeBandAndUncertainty() {
        VideoApparentAge value = new VideoApparentAge("person_1", 100, 900,
                VideoApparentAge.AgeBand.YOUNG_ADULT,
                Collections.singletonList("frame_1"), 0.61, null);
        assertEquals(VideoApparentAge.AgeBand.YOUNG_ADULT, value.getAgeBand());
        assertTrue(value.getUncertaintyNote().contains("uncertain"));
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsMissingVisualEvidence() {
        new VideoApparentAge("person_1", 0, 100,
                VideoApparentAge.AgeBand.ADULT,
                Collections.<String>emptyList(), 0.8, null);
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsInvalidConfidence() {
        new VideoApparentAge("person_1", 0, 100,
                VideoApparentAge.AgeBand.ADULT,
                Collections.singletonList("frame_1"), -0.1, null);
    }
}
