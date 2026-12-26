package com.kula.dubbing;

/**
 * Khmer speech synthesis boundary. The reference APK was observed using
 * Android TextToSpeech/system voice discovery; implementations must return
 * a complete WAV file. Do not substitute an unverified cloud TTS model.
 */
public interface TtsEngine extends AutoCloseable {
    byte[] synthesizeKhmer(String text, String voiceName, String style,
                           double speakingRate) throws Exception;

    @Override
    default void close() {}
}
