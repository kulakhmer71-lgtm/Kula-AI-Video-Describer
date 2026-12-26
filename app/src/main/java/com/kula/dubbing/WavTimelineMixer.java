package com.kula.dubbing;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;

/** Mixes translated 24 kHz WAV clips over the original 16 kHz mono source timeline. */
public final class WavTimelineMixer {
    private WavTimelineMixer() {}

    public static File mix(File source16k, List<Clip> clips, File output24k,
                          float originalGain, float voiceGain) throws IOException {
        short[] source = readPcm16Mono(source16k, 16000);
        int sourceFrames24k = (int) Math.ceil(source.length * 1.5);
        int totalFrames = sourceFrames24k;
        for (Clip clip : clips) {
            int start = Math.max(0, clip.startMs * 24);
            totalFrames = Math.max(totalFrames, start + clip.samples.length);
        }
        if (totalFrames <= 0 || totalFrames > 24_000 * 60 * 10) {
            throw new IOException("DUB_OUTPUT_DURATION_INVALID");
        }

        float[] mix = new float[totalFrames];
        // Keep the original soundtrack audible but below the Khmer narration.
        for (int i = 0; i < sourceFrames24k; i++) {
            double sourcePosition = i * (16000.0 / 24000.0);
            int left = Math.min(source.length - 1, (int) sourcePosition);
            int right = Math.min(source.length - 1, left + 1);
            double fraction = sourcePosition - left;
            float sample = (float) ((source[left] * (1.0 - fraction) + source[right] * fraction) / 32768.0);
            mix[i] = sample * Math.max(0f, Math.min(1f, originalGain));
        }
        for (Clip clip : clips) {
            int start = Math.max(0, clip.startMs * 24);
            for (int i = 0; i < clip.samples.length && start + i < mix.length; i++) {
                mix[start + i] += clip.samples[i] / 32768.0f * Math.max(0f, Math.min(1f, voiceGain));
            }
        }
        writeWav(output24k, mix, 24000);
        return output24k;
    }

    public static final class Clip {
        public final int startMs;
        public final short[] samples;
        public Clip(int start, short[] pcm) { startMs = start; samples = pcm; }
    }

    public static short[] readPcm16Mono(File file, int expectedRate) throws IOException {
        try (RandomAccessFile in = new RandomAccessFile(file, "r")) {
            if (in.length() < 44) throw new IOException("DUB_WAV_TOO_SHORT");
            byte[] header = new byte[44];
            in.readFully(header);
            ByteBuffer h = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN);
            if (header[0] != 'R' || header[1] != 'I' || header[2] != 'F' || header[3] != 'F'
                    || header[8] != 'W' || header[9] != 'A' || header[10] != 'V' || header[11] != 'E'
                    || h.getShort(20) != 1 || h.getShort(22) != 1
                    || h.getInt(24) != expectedRate || h.getShort(34) != 16) {
                throw new IOException("DUB_WAV_FORMAT_UNSUPPORTED");
            }
            long bytes = in.length() - 44;
            if (bytes <= 0 || (bytes & 1) != 0 || bytes / 2 > Integer.MAX_VALUE) {
                throw new IOException("DUB_WAV_DATA_INVALID");
            }
            short[] pcm = new short[(int) (bytes / 2)];
            for (int i = 0; i < pcm.length; i++) pcm[i] = (short) (in.readUnsignedByte() | (in.readUnsignedByte() << 8));
            return pcm;
        }
    }

    private static void writeWav(File file, float[] samples, int rate) throws IOException {
        try (RandomAccessFile out = new RandomAccessFile(file, "rw")) {
            out.setLength(0);
            out.writeBytes("RIFF"); writeInt(out, 36 + samples.length * 2);
            out.writeBytes("WAVEfmt "); writeInt(out, 16);
            writeShort(out, 1); writeShort(out, 1);
            writeInt(out, rate); writeInt(out, rate * 2);
            writeShort(out, 2); writeShort(out, 16);
            out.writeBytes("data"); writeInt(out, samples.length * 2);
            for (float sample : samples) {
                int value = Math.round(Math.max(-1f, Math.min(1f, sample)) * 32767f);
                writeShort(out, value);
            }
        }
    }
    private static void writeInt(RandomAccessFile out, int value) throws IOException {
        out.write(value & 255); out.write((value >>> 8) & 255);
        out.write((value >>> 16) & 255); out.write((value >>> 24) & 255);
    }
    private static void writeShort(RandomAccessFile out, int value) throws IOException {
        out.write(value & 255); out.write((value >>> 8) & 255);
    }
}
