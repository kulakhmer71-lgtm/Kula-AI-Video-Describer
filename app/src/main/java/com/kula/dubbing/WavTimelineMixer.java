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
        if (clips == null || output24k == null) throw new IOException("DUB_MIX_INPUT_INVALID");
        final long sourceFrames;
        try (RandomAccessFile source = new RandomAccessFile(source16k, "r")) {
            if (source.length() < 44) throw new IOException("DUB_WAV_TOO_SHORT");
            byte[] header = new byte[44];
            source.readFully(header);
            ByteBuffer h = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN);
            long payload = source.length() - 44;
            if (header[0] != 'R' || header[1] != 'I' || header[2] != 'F' || header[3] != 'F'
                    || header[8] != 'W' || header[9] != 'A' || header[10] != 'V' || header[11] != 'E'
                    || h.getShort(20) != 1 || h.getShort(22) != 1 || h.getInt(24) != 16000
                    || h.getShort(34) != 16 || payload <= 0 || (payload & 1) != 0
                    || h.getInt(40) != payload) {
                throw new IOException("DUB_WAV_FORMAT_UNSUPPORTED");
            }
            sourceFrames = payload / 2L;
        }
        long sourceFrames24k = (sourceFrames * 3L + 1L) / 2L;
        long totalFrames = sourceFrames24k;
        for (Clip clip : clips) {
            if (clip == null || clip.samples == null || clip.samples.length == 0) continue;
            long clipStart = (long) clip.startMs * 24L;
            long clipLength = Math.min((long) clip.samples.length, clip.durationFrames);
            totalFrames = Math.max(totalFrames, clipStart + clipLength);
        }
        if (totalFrames <= 0 || totalFrames > 24_000L * 60L * 10L) {
            throw new IOException("DUB_OUTPUT_DURATION_INVALID");
        }

        final float bgGain = Math.max(0f, Math.min(1f, originalGain));
        final float fgGain = Math.max(0f, Math.min(1f, voiceGain));
        final int chunkFrames = 4096;
        float[] mix = new float[chunkFrames];
        try (RandomAccessFile source = new RandomAccessFile(source16k, "r");
             RandomAccessFile output = new RandomAccessFile(output24k, "rw")) {
            output.setLength(0);
            writeWavHeader(output, (int) totalFrames * 2, 24000);
            for (long chunkStart = 0; chunkStart < totalFrames; chunkStart += chunkFrames) {
                int count = (int) Math.min(chunkFrames, totalFrames - chunkStart);
                java.util.Arrays.fill(mix, 0, count, 0f);

                long firstSource = chunkStart * 2L / 3L;
                long lastSource = (chunkStart + count - 1L) * 2L / 3L;
                long readEnd = Math.min(sourceFrames, lastSource + 2L);
                int sourceCount = (int) Math.max(0L, readEnd - firstSource);
                short[] sourceBlock = new short[sourceCount];
                if (sourceCount > 0) {
                    source.seek(44L + firstSource * 2L);
                    for (int i = 0; i < sourceCount; i++) {
                        sourceBlock[i] = (short) (source.readUnsignedByte()
                                | (source.readUnsignedByte() << 8));
                    }
                }

                for (int i = 0; i < count; i++) {
                    long outputFrame = chunkStart + i;
                    double sourcePosition = outputFrame * (2.0 / 3.0);
                    int left = (int) Math.floor(sourcePosition);
                    int right = Math.min((int) sourceFrames - 1, left + 1);
                    if (left >= 0 && left < sourceFrames && sourceCount > 0) {
                        int localLeft = (int) (left - firstSource);
                        int localRight = (int) (right - firstSource);
                        double fraction = sourcePosition - left;
                        float sample = (float) ((sourceBlock[localLeft] * (1.0 - fraction)
                                + sourceBlock[localRight] * fraction) / 32768.0);
                        mix[i] = sample * bgGain;
                    }
                }

                long chunkEnd = chunkStart + count;
                for (Clip clip : clips) {
                    if (clip == null || clip.samples == null || clip.samples.length == 0) continue;
                    long clipStart = (long) clip.startMs * 24L;
                    long clipEnd = clipStart + Math.min((long) clip.samples.length, clip.durationFrames);
                    long overlapStart = Math.max(chunkStart, clipStart);
                    long overlapEnd = Math.min(chunkEnd, clipEnd);
                    for (long frame = overlapStart; frame < overlapEnd; frame++) {
                        int outIndex = (int) (frame - chunkStart);
                        int clipIndex = (int) (frame - clipStart);
                        mix[outIndex] += clip.samples[clipIndex] / 32768.0f * fgGain;
                    }
                }
                for (int i = 0; i < count; i++) {
                    int value = Math.round(Math.max(-1f, Math.min(1f, mix[i])) * 32767f);
                    writeShort(output, value);
                }
            }
            output.seek(0);
            writeWavHeader(output, (int) totalFrames * 2, 24000);
        }
        return output24k;
    }

    private static void writeWavHeader(RandomAccessFile out, int dataBytes, int rate)
            throws IOException {
        out.writeBytes("RIFF"); writeInt(out, 36 + dataBytes);
        out.writeBytes("WAVEfmt "); writeInt(out, 16);
        writeShort(out, 1); writeShort(out, 1);
        writeInt(out, rate); writeInt(out, rate * 2);
        writeShort(out, 2); writeShort(out, 16);
        out.writeBytes("data"); writeInt(out, dataBytes);
    }

    public static final class Clip {
        public final int startMs;
        public final int durationFrames;
        public final short[] samples;

        public Clip(int start, int durationMs, short[] pcm) {
            startMs = Math.max(0, start);
            durationFrames = Math.max(1, durationMs * 24);
            samples = pcm;
        }
    }

    /**
     * Fits synthesized PCM to a transcript window using WSOLA-style overlap/add.
     * Unlike sample-rate resampling, this keeps local waveform cycles near their
     * original spacing and therefore better preserves voice pitch.
     */
    public static short[] fitToDuration(short[] input, int targetFrames) throws IOException {
        if (input == null || input.length == 0 || targetFrames <= 0) {
            throw new IOException("DUB_SEGMENT_AUDIO_INVALID");
        }
        double ratio = targetFrames / (double) input.length;
        if (ratio < 0.60 || ratio > 1.67) {
            throw new IOException("DUB_SEGMENT_DURATION_MISMATCH");
        }
        if (input.length == targetFrames) return input;

        final int window = 960;       // 40 ms at 24 kHz
        final int overlap = window / 2;
        final int synthesisHop = window - overlap;
        final int search = 120;       // +/- 5 ms correlation search
        if (input.length < window + overlap || targetFrames < window) {
            return linearFit(input, targetFrames);
        }

        short[] output = new short[targetFrames];
        int first = Math.min(window, targetFrames);
        System.arraycopy(input, 0, output, 0, first);
        double analysisHop = synthesisHop / ratio;

        for (int frame = 1, outPos = synthesisHop; outPos < targetFrames;
             frame++, outPos += synthesisHop) {
            int maxInput = input.length - window;
            int expected = (int) Math.round(frame * analysisHop);
            expected = Math.max(0, Math.min(maxInput, expected));
            int low = Math.max(0, expected - search);
            int high = Math.min(maxInput, expected + search);
            int best = expected;
            double bestScore = -Double.MAX_VALUE;
            int compare = Math.min(overlap, targetFrames - outPos);
            for (int candidate = low; candidate <= high; candidate += 4) {
                double dot = 0.0, aEnergy = 1.0, bEnergy = 1.0;
                for (int j = 0; j < compare; j += 4) {
                    double a = output[outPos + j];
                    double b = input[candidate + j];
                    dot += a * b;
                    aEnergy += a * a;
                    bEnergy += b * b;
                }
                double score = dot / Math.sqrt(aEnergy * bEnergy);
                if (score > bestScore) {
                    bestScore = score;
                    best = candidate;
                }
            }

            int blend = Math.min(overlap, targetFrames - outPos);
            for (int j = 0; j < blend; j++) {
                double fade = (j + 1.0) / (blend + 1.0);
                double mixed = output[outPos + j] * (1.0 - fade) + input[best + j] * fade;
                output[outPos + j] = (short) Math.round(mixed);
            }
            int copyStart = outPos + overlap;
            int sourceStart = best + overlap;
            int copyCount = Math.min(window - overlap, targetFrames - copyStart);
            if (copyCount > 0) {
                System.arraycopy(input, sourceStart, output, copyStart, copyCount);
            }
        }
        return output;
    }

    private static short[] linearFit(short[] input, int targetFrames) {
        short[] output = new short[targetFrames];
        double step = input.length / (double) targetFrames;
        for (int i = 0; i < targetFrames; i++) {
            double position = i * step;
            int left = Math.min(input.length - 1, (int) position);
            int right = Math.min(input.length - 1, left + 1);
            double fraction = position - left;
            output[i] = (short) Math.round(input[left] * (1.0 - fraction) + input[right] * fraction);
        }
        return output;
    }

    /** Reads and validates duration without loading the complete PCM payload into memory. */
    public static long durationMs(File file, int expectedRate) throws IOException {
        if (file == null || !file.isFile()) throw new IOException("DUB_SOURCE_WAV_NOT_FOUND");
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
            long payloadBytes = in.length() - 44;
            if (payloadBytes <= 0 || (payloadBytes & 1) != 0 || h.getInt(40) != payloadBytes) {
                throw new IOException("DUB_WAV_DATA_INVALID");
            }
            return (payloadBytes / 2L) * 1000L / expectedRate;
        }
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
