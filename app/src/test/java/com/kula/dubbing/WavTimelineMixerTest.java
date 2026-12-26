package com.kula.dubbing;

import org.junit.Test;
import static org.junit.Assert.*;

public class WavTimelineMixerTest {
    @Test public void exactDurationReturnsOriginalSamples() throws Exception {
        short[] input = new short[]{-1000, 0, 1000, 2000};
        assertSame(input, WavTimelineMixer.fitToDuration(input, 4));
    }

    @Test public void stretchesWithinSupportedRatio() throws Exception {
        short[] input = new short[]{-1000, 0, 1000, 2000};
        short[] output = WavTimelineMixer.fitToDuration(input, 6);
        assertEquals(6, output.length);
        assertEquals(input[0], output[0]);
    }

    @Test public void compressesWithinSupportedRatio() throws Exception {
        short[] input = new short[]{-1000, 0, 1000, 2000, 3000, 4000};
        short[] output = WavTimelineMixer.fitToDuration(input, 4);
        assertEquals(4, output.length);
        assertEquals(input[0], output[0]);
    }

    @Test(expected = java.io.IOException.class)
    public void rejectsExtremeDurationMismatch() throws Exception {
        WavTimelineMixer.fitToDuration(new short[100], 50);
    }

    @Test(expected = java.io.IOException.class)
    public void rejectsEmptyAudio() throws Exception {
        WavTimelineMixer.fitToDuration(new short[0], 100);
    }
}
