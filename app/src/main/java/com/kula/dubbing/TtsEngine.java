package com.kula.dubbing;

/**
 * Speech synthesis boundary for dubbing.
 *
 * Implementations must return a complete WAV file containing Khmer speech.
 * Network-backed implementations must be called only from a worker thread.
 */
public interface TtsEngine {
    byte[] synthesizeKhmer(String text, String voiceName, String style,
                           double speakingRate) throws Exception;
}
