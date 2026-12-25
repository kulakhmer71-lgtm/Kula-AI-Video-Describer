package com.kula.dubbing;

/** JNI bridge to the pinned whisper.cpp CPU runtime. */
final class WhisperNative {
    static {
        System.loadLibrary("kula_whisper");
    }

    private WhisperNative() {}

    static native long initModel(String modelPath);
    static native String transcribe(long context, float[] audio, String language, int threads);
    static native void releaseModel(long context);
}
