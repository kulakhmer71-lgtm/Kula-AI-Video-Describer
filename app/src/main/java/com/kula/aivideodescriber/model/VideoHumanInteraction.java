package com.kula.aivideodescriber.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Evidence-grounded, time-bounded interaction between two tracked participants.
 * It records observable actions, not relationship status, private intent, or consent.
 */
public final class VideoHumanInteraction {
    public enum Type {
        APPROACHING, MOVING_AWAY, FACING_EACH_OTHER,
        HOLDING_HANDS, HUGGING, KISSING, GENTLE_TOUCH,
        CARESSING, COMFORTING, SUPPORTING, HANDSHAKE,
        HIGH_FIVE, DANCING_TOGETHER, SHARING_OBJECT,
        HELPING, PLAYING_TOGETHER, ARGUMENT_GESTURE,
        PHYSICAL_CONFLICT, UNKNOWN
    }

    public enum ContactArea {
        HAND, ARM, SHOULDER, HEAD, FACE, BACK,
        WAIST_OR_SIDE, MULTIPLE_AREAS, NOT_CLEAR, NO_CONTACT
    }

    public enum Response {
        RECIPROCAL, WELCOMING, NEUTRAL, WITHDRAWING,
        RESISTING, NOT_OBSERVED, UNCLEAR
    }

    private final String firstPersonRef;
    private final String secondPersonRef;
    private final long startMs;
    private final long endMs;
    private final Type type;
    private final ContactArea contactArea;
    private final Response response;
    private final String observableCues;
    private final List<String> evidenceIds;
    private final double confidence;

    public VideoHumanInteraction(String firstPersonRef, String secondPersonRef,
            long startMs, long endMs, Type type, ContactArea contactArea,
            Response response, String observableCues, List<String> evidenceIds,
            double confidence) {
        this.firstPersonRef = requireText(firstPersonRef, "firstPersonRef");
        this.secondPersonRef = requireText(secondPersonRef, "secondPersonRef");
        if (this.firstPersonRef.equals(this.secondPersonRef)) {
            throw new IllegalArgumentException("An interaction must involve two distinct tracked participants.");
        }
        if (startMs < 0 || endMs < startMs) {
            throw new IllegalArgumentException("Interaction timestamps must be non-negative and ordered.");
        }
        this.startMs = startMs;
        this.endMs = endMs;
        this.type = type == null ? Type.UNKNOWN : type;
        this.contactArea = contactArea == null ? ContactArea.NOT_CLEAR : contactArea;
        this.response = response == null ? Response.UNCLEAR : response;
        this.observableCues = blankToNull(observableCues);
        this.evidenceIds = immutableTextList(evidenceIds);
        if (this.evidenceIds.isEmpty()) {
            throw new IllegalArgumentException("At least one supporting visual evidence reference is required.");
        }
        if (!Double.isFinite(confidence) || confidence < 0.0 || confidence > 1.0) {
            throw new IllegalArgumentException("confidence must be between 0 and 1.");
        }
        this.confidence = confidence;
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

    private static List<String> immutableTextList(List<String> values) {
        if (values == null) throw new IllegalArgumentException("evidenceIds must not be null.");
        List<String> copy = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (String value : values) {
            String item = requireText(value, "evidenceId");
            if (!seen.add(item)) throw new IllegalArgumentException("Duplicate evidence id: " + item);
            copy.add(item);
        }
        return Collections.unmodifiableList(copy);
    }

    public String getFirstPersonRef() { return firstPersonRef; }
    public String getSecondPersonRef() { return secondPersonRef; }
    public long getStartMs() { return startMs; }
    public long getEndMs() { return endMs; }
    public Type getType() { return type; }
    public ContactArea getContactArea() { return contactArea; }
    public Response getResponse() { return response; }
    public String getObservableCues() { return observableCues; }
    public List<String> getEvidenceIds() { return evidenceIds; }
    public double getConfidence() { return confidence; }
}
