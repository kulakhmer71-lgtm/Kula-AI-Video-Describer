package com.kula.aivideodescriber.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Evidence-grounded narrative claims supplied by a future analysis service.
 * This class validates and organizes claims; it never generates story meaning.
 */
public final class VideoNarrativeContext {
    public enum ClaimType {
        OBSERVATION,
        INTERPRETATION
    }

    public enum Scope {
        SCENE,
        WHOLE_VIDEO
    }

    public static final class Claim {
        private final String id;
        private final ClaimType type;
        private final Scope scope;
        private final int sceneIndex;
        private final String text;
        private final double confidence;
        private final List<String> eventIds;
        private final List<String> findingIds;

        public Claim(String id, ClaimType type, Scope scope, int sceneIndex,
                     String text, double confidence, List<String> eventIds,
                     List<String> findingIds) {
            this.id = requireText(id, "id");
            if (type == null || scope == null) {
                throw new IllegalArgumentException("type and scope are required.");
            }
            this.type = type;
            this.scope = scope;
            if (scope == Scope.SCENE && sceneIndex < 0) {
                throw new IllegalArgumentException("Scene claims require a non-negative scene index.");
            }
            if (scope == Scope.WHOLE_VIDEO && sceneIndex != -1) {
                throw new IllegalArgumentException("Whole-video claims must use sceneIndex -1.");
            }
            this.sceneIndex = sceneIndex;
            this.text = requireText(text, "text");
            if (Double.isNaN(confidence) || Double.isInfinite(confidence)
                    || confidence < 0.0 || confidence > 1.0) {
                throw new IllegalArgumentException("confidence must be between 0.0 and 1.0.");
            }
            this.confidence = confidence;
            this.eventIds = immutableUniqueTextList(eventIds, "eventIds", true);
            this.findingIds = immutableUniqueTextList(findingIds, "findingIds", false);
        }

        public String getId() { return id; }
        public ClaimType getType() { return type; }
        public Scope getScope() { return scope; }
        public int getSceneIndex() { return sceneIndex; }
        public String getText() { return text; }
        public double getConfidence() { return confidence; }
        public List<String> getEventIds() { return eventIds; }
        public List<String> getFindingIds() { return findingIds; }
    }

    private final List<Claim> claims;
    private final Map<Integer, List<Claim>> claimsByScene;
    private final List<Claim> wholeVideoClaims;

    private VideoNarrativeContext(List<Claim> claims,
                                  Map<Integer, List<Claim>> claimsByScene,
                                  List<Claim> wholeVideoClaims) {
        this.claims = Collections.unmodifiableList(new ArrayList<>(claims));
        Map<Integer, List<Claim>> sceneCopy = new HashMap<>();
        for (Map.Entry<Integer, List<Claim>> entry : claimsByScene.entrySet()) {
            sceneCopy.put(entry.getKey(),
                    Collections.unmodifiableList(new ArrayList<>(entry.getValue())));
        }
        this.claimsByScene = Collections.unmodifiableMap(sceneCopy);
        this.wholeVideoClaims = Collections.unmodifiableList(new ArrayList<>(wholeVideoClaims));
    }

    public static VideoNarrativeContext create(VideoStoryContext storyContext,
                                                VideoEvidenceReview evidenceReview,
                                                List<Claim> claims) {
        if (storyContext == null || evidenceReview == null || claims == null) {
            throw new IllegalArgumentException("storyContext, evidenceReview and claims are required.");
        }
        Map<String, VideoEvent> eventsById = new HashMap<>();
        Map<String, Integer> eventScenes = new HashMap<>();
        for (VideoStoryContext.Scene scene : storyContext.getScenes()) {
            for (VideoEvent event : scene.getEvents()) {
                eventsById.put(event.getId(), event);
                eventScenes.put(event.getId(), scene.getIndex());
            }
        }
        Set<String> findingIds = new HashSet<>();
        for (VideoEvidenceReview.Finding finding : evidenceReview.getFindings()) {
            findingIds.add(finding.getId());
        }
        Set<String> claimIds = new HashSet<>();
        List<Claim> ordered = new ArrayList<>();
        Map<Integer, List<Claim>> byScene = new HashMap<>();
        List<Claim> whole = new ArrayList<>();
        for (Claim claim : claims) {
            if (claim == null) {
                throw new IllegalArgumentException("claims must not contain null.");
            }
            if (!claimIds.add(claim.getId())) {
                throw new IllegalArgumentException("Duplicate claim id: " + claim.getId());
            }
            if (claim.getScope() == Scope.SCENE
                    && claim.getSceneIndex() >= storyContext.getScenes().size()) {
                throw new IllegalArgumentException("Claim references an unknown scene: "
                        + claim.getSceneIndex());
            }
            for (String eventId : claim.getEventIds()) {
                if (!eventsById.containsKey(eventId)) {
                    throw new IllegalArgumentException("Claim references an unknown event: " + eventId);
                }
                if (claim.getScope() == Scope.SCENE
                        && !Integer.valueOf(claim.getSceneIndex()).equals(eventScenes.get(eventId))) {
                    throw new IllegalArgumentException(
                            "Scene claim references an event outside its scene: " + eventId);
                }
            }
            for (String findingId : claim.getFindingIds()) {
                if (!findingIds.contains(findingId)) {
                    throw new IllegalArgumentException(
                            "Claim references an unknown review finding: " + findingId);
                }
            }
            ordered.add(claim);
            if (claim.getScope() == Scope.SCENE) {
                List<Claim> sceneClaims = byScene.get(claim.getSceneIndex());
                if (sceneClaims == null) {
                    sceneClaims = new ArrayList<>();
                    byScene.put(claim.getSceneIndex(), sceneClaims);
                }
                sceneClaims.add(claim);
            } else {
                whole.add(claim);
            }
        }
        final Map<String, Long> startTimes = new HashMap<>();
        for (Map.Entry<String, VideoEvent> entry : eventsById.entrySet()) {
            startTimes.put(entry.getKey(), entry.getValue().getStartMs());
        }
        Comparator<Claim> chronological = new Comparator<Claim>() {
            @Override public int compare(Claim left, Claim right) {
                long leftTime = earliest(left, startTimes);
                long rightTime = earliest(right, startTimes);
                int timeOrder = Long.compare(leftTime, rightTime);
                return timeOrder != 0 ? timeOrder : left.getId().compareTo(right.getId());
            }
        };
        Collections.sort(ordered, new Comparator<Claim>() {
            @Override public int compare(Claim left, Claim right) {
                int scopeOrder = left.getScope().compareTo(right.getScope());
                if (scopeOrder != 0) return scopeOrder;
                int sceneOrder = Integer.compare(left.getSceneIndex(), right.getSceneIndex());
                return sceneOrder != 0 ? sceneOrder : chronological.compare(left, right);
            }
        });
        for (List<Claim> sceneClaims : byScene.values()) {
            Collections.sort(sceneClaims, chronological);
        }
        Collections.sort(whole, chronological);
        return new VideoNarrativeContext(ordered, byScene, whole);
    }

    private static long earliest(Claim claim, Map<String, Long> startTimes) {
        long earliest = Long.MAX_VALUE;
        for (String eventId : claim.getEventIds()) {
            Long start = startTimes.get(eventId);
            if (start != null && start < earliest) earliest = start;
        }
        return earliest;
    }

    public List<Claim> getClaims() { return claims; }

    public List<Claim> getClaimsForScene(int sceneIndex) {
        List<Claim> result = claimsByScene.get(sceneIndex);
        return result == null ? Collections.<Claim>emptyList() : result;
    }

    public List<Claim> getWholeVideoClaims() { return wholeVideoClaims; }

    private static List<String> immutableUniqueTextList(List<String> values,
                                                         String field, boolean required) {
        if (values == null || (required && values.isEmpty())) {
            throw new IllegalArgumentException(field + (required ? " must not be empty." : " must not be null."));
        }
        Set<String> seen = new HashSet<>();
        List<String> copy = new ArrayList<>();
        for (String value : values) {
            String valid = requireText(value, field);
            if (!seen.add(valid)) {
                throw new IllegalArgumentException("Duplicate value in " + field + ": " + valid);
            }
            copy.add(valid);
        }
        return Collections.unmodifiableList(copy);
    }

    private static String requireText(String value, String field) {
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException(field + " must not be blank.");
        }
        return value.trim();
    }
}
