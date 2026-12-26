package com.kula.dubbing;

import org.junit.Test;
import java.util.List;
import static org.junit.Assert.*;

public class TimestampedTranscriptParserTest {
    @Test public void parsesDefaultAndExplicitSpeakers() {
        List<TimestampedTranscriptParser.Segment> segments =
                TimestampedTranscriptParser.parse("[0-1200] Hello\n[1200-2400][speaker=B] Goodbye\n[2400-3000][speaker=C] End");
        assertEquals(3, segments.size());
        assertEquals("A", segments.get(0).speakerId);
        assertEquals("Hello", segments.get(0).text);
        assertEquals("B", segments.get(1).speakerId);
        assertEquals("C", segments.get(2).speakerId);
    }

    @Test public void ignoresBlankLinesButPreservesValidSegments() {
        List<TimestampedTranscriptParser.Segment> segments =
                TimestampedTranscriptParser.parse("\n[0-500] First\n  \n[500-900] Second\n");
        assertEquals(2, segments.size());
    }

    @Test public void emptyTranscriptReturnsNoSegments() {
        assertTrue(TimestampedTranscriptParser.parse(" \n ").isEmpty());
    }

    @Test public void malformedLineIsRejectedInsteadOfSilentlyDropped() {
        try {
            TimestampedTranscriptParser.parse("[0-500] Valid\nthis line has no timestamp");
            fail("Expected malformed line rejection");
        } catch (IllegalArgumentException error) {
            assertEquals("DUB_INVALID_TRANSCRIPT_LINE:2", error.getMessage());
        }
    }

    @Test public void invalidTimeRangeIsRejected() {
        try {
            TimestampedTranscriptParser.parse("[500-500] Empty duration");
            fail("Expected invalid range rejection");
        } catch (IllegalArgumentException error) {
            assertEquals("DUB_INVALID_TRANSCRIPT_RANGE:1", error.getMessage());
        }
    }

    @Test public void timestampOverflowIsRejected() {
        try {
            TimestampedTranscriptParser.parse("[999999999999-1000000000000] Overflow");
            fail("Expected timestamp overflow rejection");
        } catch (IllegalArgumentException error) {
            assertEquals("DUB_TRANSCRIPT_TIMESTAMP_OUT_OF_RANGE:1", error.getMessage());
        }
    }
}
