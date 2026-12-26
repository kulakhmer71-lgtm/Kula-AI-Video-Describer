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
    private static final Pattern SEGMENT = Pattern.compile("^\\s*\\[(\\d+)\\s*-\\s*(\\d+)\\]\\s*(?:\\[speaker=([ABC])\\]\\s*)?(.+?)\\s*$");

    private DubFilePipeline() {}

    /** Translates with Kula's Gemini adapter, synthesizes with the injected preferred TTS engine, then mixes timestamped clips. */
    static File create(File originalPcm16k, String transcript, String sourceLanguage,
                       File output, String[] speakerVoices, double speakingRate,
                       float originalGain, float voiceGain, CloudDubbingClient translator,
                       TtsEngine ttsEngine, Progress progress) throws Exception {
        List<Segment> segments = parse(transcript);
        if (segments.isEmpty()) throw new Exception("DUB_NO_TIMESTAMPED_SEGMENTS");
        if (translator == null || !translator.isConfigured()) {
            throw new Exception("CLOUD_BACKEND_NOT_CONFIGURED");
        }
        if (ttsEngine == null) throw new Exception("TTS_ENGINE_NOT_AVAILABLE");

        // Preflight the complete job before the first billable Gemini request.
        // The mixer currently supports up to ten minutes of 16 kHz mono source audio.
        long sourceDurationMs = WavTimelineMixer.durationMs(originalPcm16k, 16000);
        if (sourceDurationMs > 10L * 60L * 1000L) {
            throw new Exception("DUB_SOURCE_EXCEEDS_10_MINUTES");
        }
        if (!Double.isFinite(speakingRate) || speakingRate < 0.5 || speakingRate > 2.0) {
            throw new Exception("DUB_SPEAKING_RATE_OUT_OF_RANGE");
        }
        for (Segment segment : segments) {
            if (segment.endMs > sourceDurationMs + 250L) {
                throw new Exception("DUB_SEGMENT_OUTSIDE_SOURCE_AUDIO");
            }
            if (segment.text.length() > 8000) {
                throw new Exception("DUB_SEGMENT_TEXT_TOO_LONG_FOR_TTS");
            }
            String voice = selectedVoice(speakerVoices, segment.speakerId);
            if (voice.isEmpty()) throw new Exception("DUB_SPEAKER_VOICE_MISSING");
        }

        List<WavTimelineMixer.Clip> clips = new ArrayList<>();
        // Identical transcript lines and identical Khmer speech requests are
        // synthesized once per job, avoiding duplicate billable Gemini calls.
        DubbingRequestCache requestCache = new DubbingRequestCache();
        final String speechStyle =
                "Speak naturally in Khmer. Match the emotional tone of the source without adding words.";
        int total = segments.size();
        for (int i = 0; i < total; i++) {
            Segment segment = segments.get(i);
            if (progress != null) progress.update(i + 1, total, "TRANSLATING");
            String khmer = requestCache.getTranslation(segment.text, sourceLanguage);
            if (khmer == null) {
                khmer = translator.translate(segment.text, sourceLanguage);
                requestCache.putTranslation(segment.text, sourceLanguage, khmer);
            }
            if (progress != null) progress.onTranslated(segment.text, khmer);
            if (progress != null) progress.update(i + 1, total, "SYNTHESIZING");
            String voiceName = selectedVoice(speakerVoices, segment.speakerId);
            byte[] wav = requestCache.getSpeech(khmer, voiceName, speechStyle, speakingRate);
            if (wav == null) {
                wav = ttsEngine.synthesizeKhmer(khmer, voiceName, speechStyle, speakingRate);
                requestCache.putSpeech(khmer, voiceName, speechStyle, speakingRate, wav);
            }
            File clipFile = File.createTempFile("kula_tts_", ".wav", output.getParentFile());
            try {
                try (FileOutputStream stream = new FileOutputStream(clipFile)) { stream.write(wav); }
                short[] pcm = WavTimelineMixer.readPcm16Mono(clipFile, 24000);
                int targetFrames = Math.max(1, (segment.endMs - segment.startMs) * 24);
                short[] fitted = WavTimelineMixer.fitToDuration(pcm, targetFrames);
                clips.add(new WavTimelineMixer.Clip(segment.startMs,
                        segment.endMs - segment.startMs, fitted));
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
                String speaker = matcher.group(3) == null ? "A" : matcher.group(3);
                String text = matcher.group(4).trim();
                if (end > start && !text.isEmpty()) result.add(new Segment(start, end, speaker, text));
            } catch (NumberFormatException ignored) {}
        }
        return result;
    }

    private static String selectedVoice(String[] speakerVoices, String speakerId) {
        if (speakerVoices == null || speakerVoices.length == 0) return "Kore";
        int index = speakerIndex(speakerId);
        String selected = index < speakerVoices.length ? speakerVoices[index] : speakerVoices[0];
        if (selected == null || selected.trim().isEmpty()) selected = speakerVoices[0];
        return selected == null ? "" : selected.trim();
    }

    private static int speakerIndex(String speakerId) {
        if ("B".equals(speakerId)) return 1;
        if ("C".equals(speakerId)) return 2;
        return 0;
    }

    private static final class Segment {
        final int startMs, endMs;
        final String speakerId, text;
        Segment(int start, int end, String speaker, String value) {
            startMs = start; endMs = end; speakerId = speaker; text = value;
        }
    }
}
