package com.kula.dubbing;

import android.content.Context;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;

/** Downloads optional ASR weights into app-private storage and verifies SHA-256. */
public final class AsrModelDownloader {
    public interface ProgressListener {
        void onProgress(long downloadedBytes, long totalBytes);
    }

    public static final String KHMER_MODEL_NAME = "ggml-base-khmer-q5_1.bin";
    public static final String MULTILINGUAL_MODEL_NAME = "ggml-base-q5_1.bin";

    private static final String KHMER_URL =
            "https://huggingface.co/sengtha/whisper-base-khmer/resolve/main/ggml-base-khmer-q5_1.bin";
    private static final String KHMER_SHA256 =
            "a4189b0c408af44dbc8726b0eae830882cdf0430f3af145fc8ba4a3fd43068c8";
    private static final String MULTILINGUAL_URL =
            "https://huggingface.co/ggerganov/whisper.cpp/resolve/0b364b566045a405be7225ee1e415a073e04da77/ggml-base-q5_1.bin";
    private static final String MULTILINGUAL_SHA256 =
            "422f1ae452ade6f30a004d7e5c6a43195e4433bc370bf23fac9cc591f01a8898";

    private AsrModelDownloader() {}

    public static File downloadKhmerModel(Context context, ProgressListener listener)
            throws IOException {
        return download(context, KHMER_URL, KHMER_MODEL_NAME, KHMER_SHA256, listener);
    }

    public static File downloadMultilingualModel(Context context, ProgressListener listener)
            throws IOException {
        return download(context, MULTILINGUAL_URL, MULTILINGUAL_MODEL_NAME,
                MULTILINGUAL_SHA256, listener);
    }

    public static File getKhmerModelIfInstalled(Context context) {
        File file = new File(new File(context.getFilesDir(), "models"), KHMER_MODEL_NAME);
        return file.isFile() && file.length() > 1024 * 1024 ? file : null;
    }

    public static File getMultilingualModelIfInstalled(Context context) {
        File file = new File(new File(context.getFilesDir(), "models"), MULTILINGUAL_MODEL_NAME);
        return file.isFile() && file.length() > 1024 * 1024 ? file : null;
    }

    private static File download(Context context, String url, String name, String expectedHash,
                                 ProgressListener listener) throws IOException {
        File directory = new File(context.getFilesDir(), "models");
        if (!directory.exists() && !directory.mkdirs()) throw new IOException("ASR_MODEL_DIR_FAILED");
        File destination = new File(directory, name);
        if (isValid(destination, expectedHash)) return destination;
        if (destination.exists()) destination.delete();
        File temporary = new File(directory, name + ".part");

        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(url).openConnection();
            connection.setConnectTimeout(20000);
            connection.setReadTimeout(45000);
            connection.setInstanceFollowRedirects(true);
            connection.setRequestProperty("User-Agent", "KulaDubbing/0.1.1");
            int response = connection.getResponseCode();
            if (response != HttpURLConnection.HTTP_OK) {
                throw new IOException("ASR_MODEL_HTTP_" + response);
            }
            long total = connection.getContentLengthLong();
            MessageDigest digest = sha256();
            long downloaded = 0;
            byte[] buffer = new byte[65536];
            try (InputStream input = connection.getInputStream();
                 FileOutputStream output = new FileOutputStream(temporary)) {
                int count;
                while ((count = input.read(buffer)) != -1) {
                    output.write(buffer, 0, count);
                    digest.update(buffer, 0, count);
                    downloaded += count;
                    if (listener != null) listener.onProgress(downloaded, total);
                }
                output.getFD().sync();
            }
            String actualHash = toHex(digest.digest());
            if (!expectedHash.equals(actualHash)) {
                temporary.delete();
                throw new IOException("ASR_MODEL_CHECKSUM_MISMATCH");
            }
            if (!temporary.renameTo(destination)) {
                temporary.delete();
                throw new IOException("ASR_MODEL_INSTALL_FAILED");
            }
            return destination;
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private static boolean isValid(File file, String expectedHash) {
        if (!file.isFile() || file.length() < 1024 * 1024) return false;
        try (InputStream input = new java.io.FileInputStream(file)) {
            MessageDigest digest = sha256();
            byte[] buffer = new byte[65536];
            int count;
            while ((count = input.read(buffer)) != -1) digest.update(buffer, 0, count);
            return expectedHash.equals(toHex(digest.digest()));
        } catch (Exception ignored) {
            return false;
        }
    }

    private static MessageDigest sha256() throws IOException {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (Exception e) {
            throw new IOException("SHA256_UNAVAILABLE", e);
        }
    }

    private static String toHex(byte[] bytes) {
        StringBuilder result = new StringBuilder(bytes.length * 2);
        for (byte value : bytes) result.append(String.format(java.util.Locale.ROOT, "%02x", value & 0xff));
        return result.toString();
    }
}
