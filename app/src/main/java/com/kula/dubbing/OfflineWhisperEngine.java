package com.kula.dubbing;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * Offline ASR adapter for 16 kHz, mono, PCM16 WAV produced by PcmAudioConverter.
 * Model weights are external files and are not bundled in the APK.
 */
public final class OfflineWhisperEngine {
    private static final int WAV_HEADER_BYTES = 44;
    private static final int MAX_AUDIO_SECONDS_PER_PASS = 300;

    private OfflineWhisperEngine() {}

    public static String transcribeWav(File wavFile, File modelFile, String languageCode)
            throws IOException {
        if (wavFile == null || !wavFile.isFile()) throw new IOException("ASR_WAV_NOT_FOUND");
        if (modelFile == null || !modelFile.isFile() || modelFile.length() < 1024 * 1024) {
            throw new IOException("ASR_MODEL_NOT_FOUND_OR_INVALID");
        }
        if (languageCode == null || languageCode.trim().isEmpty()) {
            throw new IOException("ASR_LANGUAGE_REQUIRED");
        }

        float[] samples = readPcm16MonoWav(wavFile);
        long context = WhisperNative.initModel(modelFile.getAbsolutePath());
        if (context == 0L) throw new IOException("ASR_MODEL_LOAD_FAILED");
        try {
            String result = WhisperNative.transcribe(context, samples, languageCode, threadCount());
            if (result == null || result.startsWith("ERROR:")) {
                throw new IOException(result == null ? "ASR_EMPTY_RESULT" : result);
            }
            return result;
        } finally {
            WhisperNative.releaseModel(context);
        }
    }

    private static float[] readPcm16MonoWav(File file) throws IOException {
        long payloadBytes = file.length() - WAV_HEADER_BYTES;
        if (payloadBytes <= 0 || (payloadBytes & 1) != 0) throw new IOException("ASR_INVALID_WAV_SIZE");
        long sampleCount = payloadBytes / 2;
        if (sampleCount > 16000L * MAX_AUDIO_SECONDS_PER_PASS) {
            throw new IOException("ASR_AUDIO_CHUNKING_REQUIRED");
        }

        byte[] header = new byte[WAV_HEADER_BYTES];
        try (FileInputStream input = new FileInputStream(file)) {
            readFully(input, header, 0, header.length);
            ByteBuffer h = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN);
            if (header[0] != 'R' || header[1] != 'I' || header[2] != 'F' || header[3] != 'F'
                    || header[8] != 'W' || header[9] != 'A' || header[10] != 'V' || header[11] != 'E'
                    || h.getShort(20) != 1 || h.getShort(22) != 1
                    || h.getInt(24) != 16000 || h.getShort(34) != 16) {
                throw new IOException("ASR_UNSUPPORTED_WAV_FORMAT");
            }
            float[] audio = new float[(int) sampleCount];
            byte[] chunk = new byte[32768];
            int index = 0;
            int remaining = (int) payloadBytes;
            while (remaining > 0) {
                int wanted = Math.min(chunk.length, remaining);
                int read = input.read(chunk, 0, wanted);
                if (read < 0) throw new IOException("ASR_TRUNCATED_WAV");
                if ((read & 1) != 0) throw new IOException("ASR_MISALIGNED_PCM16");
                ByteBuffer pcm = ByteBuffer.wrap(chunk, 0, read).order(ByteOrder.LITTLE_ENDIAN);
                while (pcm.remaining() >= 2) audio[index++] = pcm.getShort() / 32768.0f;
                remaining -= read;
            }
            if (index != audio.length) throw new IOException("ASR_SAMPLE_COUNT_MISMATCH");
            return audio;
        }
    }

    private static void readFully(FileInputStream input, byte[] target, int offset, int length)
            throws IOException {
        int total = 0;
        while (total < length) {
            int read = input.read(target, offset + total, length - total);
            if (read < 0) throw new IOException("ASR_TRUNCATED_WAV_HEADER");
            total += read;
        }
    }

    private static int threadCount() {
        return Math.max(1, Math.min(4, Runtime.getRuntime().availableProcessors() - 1));
    }
}
