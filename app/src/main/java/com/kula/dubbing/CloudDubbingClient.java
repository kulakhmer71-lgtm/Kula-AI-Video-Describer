package com.kula.dubbing;

import com.google.firebase.FirebaseApp;
import com.google.firebase.appcheck.FirebaseAppCheck;
import com.google.firebase.appcheck.AppCheckToken;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.ai.FirebaseAI;
import com.google.firebase.ai.type.GenerativeBackend;
import com.google.firebase.ai.GenerativeModel;
import com.google.firebase.ai.java.GenerativeModelFutures;
import com.google.firebase.ai.type.Content;
import com.google.firebase.ai.type.GenerationConfig;
import com.google.firebase.ai.type.InlineDataPart;
import com.google.firebase.ai.type.Part;
import com.google.firebase.ai.type.ResponseModality;
import com.google.firebase.ai.type.SpeechConfig;
import com.google.firebase.ai.type.SpeechMetadata;
import com.google.firebase.ai.type.Voice;
import com.google.firebase.ai.type.GenerateContentResponse;
import com.google.common.util.concurrent.ListenableFuture;

import java.util.Collections;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Direct Firebase AI Logic client for the Gemini Developer API.
 * No Cloud Functions deployment, custom server, or API key is required.
 * Call network methods from a worker thread.
 */
public final class CloudDubbingClient implements TtsEngine {
    private static final String TEXT_MODEL = "gemini-3.8-flash";
    private static final String TTS_MODEL = "gemini-3.8-flash-tts";

    public boolean isConfigured() {
        try {
            return FirebaseApp.getInstance() != null;
        } catch (IllegalStateException missingFirebase) {
            return false;
        }
    }

    public String translate(String text, String sourceLanguage) throws Exception {
        if (text == null || text.trim().isEmpty()) throw new Exception("TRANSLATION_TEXT_EMPTY");
        requireFirebase();
        refreshAndVerifyAppCheck();
        String source = sourceLanguage == null || sourceLanguage.trim().isEmpty()
                || "auto".equalsIgnoreCase(sourceLanguage.trim())
                ? "the automatically detected source language"
                : "source language " + sourceLanguage.trim();
        String prompt = "You are a professional audiovisual dubbing translator. "
                + "Translate the following text from " + source
                + " into natural, accurate spoken Khmer used in Cambodia. "
                + "Preserve the complete meaning, names, numbers, speaker intent, and emotional nuance. "
                + "Do not summarize, omit details, add explanations, or invent information. "
                + "Return only the Khmer translation, with no labels or quotation marks.\n\n"
                + "SOURCE TEXT:\n" + text.trim();

        GenerativeModel base = FirebaseAI.getInstance(GenerativeBackend.googleAI())
                .generativeModel(TEXT_MODEL);
        GenerativeModelFutures model = GenerativeModelFutures.from(base);
        Content content = new Content.Builder().addText(prompt).build();
        GenerateContentResponse response = await(model.generateContent(content), 100, "GEMINI_TRANSLATION");
        String translated = response.getText();
        if (translated == null || translated.trim().isEmpty()) {
            throw new Exception("TRANSLATION_EMPTY");
        }
        return translated.trim();
    }

    @Override
    public byte[] synthesizeKhmer(String text, String voiceName, String style,
                                  double speakingRate) throws Exception {
        if (text == null || text.trim().isEmpty()) throw new Exception("TTS_TEXT_EMPTY");
        if (!Double.isFinite(speakingRate) || speakingRate < 0.5 || speakingRate > 2.0) {
            throw new Exception("TTS_SPEAKING_RATE_OUT_OF_RANGE");
        }
        requireFirebase();
        refreshAndVerifyAppCheck();

        String selectedVoice = voiceName == null || voiceName.trim().isEmpty()
                ? "Kore" : voiceName.trim();
        String delivery = (style == null ? "" : style.trim())
                + " Speak at approximately " + String.format(java.util.Locale.US, "%.2f", speakingRate)
                + " times normal speaking speed. Speak the Khmer text clearly and naturally.";
        GenerationConfig config = new GenerationConfig.Builder()
                .setResponseModalities(Collections.singletonList(ResponseModality.AUDIO))
                // Let Gemini detect Khmer automatically; Khmer is listed as supported.
                .setSpeechConfig(new SpeechConfig(new Voice(selectedVoice), null))
                .build();

        GenerativeModel base = FirebaseAI.getInstance(GenerativeBackend.googleAI())
                .generativeModel(TTS_MODEL, config);
        GenerativeModelFutures model = GenerativeModelFutures.from(base);
        Content content = new Content.Builder()
                .addText(text.trim(), new SpeechMetadata(null, delivery))
                .build();
        GenerateContentResponse response = await(model.generateContent(content), 230, "GEMINI_TTS");

        if (response.getCandidates() == null || response.getCandidates().isEmpty()) {
            throw new Exception("TTS_AUDIO_EMPTY");
        }
        for (Part part : response.getCandidates().get(0).getContent().getParts()) {
            if (part instanceof InlineDataPart) {
                InlineDataPart audio = (InlineDataPart) part;
                String mime = audio.getMimeType() == null ? "" : audio.getMimeType();
                byte[] wav = audio.getInlineData();
                if (!mime.toLowerCase(java.util.Locale.ROOT).contains("wav")
                        || wav == null || wav.length < 44
                        || wav[0] != 'R' || wav[1] != 'I' || wav[2] != 'F' || wav[3] != 'F'
                        || wav[8] != 'W' || wav[9] != 'A' || wav[10] != 'V' || wav[11] != 'E') {
                    throw new Exception("TTS_INVALID_WAV: " + mime);
                }
                return wav;
            }
        }
        throw new Exception("TTS_AUDIO_EMPTY");
    }


    /**
     * Force-refresh App Check before Firebase AI Logic requests. This avoids
     * reusing a previously cached token that may have been issued before the
     * device debug secret was allow-listed in Firebase Console.
     *
     * Never expose or log the returned token: it is a bearer credential.
     */
    private static void refreshAndVerifyAppCheck() throws Exception {
        try {
            FirebaseApp app = FirebaseApp.getInstance();
            AppCheckToken token = Tasks.await(
                    FirebaseAppCheck.getInstance(app).getAppCheckToken(true),
                    30, TimeUnit.SECONDS);
            if (token == null || token.getToken() == null
                    || token.getToken().trim().isEmpty()) {
                throw new Exception("APPCHECK_PREFLIGHT_EMPTY_TOKEN");
            }
        } catch (Exception error) {
            Throwable cause = error instanceof java.util.concurrent.ExecutionException
                    && error.getCause() != null ? error.getCause() : error;
            String detail = cause.getMessage() == null
                    ? cause.getClass().getSimpleName() : cause.getMessage();
            throw new Exception("APPCHECK_PREFLIGHT_FAILED: " + detail, cause);
        }
    }

    private static void requireFirebase() throws Exception {
        if (!new CloudDubbingClient().isConfigured()) {
            throw new Exception("FIREBASE_NOT_CONFIGURED: check app/google-services.json");
        }
    }

    private static GenerateContentResponse await(ListenableFuture<GenerateContentResponse> future,
                                                   long timeoutSeconds, String operation) throws Exception {
        try {
            return future.get(timeoutSeconds, TimeUnit.SECONDS);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new Exception(operation + "_INTERRUPTED", interrupted);
        } catch (TimeoutException timeout) {
            throw new Exception(operation + "_TIMEOUT", timeout);
        } catch (ExecutionException failed) {
            Throwable cause = failed.getCause() == null ? failed : failed.getCause();
            String detail = cause.getMessage() == null ? cause.getClass().getSimpleName() : cause.getMessage();
            throw new Exception(operation + "_FAILED: " + detail, cause);
        }
    }
}
