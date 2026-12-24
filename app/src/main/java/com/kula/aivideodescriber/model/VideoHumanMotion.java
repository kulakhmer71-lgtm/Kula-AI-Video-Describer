package com.kula.aivideodescriber.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Evidence-grounded human action and posture observation over a media time range.
 * The analyzer supplies labels; this model validates and stores them.
 */
public final class VideoHumanMotion {
    public enum Action {
        STANDING, SITTING, LYING_DOWN, KNEELING, SQUATTING, CROUCHING,
        BENDING, STOOPING, LEANING, STRETCHING, REACHING,
        WALKING, RUNNING, SPRINTING, JUMPING, HOPPING, SKIPPING,
        CRAWLING, CLIMBING, DESCENDING, FALLING, GETTING_UP, ROLLING,
        DANCING, SWIMMING, CYCLING, RIDING,
        TURNING, NODDING, SHAKING_HEAD, WAVING, POINTING, GESTURING,
        RAISING_HAND, LOWERING_HAND, CLAPPING, FINGER_MOVEMENT,
        PUSHING, PULLING, LIFTING, CARRYING, THROWING, CATCHING,
        KICKING, STRIKING, BLOCKING, BALANCING,
        OPENING, CLOSING, PICKING_UP, PUTTING_DOWN,
        EATING, DRINKING, SPEAKING, SINGING, LAUGHING, CRYING,
        WRITING, DRAWING, TYPING, USING_TOOL, INTERACTING_WITH_OBJECT,
        EXERCISING, PLAYING_SPORT, RESTING, UNKNOWN
    }

    public enum Posture {
        UPRIGHT_STANDING, SEATED, KNEELING, SQUATTING, CROUCHED,
        BENT_FORWARD, BENT_SIDEWAYS, LEANING, LYING_ON_BACK,
        LYING_ON_STOMACH, LYING_ON_SIDE, ON_ALL_FOURS,
        MID_AIR, IN_MOTION, NOT_CLEAR
    }

    public enum Phase { START, CONTINUING, END, TRANSITION, UNKNOWN }

    private final String personRef;
    private final long startMs;
    private final long endMs;
    private final List<Action> actions;
    private final Posture postureAtStart;
    private final Posture postureAtEnd;
    private final Phase phase;
    private final List<VideoPersonAppearance.BodyPart> involvedBodyParts;
    private final List<String> relatedEntityRefs;
    private final List<String> evidenceIds;
    private final double confidence;
    private final String description;

    public VideoHumanMotion(String personRef, long startMs, long endMs,
            List<Action> actions, Posture postureAtStart, Posture postureAtEnd,
            Phase phase, List<VideoPersonAppearance.BodyPart> involvedBodyParts,
            List<String> relatedEntityRefs, List<String> evidenceIds,
            double confidence, String description) {
        this.personRef = requireText(personRef, "personRef");
        if (startMs < 0 || endMs < startMs) {
            throw new IllegalArgumentException("Motion timestamps must be non-negative and ordered.");
        }
        this.startMs = startMs;
        this.endMs = endMs;
        if (actions == null || actions.isEmpty()) {
            throw new IllegalArgumentException("At least one action label is required.");
        }
        List<Action> actionCopy = new ArrayList<>();
        Set<Action> actionSet = new HashSet<>();
        for (Action action : actions) {
            if (action == null || !actionSet.add(action)) {
                throw new IllegalArgumentException("Actions must be non-null and unique.");
            }
            actionCopy.add(action);
        }
        this.actions = Collections.unmodifiableList(actionCopy);
        this.postureAtStart = postureAtStart == null ? Posture.NOT_CLEAR : postureAtStart;
        this.postureAtEnd = postureAtEnd == null ? Posture.NOT_CLEAR : postureAtEnd;
        this.phase = phase == null ? Phase.UNKNOWN : phase;
        this.involvedBodyParts = immutableUnique(involvedBodyParts, "involvedBodyParts");
        this.relatedEntityRefs = immutableTextList(relatedEntityRefs, "relatedEntityRefs");
        this.evidenceIds = immutableTextList(evidenceIds, "evidenceIds");
        if (this.evidenceIds.isEmpty()) {
            throw new IllegalArgumentException("At least one visual evidence reference is required.");
        }
        if (!Double.isFinite(confidence) || confidence < 0.0 || confidence > 1.0) {
            throw new IllegalArgumentException("confidence must be between 0 and 1.");
        }
        this.confidence = confidence;
        this.description = blankToNull(description);
    }

    private static String requireText(String value, String field) {
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException(field + " must not be blank.");
        }
        return value.trim();
    }

    private static String blankToNull(String value) {
        return value == null || value.trim().isEmpty() ? null : value.trim();
    }

    private static List<String> immutableTextList(List<String> values, String field) {
        if (values == null) {
            throw new IllegalArgumentException(field + " must not be null.");
        }
        List<String> copy = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (String value : values) {
            String item = requireText(value, field);
            if (!seen.add(item)) {
                throw new IllegalArgumentException(field + " must not contain duplicates.");
            }
            copy.add(item);
        }
        return Collections.unmodifiableList(copy);
    }

    private static <T> List<T> immutableUnique(List<T> values, String field) {
        if (values == null) {
            throw new IllegalArgumentException(field + " must not be null.");
        }
        List<T> copy = new ArrayList<>();
        Set<T> seen = new HashSet<>();
        for (T value : values) {
            if (value == null || !seen.add(value)) {
                throw new IllegalArgumentException(field + " must contain unique non-null values.");
            }
            copy.add(value);
        }
        return Collections.unmodifiableList(copy);
    }

    public String getPersonRef() { return personRef; }
    public long getStartMs() { return startMs; }
    public long getEndMs() { return endMs; }
    public List<Action> getActions() { return actions; }
    public Posture getPostureAtStart() { return postureAtStart; }
    public Posture getPostureAtEnd() { return postureAtEnd; }
    public Phase getPhase() { return phase; }
    public List<VideoPersonAppearance.BodyPart> getInvolvedBodyParts() { return involvedBodyParts; }
    public List<String> getRelatedEntityRefs() { return relatedEntityRefs; }
    public List<String> getEvidenceIds() { return evidenceIds; }
    public double getConfidence() { return confidence; }
    public String getDescription() { return description; }
}
