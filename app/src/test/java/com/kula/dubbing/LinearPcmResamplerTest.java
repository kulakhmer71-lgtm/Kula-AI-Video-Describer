package com.kula.dubbing;

import org.junit.Test;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.*;

public class LinearPcmResamplerTest {
    @Test public void upsamplesWithInterpolatedMidpoints() throws Exception {
        LinearPcmResampler resampler = new LinearPcmResampler(8000, 16000);
        List<Short> output = new ArrayList<>();
        for (short sample : new short[]{0, 1000, 2000}) {
            resampler.write(sample, output::add);
        }
        assertArrayEquals(new Short[]{0, 500, 1000, 1500, 2000},
                output.toArray(new Short[0]));
    }

    @Test public void downsamplesAtCorrectSourcePositions() throws Exception {
        LinearPcmResampler resampler = new LinearPcmResampler(48000, 16000);
        List<Short> output = new ArrayList<>();
        for (short sample : new short[]{0, 100, 200, 300, 400, 500, 600}) {
            resampler.write(sample, output::add);
        }
        assertArrayEquals(new Short[]{0, 300, 600}, output.toArray(new Short[0]));
    }

    @Test public void keepsInterpolationStateAcrossInputBuffers() throws Exception {
        LinearPcmResampler resampler = new LinearPcmResampler(8000, 16000);
        List<Short> output = new ArrayList<>();
        resampler.write((short) 0, output::add);
        resampler.write((short) 1000, output::add);
        resampler.write((short) 2000, output::add);
        assertEquals(5, output.size());
        assertEquals(500, output.get(1).shortValue());
        assertEquals(1500, output.get(3).shortValue());
    }

    @Test public void producesExpectedFrameCountFor44100HzSecond() throws Exception {
        LinearPcmResampler resampler = new LinearPcmResampler(44100, 16000);
        final int[] count = {0};
        for (int i = 0; i < 44100; i++) {
            resampler.write((short) (i % 1000), sample -> count[0]++);
        }
        assertEquals(16000, count[0]);
    }
}
