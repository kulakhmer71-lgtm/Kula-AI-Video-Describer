package com.kula.dubbing;

import android.util.Base64;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * Kula-owned Firebase callable client. The proxyTTS method follows the
 * reference app's observable callable route without using its private backend.
 * Always invoke network methods from a worker thread.
 */
public final class CloudDubbingClient implements TtsEngine {
    private final String baseUrl;

    public CloudDubbingClient() {
        String configured = BuildConfig.KULA_FUNCTIONS_BASE_URL;
        baseUrl = configured == null ? "" : configured.trim().replaceAll("/+$", "");
    }

    public boolean isConfigured() { return !baseUrl.isEmpty(); }

    public String translate(String text, String sourceLanguage) throws Exception {
        JSONObject data = new JSONObject();
        data.put("text", text);
        data.put("targetLanguage", "km");
        data.put("engine", "cloud-translation-v3");
        if (sourceLanguage != null && !sourceLanguage.trim().isEmpty()) {
            data.put("sourceLanguage", sourceLanguage.trim());
        }
        JSONObject result = call("proxyTranslate", data);
        String translated = result.optString("translation", "");
        if (translated.trim().isEmpty()) throw new Exception("TRANSLATION_EMPTY");
        return translated.trim();
    }

    @Override
    public byte[] synthesizeKhmer(String text, String voiceName, String style,
                                  double speakingRate) throws Exception {
        if (text == null || text.trim().isEmpty()) throw new Exception("TTS_TEXT_EMPTY");
        if (!Double.isFinite(speakingRate) || speakingRate < 0.5 || speakingRate > 2.0) {
            throw new Exception("TTS_SPEAKING_RATE_OUT_OF_RANGE");
        }
        JSONObject data = new JSONObject();
        data.put("text", text.trim());
        data.put("languageCode", "km-KH");
        data.put("voiceName", voiceName == null || voiceName.trim().isEmpty() ? "Kore" : voiceName.trim());
        data.put("speakingRate", speakingRate);
        data.put("style", style == null ? "Speak clearly and naturally in Khmer." : style);
        JSONObject result = call("proxyTTS", data);
        String mime = result.optString("mimeType", "");
        String encoding = result.optString("audioEncoding", "WAV");
        if (!mime.toLowerCase(java.util.Locale.ROOT).contains("wav")
                || !"WAV".equalsIgnoreCase(encoding)) {
            throw new Exception("TTS_AUDIO_NOT_WAV: " + mime);
        }
        String encoded = result.optString("audioContent", "");
        if (encoded.isEmpty()) throw new Exception("TTS_AUDIO_EMPTY");
        byte[] wav;
        try {
            wav = Base64.decode(encoded, Base64.DEFAULT);
        } catch (IllegalArgumentException invalidBase64) {
            throw new Exception("TTS_AUDIO_INVALID_BASE64", invalidBase64);
        }
        if (wav.length < 44 || wav[0] != 'R' || wav[1] != 'I'
                || wav[2] != 'F' || wav[3] != 'F'
                || wav[8] != 'W' || wav[9] != 'A' || wav[10] != 'V' || wav[11] != 'E') {
            throw new Exception("TTS_INVALID_WAV");
        }
        return wav;
    }

    private JSONObject call(String function, JSONObject data) throws Exception {
        if (!isConfigured()) throw new Exception("CLOUD_BACKEND_NOT_CONFIGURED");
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(baseUrl + "/" + function).openConnection();
            connection.setRequestMethod("POST");
            connection.setConnectTimeout(20000);
            connection.setReadTimeout(function.equals("proxyTTS") ? 130000 : 70000);
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            // Firebase callable protocol: Firebase Auth ID token + App Check token.
            // Token acquisition is awaited here; callers must use a worker thread.
            for (Map.Entry<String, String> header
                    : FirebaseCloudSecurity.authorizationHeaders().entrySet()) {
                connection.setRequestProperty(header.getKey(), header.getValue());
            }
            JSONObject envelope = new JSONObject();
            envelope.put("data", data);
            byte[] body = envelope.toString().getBytes(StandardCharsets.UTF_8);
            connection.setFixedLengthStreamingMode(body.length);
            try (OutputStream output = connection.getOutputStream()) { output.write(body); }
            int status = connection.getResponseCode();
            InputStream stream = status >= 200 && status < 300
                    ? connection.getInputStream() : connection.getErrorStream();
            if (stream == null) throw new Exception("CLOUD_HTTP_" + status);
            String responseText;
            try (InputStream input = stream; ByteArrayOutputStream output = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[8192];
                int count;
                while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
                responseText = output.toString(StandardCharsets.UTF_8.name());
            }
            JSONObject response = new JSONObject(responseText);
            if (status < 200 || status >= 300) {
                JSONObject error = response.optJSONObject("error");
                throw new Exception("CLOUD_HTTP_" + status + ": "
                        + (error == null ? response.toString() : error.optString("message", "Request failed")));
            }
            JSONObject result = response.optJSONObject("result");
            if (result == null) result = response.optJSONObject("data");
            if (result == null) throw new Exception("CLOUD_RESPONSE_INVALID");
            return result;
        } finally {
            if (connection != null) connection.disconnect();
        }
    }
}
