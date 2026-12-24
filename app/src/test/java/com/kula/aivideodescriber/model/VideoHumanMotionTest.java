package com.kula.aivideodescriber.model;

import org.junit.Test;
import java.util.Arrays;
import java.util.Collections;
import static org.junit.Assert.*;

public class VideoHumanMotionTest {
    @Test
    public void storesActionsPostureAndBodyPartInvolvement() {
        VideoHumanMotion motion = new VideoHumanMotion(
                "person_1", 100, 900,
                Arrays.asList(VideoHumanMotion.Action.RUNNING, VideoHumanMotion.Action.JUMPING),
                VideoHumanMotion.Posture.UPRIGHT_STANDING,
                VideoHumanMotion.Posture.MID_AIR,
                VideoHumanMotion.Phase.CONTINUING,
                Arrays.asList(VideoPersonAppearance.BodyPart.LEFT_LEG,
                        VideoPersonAppearance.BodyPart.RIGHT_LEG,
                        VideoPersonAppearance.BodyPart.ARMS),
                Collections.singletonList("ball_1"),
                Arrays.asList("frame_1", "frame_2"), 0.93,
                "The person runs forward and jumps over an obstacle.");
        assertEquals("person_1", motion.getPersonRef());
        assertEquals(VideoHumanMotion.Action.JUMPING, motion.getActions().get(1));
        assertEquals(VideoHumanMotion.Posture.MID_AIR, motion.getPostureAtEnd());
        assertEquals(3, motion.getInvolvedBodyParts().size());
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsMotionWithoutVisualEvidence() {
        new VideoHumanMotion("person_1", 0, 100,
                Collections.singletonList(VideoHumanMotion.Action.WALKING),
                null, null, null,
                Collections.<VideoPersonAppearance.BodyPart>emptyList(),
                Collections.<String>emptyList(), Collections.<String>emptyList(),
                0.8, null);
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsDuplicateActions() {
        new VideoHumanMotion("person_1", 0, 100,
                Arrays.asList(VideoHumanMotion.Action.WALKING, VideoHumanMotion.Action.WALKING),
                null, null, null,
                Collections.<VideoPersonAppearance.BodyPart>emptyList(),
                Collections.<String>emptyList(), Collections.singletonList("frame_1"),
                0.8, null);
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsInvalidTimeRange() {
        new VideoHumanMotion("person_1", 200, 100,
                Collections.singletonList(VideoHumanMotion.Action.SITTING),
                null, null, null,
                Collections.<VideoPersonAppearance.BodyPart>emptyList(),
                Collections.<String>emptyList(), Collections.singletonList("frame_1"),
                0.8, null);
    }

    @Test(expected = UnsupportedOperationException.class)
    public void actionsAreImmutable() {
        VideoHumanMotion motion = new VideoHumanMotion("person_1", 0, 100,
                Collections.singletonList(VideoHumanMotion.Action.WALKING),
                null, null, null,
                Collections.<VideoPersonAppearance.BodyPart>emptyList(),
                Collections.<String>emptyList(), Collections.singletonList("frame_1"),
                0.8, null);
        motion.getActions().clear();
    }
}
