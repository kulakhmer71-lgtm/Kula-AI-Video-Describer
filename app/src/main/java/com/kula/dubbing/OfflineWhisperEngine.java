package com.kula.dubbing;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Offline ASR adapter for 16 kHz mono PCM16 WAV.
 * Processes bounded windows with overlap so long recordings do not require a
 * single large float[] allocation and do not hit the former five-minute limit.
 */
public final class OfflineWhisperEngine {
    private static final int WAV_HEADER_BYTES = 44;
    private static final int SAMPLE_RATE = 16000;
    private static final int CHUNK_SECONDS = 30;
    private static final int OVERLAP_SECONDS = 2;
    private static final Pattern SEGMENT =
            Pattern.compile("^\\s*\\[(\\d+)\\s*-\\s*(\\d+)\\]\\s*(.+?)\\s*$");

    private OfflineWhisperEngine() {}

    public static String transcribeWav(File wavFile, File modelFile, String languageCode)
            throws IOException {
        return transcribeWavWithDetection(wavFile, modelFile, languageCode).transcript;
    }

    public static TranscriptionResult transcribeWavWithDetection(
            File wavFile, File modelFile, String languageCode) throws IOException {
        if (wavFile == null || !wavFile.isFile()) throw new IOException("ASR_WAV_NOT_FOUND");
        if (modelFile == null || !modelFile.isFile() || modelFile.length() < 1024 * 1024) {
            throw new IOException("ASR_MODEL_NOT_FOUND_OR_INVALID");
        }
        if (languageCode == null || languageCode.trim().isEmpty()) {
            throw new IOException("ASR_LANGUAGE_REQUIRED");
        }

        long sampleCount = validateWav(wavFile);
        long context = WhisperNative.initModel(modelFile.getAbsolutePath());
        if (context == 0L) throw new IOException("ASR_MODEL_LOAD_FAILED");
        try (RandomAccessFile input = new RandomAccessFile(wavFile, "r")) {
            StringBuilder transcript = new StringBuilder();
            Map<String, Integer> languageVotes = new HashMap<>();
            final long coreSamples = (long) CHUNK_SECONDS * SAMPLE_RATE;
            final long overlapSamples = (long) OVERLAP_SECONDS * SAMPLE_RATE;
            long coreStart = 0;
            while (coreStart < sampleCount) {
                long coreEnd = Math.min(sampleCount, coreStart + coreSamples);
                long windowStart = Math.max(0, coreStart - overlapSamples);
                long windowEnd = Math.min(sampleCount, coreEnd + overlapSamples);
                float[] samples = readSamples(input, windowStart, windowEnd - windowStart);
                String result = WhisperNative.transcribe(
                        context, samples, languageCode, threadCount());
                if (result == null || result.startsWith("ERROR:")) {
                    throw new IOException(result == null ? "ASR_EMPTY_RESULT" : result);
                }
                if (result.startsWith("LANG:")) {
                    int newline = result.indexOf('\n');
                    String detected = (newline < 0 ? result.substring(5)
                            : result.substring(5, newline)).trim();
                    if (!detected.isEmpty() && !"unknown".equalsIgnoreCase(detected)) {
                        languageVotes.put(detected, languageVotes.getOrDefault(detected, 0) + 1);
                    }
                    result = newline < 0 ? "" : result.substring(newline + 1);
                }
                appendCoreSegments(transcript, result, windowStart, coreStart, coreEnd);
                coreStart = coreEnd;
            }
            String detectedLanguage = null;
            int bestVotes = 0;
            for (Map.Entry<String, Integer> vote : languageVotes.entrySet()) {
                if (vote.getValue() > bestVotes) {
                    detectedLanguage = vote.getKey();
                    bestVotes = vote.getValue();
                }
            }
            return new TranscriptionResult(transcript.toString(), detectedLanguage);
        } finally {
            WhisperNative.releaseModel(context);
        }
    }

    private static long validateWav(File file) throws IOException {
        long payloadBytes = file.length() - WAV_HEADER_BYTES;
        if (payloadBytes <= 0 || (payloadBytes & 1) != 0) {
            throw new IOException("ASR_INVALID_WAV_SIZE");
        }
        byte[] header = new byte[WAV_HEADER_BYTES];
        try (RandomAccessFile input = new RandomAccessFile(file, "r")) {
            input.readFully(header);
        }
        ByteBuffer h = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN);
        if (header[0] != 'R' || header[1] != 'I' || header[2] != 'F' || header[3] != 'F'
                || header[8] != 'W' || header[9] != 'A' || header[10] != 'V' || header[11] != 'E'
                || h.getShort(20) != 1 || h.getShort(22) != 1
                || h.getInt(24) != SAMPLE_RATE || h.getShort(34) != 16
                || h.getInt(40) != payloadBytes) {
            throw new IOException("ASR_UNSUPPORTED_WAV_FORMAT");
        }
        return payloadBytes / 2;
    }

    private static float[] readSamples(RandomAccessFile input, long startSample, long count)
            throws IOException {
        if (count <= 0 || count > Integer.MAX_VALUE) throw new IOException("ASR_INVALID_CHUNK_SIZE");
        float[] samples = new float[(int) count];
        byte[] bytes = new byte[32768];
        input.seek(WAV_HEADER_BYTES + startSample * 2);
        int index = 0;
        int remaining = (int) count;
        while (remaining > 0) {
            int wanted = Math.min(bytes.length, remaining * 2);
            input.readFully(bytes, 0, wanted);
            ByteBuffer pcm = ByteBuffer.wrap(bytes, 0, wanted).order(ByteOrder.LITTLE_ENDIAN);
            while (pcm.remaining() >= 2) samples[index++] = pcm.getShort() / 32768.0f;
            remaining -= wanted / 2;
        }
        if (index != samples.length) throw new IOException("ASR_SAMPLE_COUNT_MISMATCH");
        return samples;
    }

    private static void appendCoreSegments(StringBuilder output, String chunkResult,
                                           long windowStartSamples, long coreStartSamples,
                                           long coreEndSamples) throws IOException {
        long windowStartMs = windowStartSamples * 1000L / SAMPLE_RATE;
        long coreStartMs = coreStartSamples * 1000L / SAMPLE_RATE;
        long coreEndMs = coreEndSamples * 1000L / SAMPLE_RATE;
        for (String line : chunkResult.split("\\r?\\n")) {
            Matcher matcher = SEGMENT.matcher(line);
            if (!matcher.matches()) continue;
            try {
                long localStart = Long.parseLong(matcher.group(1));
                long localEnd = Long.parseLong(matcher.group(2));
                if (localEnd <= localStart) continue;
                long absoluteStart = windowStartMs + localStart;
                long absoluteEnd = windowStartMs + localEnd;
                long midpoint = absoluteStart + (absoluteEnd - absoluteStart) / 2;
                // Each overlapping segment is emitted by exactly one core window.
                if (midpoint < coreStartMs || midpoint >= coreEndMs) continue;
                output.append('[').append(absoluteStart).append('-').append(absoluteEnd)
                        .append("] ").append(matcher.group(3).trim()).append('\n');
            } catch (NumberFormatException ignored) {
                // Ignore malformed individual segment metadata, not the whole recording.
            }
        }
    }

    public static final class TranscriptionResult {
        public final String transcript;
        public final String detectedLanguageCode;

        TranscriptionResult(String transcript, String detectedLanguageCode) {
            this.transcript = transcript;
            this.detectedLanguageCode = detectedLanguageCode;
        }
    }

    private static int threadCount() {
        return Math.max(1, Math.min(4, Runtime.getRuntime().availableProcessors() - 1));
    }
}
