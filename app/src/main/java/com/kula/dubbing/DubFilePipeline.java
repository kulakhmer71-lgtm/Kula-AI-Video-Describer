package com.kula.dubbing;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Segment-preserving file dubbing: translate each ASR timestamp, synthesize Khmer, then mix. */
public final class DubFilePipeline {
    public interface Progress {
        void update(int current, int total, String stage);
        default void onTranslated(String source, String khmer) {}
    }
    private static final Pattern SEGMENT = Pattern.compile("^\\s*\\[(\\d+)\\s*-\\s*(\\d+)\\]\\s*(.+?)\\s*$");

    private DubFilePipeline() {}

    public static File create(File originalPcm16k, String transcript, String sourceLanguage,
                              File output, String voiceName, double speakingRate, float originalGain, float voiceGain, Progress progress) throws Exception {
        List<Segment> segments = parse(transcript);
        if (segments.isEmpty()) throw new Exception("DUB_NO_TIMESTAMPED_SEGMENTS");
        CloudDubbingClient cloud = new CloudDubbingClient();
        if (!cloud.isConfigured()) throw new Exception("CLOUD_BACKEND_NOT_CONFIGURED");
        List<WavTimelineMixer.Clip> clips = new ArrayList<>();
        int total = segments.size();
        for (int i = 0; i < total; i++) {
            Segment segment = segments.get(i);
            if (progress != null) progress.update(i + 1, total, "TRANSLATING");
            String khmer = cloud.translate(segment.text, sourceLanguage);
            if (progress != null) progress.onTranslated(segment.text, khmer);
            if (progress != null) progress.update(i + 1, total, "SYNTHESIZING");
            byte[] wav = cloud.synthesizeKhmer(khmer, voiceName, 
                    "Speak naturally in Khmer. Match the emotional tone of the source without adding words.", speakingRate);
            File clipFile = File.createTempFile("kula_tts_", ".wav", output.getParentFile());
            try {
                try (FileOutputStream stream = new FileOutputStream(clipFile)) { stream.write(wav); }
                short[] pcm = WavTimelineMixer.readPcm16Mono(clipFile, 24000);
                clips.add(new WavTimelineMixer.Clip(segment.startMs, pcm));
            } finally {
                clipFile.delete();
            }
        }
        if (progress != null) progress.update(total, total, "MIXING");
        return WavTimelineMixer.mix(originalPcm16k, clips, output, originalGain, voiceGain);
    }

    private static List<Segment> parse(String transcript) {
        List<Segment> result = new ArrayList<>();
        if (transcript == null) return result;
        for (String line : transcript.split("\\r?\\n")) {
            Matcher matcher = SEGMENT.matcher(line);
            if (!matcher.matches()) continue;
            try {
                int start = Integer.parseInt(matcher.group(1));
                int end = Integer.parseInt(matcher.group(2));
                String text = matcher.group(3).trim();
                if (end > start && !text.isEmpty()) result.add(new Segment(start, end, text));
            } catch (NumberFormatException ignored) {}
        }
        return result;
    }

    private static final class Segment {
        final int startMs, endMs;
        final String text;
        Segment(int start, int end, String value) { startMs = start; endMs = end; text = value; }
    }
}
