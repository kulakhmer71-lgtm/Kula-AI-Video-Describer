package com.kula.dubbing;

import android.os.Handler;
import android.os.Looper;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Minimal Firebase Callable Functions client.
 * Configure KULA_FUNCTIONS_BASE_URL at build time; never put provider API keys in the app.
 */
public final class CloudDubbingClient {
    public interface Callback {
        void onSuccess(JSONObject result);
        void onError(String message);
    }

    private static final ExecutorService IO = Executors.newFixedThreadPool(2);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private final String baseUrl;

    public CloudDubbingClient(String baseUrl) {
        this.baseUrl = baseUrl == null ? "" : baseUrl.trim().replaceAll("/+$", "");
    }

    public void translateToKhmer(String text, String sourceLanguage, Callback callback) {
        JSONObject data = new JSONObject();
        try {
            data.put("text", text);
            data.put("targetLanguage", "km-KH");
            if (sourceLanguage != null && !sourceLanguage.trim().isEmpty()) data.put("sourceLanguage", sourceLanguage.trim());
            call("proxyTranslate", data, callback);
        } catch (Exception e) {
            deliverError(callback, "មិនអាចរៀបចំសំណើបកប្រែបានទេ។");
        }
    }

    public void synthesizeKhmer(String text, String voiceName, String style, Callback callback) {
        JSONObject data = new JSONObject();
        try {
            data.put("text", text);
            data.put("languageCode", "km-KH");
            data.put("voiceName", voiceName == null ? "default" : voiceName);
            data.put("style", style == null ? "Speak clearly and naturally in Khmer." : style);
            call("proxyTTS", data, callback);
        } catch (Exception e) {
            deliverError(callback, "មិនអាចរៀបចំសំណើសំឡេងបានទេ។");
        }
    }

    private void call(String functionName, JSONObject data, Callback callback) {
        if (baseUrl.isEmpty()) {
            deliverError(callback, "មិនទាន់កំណត់ Firebase Cloud URL ទេ។");
            return;
        }
        IO.execute(() -> {
            HttpURLConnection connection = null;
            try {
                URL url = new URL(baseUrl + "/" + functionName);
                connection = (HttpURLConnection) url.openConnection();
                connection.setRequestMethod("POST");
                connection.setConnectTimeout(15000);
                connection.setReadTimeout(130000);
                connection.setDoOutput(true);
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                JSONObject envelope = new JSONObject();
                envelope.put("data", data);
                byte[] body = envelope.toString().getBytes(StandardCharsets.UTF_8);
                try (OutputStream output = connection.getOutputStream()) {
                    output.write(body);
                }
                int status = connection.getResponseCode();
                InputStream stream = status >= 200 && status < 300
                        ? connection.getInputStream() : connection.getErrorStream();
                String response = readAll(stream);
                JSONObject json = new JSONObject(response);
                if (status < 200 || status >= 300) {
                    String message = json.optJSONObject("error") == null
                            ? "សេវា Cloud មានបញ្ហា (" + status + ")។"
                            : json.optJSONObject("error").optString("message", "សេវា Cloud មានបញ្ហា។");
                    deliverError(callback, message);
                    return;
                }
                JSONObject result = json.optJSONObject("result");
                if (result == null) result = json.optJSONObject("data");
                if (result == null) throw new IllegalStateException("Missing callable result");
                JSONObject finalResult = result;
                MAIN.post(() -> callback.onSuccess(finalResult));
            } catch (Exception e) {
                deliverError(callback, "មិនអាចភ្ជាប់ Cloud បានទេ។ សូមពិនិត្យអ៊ីនធឺណិត និងការកំណត់ Server។");
            } finally {
                if (connection != null) connection.disconnect();
            }
        });
    }

    private static String readAll(InputStream stream) throws Exception {
        if (stream == null) return "{}";
        try (InputStream input = stream; ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int count;
            while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
            return output.toString(StandardCharsets.UTF_8.name());
        }
    }

    private static void deliverError(Callback callback, String message) {
        MAIN.post(() -> callback.onError(message));
    }
}
