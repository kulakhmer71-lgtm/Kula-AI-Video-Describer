package com.kula.aivideodescriber.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Evidence-coverage assessment for one participant/time window.
 * This is a quality gate for a future interpretation model, not an emotion,
 * intent, identity, or behavior classifier.
 */
public final class VideoHumanCueAssessment {
    public enum Readiness {
        INSUFFICIENT_EVIDENCE,
        LIMITED_EVIDENCE,
        MULTI_CUE_EVIDENCE
    }

    private final Readiness readiness;
    private final int usableCueCount;
    private final int distinctFamilyCount;
    private final boolean hasVisualEvidence;
    private final boolean hasAudioEvidence;
    private final List<VideoHumanCue.Family> observedFamilies;
    private final List<String> evidenceIds;

    private VideoHumanCueAssessment(Readiness readiness, int usableCueCount,
            int distinctFamilyCount, boolean hasVisualEvidence,
            boolean hasAudioEvidence, List<VideoHumanCue.Family> observedFamilies,
            List<String> evidenceIds) {
        this.readiness = readiness;
        this.usableCueCount = usableCueCount;
        this.distinctFamilyCount = distinctFamilyCount;
        this.hasVisualEvidence = hasVisualEvidence;
        this.hasAudioEvidence = hasAudioEvidence;
        this.observedFamilies = Collections.unmodifiableList(
                new ArrayList<>(observedFamilies));
        this.evidenceIds = Collections.unmodifiableList(new ArrayList<>(evidenceIds));
    }

    public static VideoHumanCueAssessment assess(VideoHumanCueWindow window,
            double minimumConfidence, int requiredFamilies) {
        if (window == null) throw new IllegalArgumentException("window must not be null.");
        if (!Double.isFinite(minimumConfidence)
                || minimumConfidence < 0.0 || minimumConfidence > 1.0) {
            throw new IllegalArgumentException("minimumConfidence must be between 0 and 1.");
        }
        if (requiredFamilies < 1
                || requiredFamilies > VideoHumanCue.Family.values().length) {
            throw new IllegalArgumentException("requiredFamilies is outside the supported range.");
        }

        EnumSet<VideoHumanCue.Family> families =
                EnumSet.noneOf(VideoHumanCue.Family.class);
        Set<String> evidence = new LinkedHashSet<>();
        boolean visual = false;
        boolean audio = false;
        int usableCount = 0;
        for (VideoHumanCue cue : window.getCues()) {
            if (!cue.isUsableForInterpretation(minimumConfidence)) continue;
            usableCount++;
            families.add(cue.getFamily());
            evidence.add(cue.getEvidenceId());
            if (cue.getEvidenceModality() == EvidenceReference.Modality.VISUAL_FRAME) {
                visual = true;
            } else {
                audio = true;
            }
        }

        Readiness readiness;
        if (usableCount == 0) {
            readiness = Readiness.INSUFFICIENT_EVIDENCE;
        } else if (families.size() < requiredFamilies) {
            readiness = Readiness.LIMITED_EVIDENCE;
        } else {
            readiness = Readiness.MULTI_CUE_EVIDENCE;
        }
        return new VideoHumanCueAssessment(readiness, usableCount, families.size(),
                visual, audio, new ArrayList<>(families), new ArrayList<>(evidence));
    }

    public Readiness getReadiness() { return readiness; }
    public int getUsableCueCount() { return usableCueCount; }
    public int getDistinctFamilyCount() { return distinctFamilyCount; }
    public boolean hasVisualEvidence() { return hasVisualEvidence; }
    public boolean hasAudioEvidence() { return hasAudioEvidence; }
    public List<VideoHumanCue.Family> getObservedFamilies() { return observedFamilies; }
    public List<String> getEvidenceIds() { return evidenceIds; }
}
