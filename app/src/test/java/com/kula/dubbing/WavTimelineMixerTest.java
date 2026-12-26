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

    @Test public void readsDurationWithoutLoadingPcm() throws Exception {
        java.io.File wav = createSilentWav(16000, 16000);
        try {
            assertEquals(1000L, WavTimelineMixer.durationMs(wav, 16000));
        } finally {
            wav.delete();
        }
    }

    @Test(expected = java.io.IOException.class)
    public void durationRejectsWrongSampleRate() throws Exception {
        java.io.File wav = createSilentWav(16000, 16000);
        try {
            WavTimelineMixer.durationMs(wav, 24000);
        } finally {
            wav.delete();
        }
    }

    private static java.io.File createSilentWav(int sampleRate, int frames) throws Exception {
        int dataBytes = frames * 2;
        java.nio.ByteBuffer bytes = java.nio.ByteBuffer.allocate(44 + dataBytes)
                .order(java.nio.ByteOrder.LITTLE_ENDIAN);
        bytes.put("RIFF".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        bytes.putInt(36 + dataBytes);
        bytes.put("WAVEfmt ".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        bytes.putInt(16);
        bytes.putShort((short) 1);
        bytes.putShort((short) 1);
        bytes.putInt(sampleRate);
        bytes.putInt(sampleRate * 2);
        bytes.putShort((short) 2);
        bytes.putShort((short) 16);
        bytes.put("data".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        bytes.putInt(dataBytes);
        java.io.File file = java.io.File.createTempFile("kula_duration_", ".wav");
        try (java.io.FileOutputStream output = new java.io.FileOutputStream(file)) {
            output.write(bytes.array());
        }
        return file;
    }
}
