package com.kula.dubbing;

import android.content.Context;

import com.k2fsa.sherpa.onnx.FastClusteringConfig;
import com.k2fsa.sherpa.onnx.OfflineSpeakerDiarization;
import com.k2fsa.sherpa.onnx.OfflineSpeakerDiarizationConfig;
import com.k2fsa.sherpa.onnx.OfflineSpeakerDiarizationSegment;
import com.k2fsa.sherpa.onnx.OfflineSpeakerSegmentationModelConfig;
import com.k2fsa.sherpa.onnx.OfflineSpeakerSegmentationPyannoteModelConfig;
import com.k2fsa.sherpa.onnx.SpeakerEmbeddingExtractorConfig;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Offline speaker diarization adapter. Models are downloaded once and remain on-device. */
public final class OfflineSpeakerDiarizationEngine {
    private static final String SEGMENTATION_URL =
            "https://huggingface.co/csukuangfj/sherpa-onnx-pyannote-segmentation-3-0/resolve/9403a69/model.int8.onnx";
    private static final String EMBEDDING_URL =
            "https://huggingface.co/csukuangfj/speaker-embedding-models/resolve/3b5eb92/3dspeaker_speech_eres2net_base_sv_zh-cn_3dspeaker_16k.onnx";
    private static final String SEGMENTATION_SHA256 =
            "d582f4b4c6b48205de7e0643c57df0df5615a3c176189be3fc461e9d18827b5d";
    private static final String EMBEDDING_SHA256 =
            "f1ee61be04000b50392a63442e5dd9feaea7e81dddd494d3647cf1c3d88a1498";
    private static final int SAMPLE_RATE = 16000;
    private static final long MAX_AUDIO_MS = 10L * 60L * 1000L;

    private OfflineSpeakerDiarizationEngine() { }

    public interface Progress {
        void update(String stage, int percent);
    }

    public static File[] ensureModels(Context context, Progress progress) throws IOException {
        File directory = new File(context.getNoBackupFilesDir(), "speaker-diarization");
        if (!directory.exists() && !directory.mkdirs()) {
            throw new IOException("DIARIZATION_MODEL_DIRECTORY_FAILED");
        }
        File segmentation = new File(directory, "segmentation.onnx");
        File embedding = new File(directory, "embedding.onnx");
        if (!isPlausible(segmentation, 1L * 1024L * 1024L, 2L * 1024L * 1024L)
                || !SEGMENTATION_SHA256.equals(sha256(segmentation))) {
            download(SEGMENTATION_URL, segmentation, 1L * 1024L * 1024L,
                    2L * 1024L * 1024L, SEGMENTATION_SHA256, progress, "DOWNLOADING_SEGMENTATION");
        }
        if (!isPlausible(embedding, 35L * 1024L * 1024L, 45L * 1024L * 1024L)
                || !EMBEDDING_SHA256.equals(sha256(embedding))) {
            download(EMBEDDING_URL, embedding, 35L * 1024L * 1024L,
                    45L * 1024L * 1024L, EMBEDDING_SHA256, progress,
                    "DOWNLOADING_SPEAKER_EMBEDDING");
        }
        return new File[]{segmentation, embedding};
    }

    /** Runs segmentation, speaker embedding extraction and clustering on 16 kHz mono PCM. */
    public static List<SpeakerTurn> diarizeWav(File wavFile, File segmentationModel,
                                               File embeddingModel) throws IOException {
        long duration = WavTimelineMixer.durationMs(wavFile, SAMPLE_RATE);
        if (duration > MAX_AUDIO_MS) throw new IOException("DIARIZATION_AUDIO_EXCEEDS_10_MINUTES");
        if (!isPlausible(segmentationModel, 1L * 1024L * 1024L, 2L * 1024L * 1024L)
                || !SEGMENTATION_SHA256.equals(sha256(segmentationModel))
                || !isPlausible(embeddingModel, 35L * 1024L * 1024L, 45L * 1024L * 1024L)
                || !EMBEDDING_SHA256.equals(sha256(embeddingModel))) {
            throw new IOException("DIARIZATION_MODELS_NOT_READY");
        }

        long sampleCount = (wavFile.length() - 44L) / 2L;
        long sampleBytes = sampleCount * Float.BYTES;
        Runtime runtime = Runtime.getRuntime();
        if (sampleCount <= 0 || sampleCount > Integer.MAX_VALUE
                || sampleBytes > runtime.maxMemory() / 3L) {
            throw new IOException("DIARIZATION_AUDIO_MEMORY_LIMIT");
        }
        // Read directly into one float array; avoid keeping a second full-size short[] copy.
        float[] samples = new float[(int) sampleCount];
        try (java.io.RandomAccessFile input = new java.io.RandomAccessFile(wavFile, "r")) {
            input.seek(44L);
            for (int i = 0; i < samples.length; i++) {
                int low = input.read();
                int high = input.read();
                if (low < 0 || high < 0) throw new IOException("DUB_WAV_DATA_TRUNCATED");
                short value = (short) (low | (high << 8));
                samples[i] = value / 32768.0f;
            }
        }

        OfflineSpeakerDiarizationConfig config = new OfflineSpeakerDiarizationConfig(
                new OfflineSpeakerSegmentationModelConfig(
                        new OfflineSpeakerSegmentationPyannoteModelConfig(
                                segmentationModel.getAbsolutePath()),
                        Math.max(1, Math.min(2, Runtime.getRuntime().availableProcessors() - 1)),
                        false, "cpu"),
                new SpeakerEmbeddingExtractorConfig(
                        embeddingModel.getAbsolutePath(),
                        Math.max(1, Math.min(2, Runtime.getRuntime().availableProcessors() - 1)),
                        false, "cpu"),
                new FastClusteringConfig(-1, 0.5f),
                0.2f, 0.5f);

        OfflineSpeakerDiarization diarizer = null;
        try {
            diarizer = new OfflineSpeakerDiarization(null, config);
            OfflineSpeakerDiarizationSegment[] raw = diarizer.process(samples);
            List<SpeakerTurn> turns = new ArrayList<>();
            if (raw != null) {
                for (OfflineSpeakerDiarizationSegment segment : raw) {
                    if (segment == null || segment.getEnd() <= segment.getStart()) continue;
                    long start = Math.max(0L, Math.round(segment.getStart() * 1000.0));
                    long end = Math.min(duration, Math.round(segment.getEnd() * 1000.0));
                    if (end > start) turns.add(new SpeakerTurn(start, end,
                            Math.max(0, segment.getSpeaker()), -2.0f));
                }
            }
            return turns;
        } catch (RuntimeException error) {
            throw new IOException("DIARIZATION_INFERENCE_FAILED", error);
        } finally {
            if (diarizer != null) diarizer.release();
        }
    }

    /**
     * Applies detected speaker turns to timestamped ASR text by maximum time overlap.
     * This maps the first three distinct clusters to A/B/C; additional clusters are
     * merged into C because the current voice picker exposes three independent voices.
     */
    static String applyToTranscript(String transcript, List<SpeakerTurn> turns) {
        List<TimestampedTranscriptParser.Segment> segments =
                TimestampedTranscriptParser.parse(transcript);
        if (segments.isEmpty() || turns == null || turns.isEmpty()) return transcript;

        Map<Integer, String> labels = new LinkedHashMap<>();
        StringBuilder result = new StringBuilder();
        for (TimestampedTranscriptParser.Segment segment : segments) {
            SpeakerTurn best = null;
            long bestOverlap = 0L;
            for (SpeakerTurn turn : turns) {
                long overlap = Math.max(0L,
                        Math.min((long) segment.endMs, turn.endMs)
                                - Math.max((long) segment.startMs, turn.startMs));
                if (overlap > bestOverlap) {
                    bestOverlap = overlap;
                    best = turn;
                }
            }
            String label = segment.speakerId;
            if (best != null) {
                if (!labels.containsKey(best.speakerIndex)) {
                    String next = labels.size() == 0 ? "A" : labels.size() == 1 ? "B" : "C";
                    labels.put(best.speakerIndex, next);
                }
                label = labels.get(best.speakerIndex);
            }
            result.append('[').append(segment.startMs).append('-').append(segment.endMs)
                    .append("] [speaker=").append(label).append("] ")
                    .append(segment.text).append('\n');
        }
        return result.toString();
    }

    private static boolean isPlausible(File file, long min, long max) {
        return file != null && file.isFile() && file.length() >= min && file.length() <= max;
    }

    private static void download(String url, File destination, long minBytes, long maxBytes,
                                 String expectedSha256, Progress progress, String stage)
            throws IOException {
        File partial = new File(destination.getParentFile(), destination.getName() + ".download");
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(url).openConnection();
            connection.setInstanceFollowRedirects(true);
            connection.setConnectTimeout(20000);
            connection.setReadTimeout(90000);
            connection.setRequestProperty("User-Agent", "Kula-Dubbing-Android");
            int code = connection.getResponseCode();
            if (code < 200 || code >= 300) throw new IOException("DIARIZATION_MODEL_HTTP_" + code);
            long contentLength = connection.getContentLengthLong();
            if (contentLength > 0 && (contentLength < minBytes || contentLength > maxBytes)) {
                throw new IOException("DIARIZATION_MODEL_SIZE_INVALID");
            }
            long written = 0L;
            byte[] buffer = new byte[64 * 1024];
            try (InputStream input = new BufferedInputStream(connection.getInputStream());
                 FileOutputStream output = new FileOutputStream(partial)) {
                int count;
                while ((count = input.read(buffer)) != -1) {
                    written += count;
                    if (written > maxBytes) throw new IOException("DIARIZATION_MODEL_TOO_LARGE");
                    output.write(buffer, 0, count);
                    if (progress != null && contentLength > 0) {
                        progress.update(stage, (int) Math.min(99, written * 100L / contentLength));
                    }
                }
                output.getFD().sync();
            }
            if (written < minBytes || written > maxBytes) {
                throw new IOException("DIARIZATION_MODEL_DOWNLOAD_INCOMPLETE");
            }
            if (expectedSha256 != null && !expectedSha256.equals(sha256(partial))) {
                throw new IOException("DIARIZATION_MODEL_CHECKSUM_MISMATCH");
            }
            if (destination.exists() && !destination.delete()) {
                throw new IOException("DIARIZATION_MODEL_REPLACE_FAILED");
            }
            if (!partial.renameTo(destination)) throw new IOException("DIARIZATION_MODEL_SAVE_FAILED");
            if (progress != null) progress.update(stage, 100);
        } finally {
            if (connection != null) connection.disconnect();
            if (partial.exists()) partial.delete();
        }
    }

    private static String sha256(File file) throws IOException {
        if (file == null || !file.isFile()) return "";
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (InputStream input = new BufferedInputStream(new java.io.FileInputStream(file))) {
                byte[] buffer = new byte[64 * 1024];
                int count;
                while ((count = input.read(buffer)) != -1) digest.update(buffer, 0, count);
            }
            StringBuilder hex = new StringBuilder();
            for (byte value : digest.digest()) hex.append(String.format(Locale.US, "%02x", value & 0xff));
            return hex.toString();
        } catch (java.security.NoSuchAlgorithmException error) {
            throw new IOException("DIARIZATION_CHECKSUM_UNAVAILABLE", error);
        }
    }

    static final class SpeakerTurn {
        final long startMs;
        final long endMs;
        final int speakerIndex;
        final float confidence;

        SpeakerTurn(long start, long end, int speaker, float score) {
            startMs = start;
            endMs = end;
            speakerIndex = speaker;
            confidence = score;
        }
    }
}
