package com.kula.dubbing;

import android.content.Context;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** Adapter for the Android TextToSpeech route observed in the DubMog reference. */
public final class AndroidSystemTtsEngine implements TtsEngine {
    private final Context context;
    private final TextToSpeech tts;
    private final CountDownLatch initialized = new CountDownLatch(1);
    private volatile int initStatus = TextToSpeech.ERROR;
    private final List<Voice> khmerVoices = new ArrayList<>();

    public AndroidSystemTtsEngine(Context context) throws Exception {
        this.context = context.getApplicationContext();
        tts = new TextToSpeech(this.context, status -> {
            initStatus = status;
            initialized.countDown();
        });
        if (!initialized.await(30, TimeUnit.SECONDS)) {
            tts.shutdown();
            throw new Exception("ANDROID_TTS_INIT_TIMEOUT");
        }
        if (initStatus != TextToSpeech.SUCCESS) {
            tts.shutdown();
            throw new Exception("ANDROID_TTS_INIT_FAILED");
        }
        Set<Voice> installed = tts.getVoices();
        if (installed != null) {
            for (Voice voice : installed) {
                Locale locale = voice.getLocale();
                if (locale != null && "km".equalsIgnoreCase(locale.getLanguage())) khmerVoices.add(voice);
            }
        }
        Collections.sort(khmerVoices, (a, b) -> {
            if (a.isNetworkConnectionRequired() != b.isNetworkConnectionRequired()) {
                return a.isNetworkConnectionRequired() ? 1 : -1;
            }
            return a.getName().compareToIgnoreCase(b.getName());
        });
        if (khmerVoices.isEmpty()) {
            tts.shutdown();
            throw new Exception("ANDROID_KHMER_TTS_VOICE_NOT_INSTALLED");
        }
    }

    public List<String> getAvailableKhmerVoices() {
        List<String> names = new ArrayList<>();
        for (Voice voice : khmerVoices) names.add(voice.getName());
        return Collections.unmodifiableList(names);
    }

    @Override
    public synchronized byte[] synthesizeKhmer(String text, String voiceName, String style,
                                                double speakingRate) throws Exception {
        if (text == null || text.trim().isEmpty()) throw new Exception("TTS_TEXT_EMPTY");
        if (!Double.isFinite(speakingRate) || speakingRate < 0.5 || speakingRate > 2.0) {
            throw new Exception("TTS_SPEAKING_RATE_OUT_OF_RANGE");
        }
        Voice selected = null;
        if (voiceName != null && !voiceName.trim().isEmpty()) {
            for (Voice voice : khmerVoices) {
                if (voice.getName().equals(voiceName)) { selected = voice; break; }
            }
            if (selected == null) throw new Exception("ANDROID_KHMER_TTS_VOICE_NOT_FOUND");
        } else selected = khmerVoices.get(0);

        int languageStatus = tts.setLanguage(new Locale("km", "KH"));
        if (languageStatus == TextToSpeech.LANG_MISSING_DATA
                || languageStatus == TextToSpeech.LANG_NOT_SUPPORTED) {
            throw new Exception("ANDROID_KHMER_TTS_LANGUAGE_UNAVAILABLE");
        }
        tts.setVoice(selected);
        tts.setSpeechRate((float) speakingRate);

        File output = File.createTempFile("kula-km-tts-", ".wav", context.getCacheDir());
        String utteranceId = UUID.randomUUID().toString();
        CountDownLatch finished = new CountDownLatch(1);
        final String[] failure = new String[1];
        tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
            @Override public void onStart(String id) {}
            @Override public void onDone(String id) { if (utteranceId.equals(id)) finished.countDown(); }
            @Override public void onError(String id) {
                if (utteranceId.equals(id)) { failure[0] = "ANDROID_TTS_SYNTHESIS_FAILED"; finished.countDown(); }
            }
            @Override public void onError(String id, int errorCode) {
                if (utteranceId.equals(id)) {
                    failure[0] = "ANDROID_TTS_SYNTHESIS_FAILED_" + errorCode;
                    finished.countDown();
                }
            }
        });
        try {
            int result = tts.synthesizeToFile(text.trim(), new Bundle(), output, utteranceId);
            if (result != TextToSpeech.SUCCESS) throw new Exception("ANDROID_TTS_SYNTHESIS_REJECTED");
            if (!finished.await(90, TimeUnit.SECONDS)) throw new Exception("ANDROID_TTS_SYNTHESIS_TIMEOUT");
            if (failure[0] != null) throw new Exception(failure[0]);
            byte[] wav;
            try (FileInputStream input = new FileInputStream(output);
                 ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[8192];
                int count;
                while ((count = input.read(buffer)) != -1) bytes.write(buffer, 0, count);
                wav = bytes.toByteArray();
            }
            if (wav.length < 44 || wav[0] != 'R' || wav[1] != 'I'
                    || wav[2] != 'F' || wav[3] != 'F'
                    || wav[8] != 'W' || wav[9] != 'A' || wav[10] != 'V' || wav[11] != 'E') {
                throw new Exception("ANDROID_TTS_OUTPUT_NOT_WAV");
            }
            return wav;
        } finally {
            //noinspection ResultOfMethodCallIgnored
            output.delete();
        }
    }

    @Override public void close() { tts.shutdown(); }
}
