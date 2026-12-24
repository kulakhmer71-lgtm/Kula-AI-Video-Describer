package com.kula.aivideodescriber.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Immutable collection of cues for one participant and one bounded interval.
 * It reports evidence coverage only; it never assigns an emotional label.
 */
public final class VideoHumanCueWindow {
    private final String personRef;
    private final long startMs;
    private final long endMs;
    private final List<VideoHumanCue> cues;

    public VideoHumanCueWindow(String personRef, long startMs, long endMs,
            List<VideoHumanCue> cues) {
        if (personRef == null || personRef.trim().isEmpty()) {
            throw new IllegalArgumentException("personRef must not be blank.");
        }
        if (startMs < 0 || endMs < startMs) {
            throw new IllegalArgumentException("Window timestamps must be non-negative and ordered.");
        }
        if (cues == null) throw new IllegalArgumentException("cues must not be null.");
        this.personRef = personRef.trim();
        this.startMs = startMs;
        this.endMs = endMs;

        List<VideoHumanCue> copy = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        for (VideoHumanCue cue : cues) {
            if (cue == null) throw new IllegalArgumentException("Cue must not be null.");
            if (!this.personRef.equals(cue.getPersonRef())) {
                throw new IllegalArgumentException("All cues must belong to the window participant.");
            }
            if (cue.getStartMs() < startMs || cue.getEndMs() > endMs) {
                throw new IllegalArgumentException("Cue must be contained within the window.");
            }
            if (!ids.add(cue.getId())) {
                throw new IllegalArgumentException("Duplicate cue id: " + cue.getId());
            }
            copy.add(cue);
        }
        this.cues = Collections.unmodifiableList(copy);
    }

    public String getPersonRef() { return personRef; }
    public long getStartMs() { return startMs; }
    public long getEndMs() { return endMs; }
    public List<VideoHumanCue> getCues() { return cues; }

    public int countUsableCueFamilies(double minimumConfidence) {
        EnumSet<VideoHumanCue.Family> families =
                EnumSet.noneOf(VideoHumanCue.Family.class);
        for (VideoHumanCue cue : cues) {
            if (cue.isUsableForInterpretation(minimumConfidence)) {
                families.add(cue.getFamily());
            }
        }
        return families.size();
    }

    public boolean hasMultiFamilyEvidence(double minimumConfidence, int requiredFamilies) {
        if (requiredFamilies < 1 || requiredFamilies > VideoHumanCue.Family.values().length) {
            throw new IllegalArgumentException("requiredFamilies is outside the supported range.");
        }
        return countUsableCueFamilies(minimumConfidence) >= requiredFamilies;
    }

    public List<VideoHumanCue> getUsableCues(double minimumConfidence) {
        List<VideoHumanCue> result = new ArrayList<>();
        for (VideoHumanCue cue : cues) {
            if (cue.isUsableForInterpretation(minimumConfidence)) result.add(cue);
        }
        return Collections.unmodifiableList(result);
    }
}
