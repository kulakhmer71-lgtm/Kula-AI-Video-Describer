package com.kula.aivideodescriber.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Evidence-grounded description of a visible person's appearance in one
 * time range. Descriptors are observations, not identity or demographic labels.
 */
public final class VideoPersonAppearance {
    public enum BodyBuild {
        SLENDER, AVERAGE, BROAD, STOCKY, MUSCULAR, CURVY, NOT_CLEAR
    }

    public enum BodyPart {
        HEAD, FACE, HAIR, FOREHEAD, EYES, EYEBROWS, NOSE, MOUTH, LIPS, TEETH,
        CHEEKS, CHIN, EARS, NECK, SHOULDERS, LEFT_SHOULDER, RIGHT_SHOULDER,
        CHEST, BACK, TORSO, ABDOMEN, WAIST, HIPS, PELVIC_REGION, INTIMATE_REGION, ARMS, LEFT_ARM, RIGHT_ARM,
        UPPER_ARMS, LEFT_UPPER_ARM, RIGHT_UPPER_ARM, ELBOWS, LEFT_ELBOW, RIGHT_ELBOW,
        FOREARMS, LEFT_FOREARM, RIGHT_FOREARM, WRISTS, LEFT_WRIST, RIGHT_WRIST,
        HANDS, LEFT_HAND, RIGHT_HAND, PALMS, LEFT_PALM, RIGHT_PALM, FINGERS,
        LEFT_FINGERS, RIGHT_FINGERS, LEGS, LEFT_LEG, RIGHT_LEG, THIGHS, LEFT_THIGH, RIGHT_THIGH, KNEES,
        LEFT_KNEE, RIGHT_KNEE, CALVES, LEFT_CALF, RIGHT_CALF, ANKLES,
        LEFT_ANKLE, RIGHT_ANKLE, FEET, LEFT_FOOT, RIGHT_FOOT, TOES, LEFT_TOES, RIGHT_TOES
    }

    public enum Visibility {
        CLEAR, PARTLY_VISIBLE, OCCLUDED, OUT_OF_FRAME, UNCLEAR
    }

    private final String personRef;
    private final long startMs;
    private final long endMs;
    private final List<String> evidenceIds;
    private final double confidence;
    private final String faceShape;
    private final String hairDescription;
    private final String eyesDescription;
    private final String eyebrowsDescription;
    private final String noseDescription;
    private final String mouthDescription;
    private final String earsDescription;
    private final String facialHairDescription;
    private final String expressionDescription;
    private final BodyBuild bodyBuild;
    private final String bodyShapeDescription;
    private final String postureDescription;
    private final String movementDescription;
    private final String clothingDescription;
    private final Map<BodyPart, Visibility> bodyPartVisibility;

    public VideoPersonAppearance(
            String personRef, long startMs, long endMs, List<String> evidenceIds,
            double confidence, String faceShape, String hairDescription,
            String eyesDescription, String eyebrowsDescription, String noseDescription,
            String mouthDescription, String earsDescription, String facialHairDescription,
            String expressionDescription, BodyBuild bodyBuild, String bodyShapeDescription,
            String postureDescription, String movementDescription, String clothingDescription,
            Map<BodyPart, Visibility> bodyPartVisibility) {
        this.personRef = requireText(personRef, "personRef");
        if (startMs < 0 || endMs < startMs) {
            throw new IllegalArgumentException("Appearance timestamps must be non-negative and ordered.");
        }
        this.startMs = startMs;
        this.endMs = endMs;
        if (evidenceIds == null || evidenceIds.isEmpty()) {
            throw new IllegalArgumentException("At least one visual evidence reference is required.");
        }
        List<String> ids = new ArrayList<>();
        Set<String> unique = new HashSet<>();
        for (String id : evidenceIds) {
            String valid = requireText(id, "evidenceId");
            if (!unique.add(valid)) {
                throw new IllegalArgumentException("Duplicate evidence id: " + valid);
            }
            ids.add(valid);
        }
        this.evidenceIds = Collections.unmodifiableList(ids);
        if (!Double.isFinite(confidence) || confidence < 0.0 || confidence > 1.0) {
            throw new IllegalArgumentException("confidence must be between 0 and 1.");
        }
        this.confidence = confidence;
        this.faceShape = blankToNull(faceShape);
        this.hairDescription = blankToNull(hairDescription);
        this.eyesDescription = blankToNull(eyesDescription);
        this.eyebrowsDescription = blankToNull(eyebrowsDescription);
        this.noseDescription = blankToNull(noseDescription);
        this.mouthDescription = blankToNull(mouthDescription);
        this.earsDescription = blankToNull(earsDescription);
        this.facialHairDescription = blankToNull(facialHairDescription);
        this.expressionDescription = blankToNull(expressionDescription);
        this.bodyBuild = bodyBuild;
        this.bodyShapeDescription = blankToNull(bodyShapeDescription);
        this.postureDescription = blankToNull(postureDescription);
        this.movementDescription = blankToNull(movementDescription);
        this.clothingDescription = blankToNull(clothingDescription);
        if (bodyPartVisibility == null) {
            throw new IllegalArgumentException("bodyPartVisibility must not be null.");
        }
        Map<BodyPart, Visibility> parts = new EnumMap<>(BodyPart.class);
        for (Map.Entry<BodyPart, Visibility> entry : bodyPartVisibility.entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null) {
                throw new IllegalArgumentException("Body part and visibility must not be null.");
            }
            parts.put(entry.getKey(), entry.getValue());
        }
        this.bodyPartVisibility = Collections.unmodifiableMap(parts);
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

    public String getPersonRef() { return personRef; }
    public long getStartMs() { return startMs; }
    public long getEndMs() { return endMs; }
    public List<String> getEvidenceIds() { return evidenceIds; }
    public double getConfidence() { return confidence; }
    public String getFaceShape() { return faceShape; }
    public String getHairDescription() { return hairDescription; }
    public String getEyesDescription() { return eyesDescription; }
    public String getEyebrowsDescription() { return eyebrowsDescription; }
    public String getNoseDescription() { return noseDescription; }
    public String getMouthDescription() { return mouthDescription; }
    public String getEarsDescription() { return earsDescription; }
    public String getFacialHairDescription() { return facialHairDescription; }
    public String getExpressionDescription() { return expressionDescription; }
    public BodyBuild getBodyBuild() { return bodyBuild; }
    public String getBodyShapeDescription() { return bodyShapeDescription; }
    public String getPostureDescription() { return postureDescription; }
    public String getMovementDescription() { return movementDescription; }
    public String getClothingDescription() { return clothingDescription; }
    public Map<BodyPart, Visibility> getBodyPartVisibility() { return bodyPartVisibility; }

    /**
     * Returns a complete checklist for every declared body part. Missing analyzer
     * observations are explicitly UNCLEAR rather than silently treated as visible
     * or absent. The returned map always contains every BodyPart enum value.
     */
    public Map<BodyPart, Visibility> getCompleteBodyPartVisibility() {
        Map<BodyPart, Visibility> complete = new EnumMap<>(BodyPart.class);
        for (BodyPart part : BodyPart.values()) {
            Visibility visibility = bodyPartVisibility.get(part);
            complete.put(part, visibility == null ? Visibility.UNCLEAR : visibility);
        }
        return Collections.unmodifiableMap(complete);
    }

    /** Returns body parts for which the analyzer supplied no explicit observation. */
    public List<BodyPart> getUnreportedBodyParts() {
        List<BodyPart> missing = new ArrayList<>();
        for (BodyPart part : BodyPart.values()) {
            if (!bodyPartVisibility.containsKey(part)) {
                missing.add(part);
            }
        }
        return Collections.unmodifiableList(missing);
    }

    /** Returns the recorded state, or UNCLEAR when no observation was supplied. */
    public Visibility getVisibilityOrUnclear(BodyPart part) {
        if (part == null) {
            throw new IllegalArgumentException("part must not be null.");
        }
        Visibility visibility = bodyPartVisibility.get(part);
        return visibility == null ? Visibility.UNCLEAR : visibility;
    }
}
