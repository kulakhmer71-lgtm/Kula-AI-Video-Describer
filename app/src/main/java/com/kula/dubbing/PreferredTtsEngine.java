package com.kula.dubbing;

/**
 * Keeps the reference-compatible Firebase proxyTTS route primary.
 * Android system Khmer TTS is used only as a fallback when a local Khmer
 * voice is installed and the cloud route is unavailable or fails.
 */
public final class PreferredTtsEngine implements TtsEngine {
    private final CloudDubbingClient cloud;
    private final AndroidSystemTtsEngine local;

    public PreferredTtsEngine(CloudDubbingClient cloud, AndroidSystemTtsEngine local) {
        this.cloud = cloud;
        this.local = local;
    }

    @Override
    public byte[] synthesizeKhmer(String text, String voiceName, String style,
                                  double speakingRate) throws Exception {
        Exception cloudFailure = null;
        if (cloud != null && cloud.isConfigured()) {
            try {
                return cloud.synthesizeKhmer(text, voiceName, style, speakingRate);
            } catch (Exception error) {
                cloudFailure = error;
            }
        }
        if (local != null) {
            // Cloud voice IDs and Android system voice IDs are different namespaces.
            // The local fallback deliberately selects its installed default Khmer voice.
            try {
                return local.synthesizeKhmer(text, "", style, speakingRate);
            } catch (Exception localFailure) {
                if (cloudFailure != null) localFailure.addSuppressed(cloudFailure);
                throw localFailure;
            }
        }
        if (cloudFailure != null) throw cloudFailure;
        throw new Exception("NO_KHMER_TTS_ENGINE_AVAILABLE");
    }

    @Override
    public void close() {
        if (local != null) local.close();
    }
}
