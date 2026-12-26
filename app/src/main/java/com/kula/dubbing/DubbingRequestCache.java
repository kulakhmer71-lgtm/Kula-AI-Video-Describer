package com.kula.dubbing;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Per-job memoization for identical Gemini translation and TTS requests.
 * Audio is held only in memory, with strict limits; nothing is persisted.
 */
final class DubbingRequestCache {
    private static final int MAX_TRANSLATIONS = 512;
    private static final int MAX_AUDIO_BYTES = 8 * 1024 * 1024;
    private static final int MAX_SINGLE_AUDIO_BYTES = 2 * 1024 * 1024;

    private final Map<String, String> translations = new LinkedHashMap<>();
    private final Map<String, byte[]> speech = new LinkedHashMap<>();
    private int audioBytes;

    String getTranslation(String text, String sourceLanguage) {
        return translations.get(key(sourceLanguage, text));
    }

    void putTranslation(String text, String sourceLanguage, String translated) {
        if (text == null || translated == null || translated.trim().isEmpty()) return;
        if (translations.size() >= MAX_TRANSLATIONS) {
            String oldest = translations.keySet().iterator().next();
            translations.remove(oldest);
        }
        translations.put(key(sourceLanguage, text), translated);
    }

    byte[] getSpeech(String text, String voice, String style, double rate) {
        byte[] value = speech.get(key(text, voice, style, Double.toString(rate)));
        return value == null ? null : value.clone();
    }

    void putSpeech(String text, String voice, String style, double rate, byte[] wav) {
        if (text == null || voice == null || style == null || wav == null
                || wav.length == 0 || wav.length > MAX_SINGLE_AUDIO_BYTES
                || wav.length > MAX_AUDIO_BYTES) return;
        String cacheKey = key(text, voice, style, Double.toString(rate));
        byte[] previous = speech.remove(cacheKey);
        if (previous != null) audioBytes -= previous.length;
        while (audioBytes + wav.length > MAX_AUDIO_BYTES && !speech.isEmpty()) {
            String oldest = speech.keySet().iterator().next();
            byte[] removed = speech.remove(oldest);
            audioBytes -= removed.length;
        }
        speech.put(cacheKey, wav.clone());
        audioBytes += wav.length;
    }

    int cachedTranslationCount() { return translations.size(); }
    int cachedSpeechCount() { return speech.size(); }
    int cachedAudioBytes() { return audioBytes; }

    private static String key(String... values) {
        StringBuilder result = new StringBuilder();
        for (String value : values) {
            String item = value == null ? "" : value;
            result.append(item.length()).append(':').append(item).append('|');
        }
        return result.toString();
    }
}
