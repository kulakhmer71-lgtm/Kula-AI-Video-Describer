package com.kula.aivideodescriber.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Immutable, chronological audio-turn index for one video job.
 * Overlapping turns are intentionally retained to represent simultaneous speech.
 */
public final class AudioTurnTimeline {
    private final long durationMs;
    private final List<AudioSpeechTurn> turns;

    public AudioTurnTimeline(long durationMs, List<AudioSpeechTurn> turns) {
        if (durationMs <= 0) {
            throw new IllegalArgumentException("durationMs must be positive.");
        }
        if (turns == null) {
            throw new IllegalArgumentException("turns must not be null.");
        }
        Set<String> ids = new HashSet<>();
        List<AudioSpeechTurn> copy = new ArrayList<>();
        for (AudioSpeechTurn turn : turns) {
            if (turn == null) throw new IllegalArgumentException("turns must not contain null.");
            if (turn.getEndMs() > durationMs) {
                throw new IllegalArgumentException("Audio turn exceeds media duration: " + turn.getId());
            }
            if (!ids.add(turn.getId())) {
                throw new IllegalArgumentException("Duplicate audio turn id: " + turn.getId());
            }
            copy.add(turn);
        }
        copy.sort(Comparator.comparingLong(AudioSpeechTurn::getStartMs)
                .thenComparingLong(AudioSpeechTurn::getEndMs)
                .thenComparing(AudioSpeechTurn::getId));
        this.durationMs = durationMs;
        this.turns = Collections.unmodifiableList(copy);
    }

    public long getDurationMs() { return durationMs; }
    public List<AudioSpeechTurn> getTurns() { return turns; }
    public int getTurnCount() { return turns.size(); }
}
