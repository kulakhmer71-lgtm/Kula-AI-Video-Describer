package com.kula.dubbing;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Strict parser for the timestamped transcript format consumed by the dubbing pipeline. */
final class TimestampedTranscriptParser {
    private static final Pattern SEGMENT = Pattern.compile(
            "^\\s*\\[(\\d+)\\s*-\\s*(\\d+)\\]\\s*(?:\\[speaker=([ABC])\\]\\s*)?(.+?)\\s*$");

    private TimestampedTranscriptParser() { }

    static List<Segment> parse(String transcript) {
        List<Segment> result = new ArrayList<>();
        if (transcript == null || transcript.trim().isEmpty()) return result;

        String[] lines = transcript.split("\\r?\\n", -1);
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            if (line.trim().isEmpty()) continue;
            Matcher matcher = SEGMENT.matcher(line);
            if (!matcher.matches()) {
                throw new IllegalArgumentException("DUB_INVALID_TRANSCRIPT_LINE:" + (i + 1));
            }
            try {
                int start = Integer.parseInt(matcher.group(1));
                int end = Integer.parseInt(matcher.group(2));
                if (end <= start) {
                    throw new IllegalArgumentException("DUB_INVALID_TRANSCRIPT_RANGE:" + (i + 1));
                }
                String speaker = matcher.group(3) == null ? "A" : matcher.group(3);
                String text = matcher.group(4).trim();
                if (text.isEmpty()) {
                    throw new IllegalArgumentException("DUB_EMPTY_TRANSCRIPT_TEXT:" + (i + 1));
                }
                result.add(new Segment(start, end, speaker, text));
            } catch (NumberFormatException error) {
                throw new IllegalArgumentException("DUB_TRANSCRIPT_TIMESTAMP_OUT_OF_RANGE:" + (i + 1), error);
            }
        }
        return result;
    }

    static final class Segment {
        final int startMs;
        final int endMs;
        final String speakerId;
        final String text;

        Segment(int start, int end, String speaker, String value) {
            startMs = start;
            endMs = end;
            speakerId = speaker;
            text = value;
        }
    }
}
