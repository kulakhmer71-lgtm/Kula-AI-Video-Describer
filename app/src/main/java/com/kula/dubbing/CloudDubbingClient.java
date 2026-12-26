package com.kula.dubbing;

import android.util.Base64;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/** Synchronous callable client. Always invoke from the file-dubbing worker thread. */
public final class CloudDubbingClient {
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

    public byte[] synthesizeKhmer(String text, String voiceName, String style, double speakingRate) throws Exception {
        JSONObject data = new JSONObject();
        data.put("text", text);
        data.put("languageCode", "km-KH");
        data.put("voiceName", voiceName == null ? "Kore" : voiceName);
        data.put("speakingRate", speakingRate);
        data.put("style", style == null ? "Speak clearly and naturally in Khmer." : style);
        JSONObject result = call("proxyTTS", data);
        String mime = result.optString("mimeType", "");
        if (!mime.toLowerCase(java.util.Locale.ROOT).contains("wav")) {
            throw new Exception("TTS_AUDIO_NOT_WAV: " + mime);
        }
        String encoded = result.optString("audioContent", "");
        if (encoded.isEmpty()) throw new Exception("TTS_AUDIO_EMPTY");
        byte[] wav = Base64.decode(encoded, Base64.DEFAULT);
        if (wav.length < 44 || wav[0] != 'R' || wav[1] != 'I' || wav[2] != 'F' || wav[3] != 'F') {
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
