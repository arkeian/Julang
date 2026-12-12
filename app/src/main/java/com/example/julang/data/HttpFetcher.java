package com.example.julang.data;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * HTTP sederhana berbasis HttpURLConnection. Callback selalu berjalan di thread latar;
 * pemanggil UI harus kembali ke main thread sendiri.
 */
public final class HttpFetcher {

    static final int MAX_RESPONSE_BYTES = 8 * 1024 * 1024;
    private static final ExecutorService EXEC = Executors.newFixedThreadPool(4);

    private HttpFetcher() {
    }

    public interface Callback {
        void onSuccess(String body);

        void onError(String message);
    }

    public static void get(String url, Callback cb) {
        get(url, null, cb);
    }

    public static void get(String url, Map<String, String> headers, Callback cb) {
        EXEC.execute(() -> {
            try {
                cb.onSuccess(getSync(url, headers));
            } catch (Exception e) {
                cb.onError(messageOf(e));
            }
        });
    }

    public static void postJson(String url, String body, Map<String, String> headers, Callback cb) {
        EXEC.execute(() -> {
            try {
                cb.onSuccess(postSync(url, body, headers));
            } catch (Exception e) {
                cb.onError(messageOf(e));
            }
        });
    }

    public static String getSync(String url) throws IOException {
        return getSync(url, null);
    }

    public static String getSync(String url, Map<String, String> headers) throws IOException {
        return request(url, null, headers);
    }

    public static String postSync(String url, String jsonBody, Map<String, String> headers)
            throws IOException {
        return request(url, jsonBody, headers);
    }

    private static String request(String url, String jsonBody, Map<String, String> headers) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        try {
            conn.setInstanceFollowRedirects(false);
            conn.setRequestMethod(jsonBody == null ? "GET" : "POST");
            applyHeaders(conn, headers);
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(jsonBody == null ? 30000 : 45000);
            if (jsonBody != null) {
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                conn.setDoOutput(true);
                try (OutputStream os = conn.getOutputStream()) {
                    os.write(jsonBody.getBytes(StandardCharsets.UTF_8));
                }
            }
            int code = conn.getResponseCode();
            // Provider error bodies can contain credentials or user input.
            if (code < 200 || code >= 300) throw new IOException("HTTP " + code);
            if (conn.getContentLengthLong() > MAX_RESPONSE_BYTES) throw new IOException("Response too large");
            try (InputStream in = conn.getInputStream(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[8192];
                int count;
                while ((count = in.read(buffer)) != -1) {
                    if (out.size() + count > MAX_RESPONSE_BYTES) throw new IOException("Response too large");
                    out.write(buffer, 0, count);
                }
                return new String(out.toByteArray(), StandardCharsets.UTF_8);
            }
        } finally {
            conn.disconnect();
        }
    }

    private static void applyHeaders(HttpURLConnection conn, Map<String, String> headers) {
        conn.setRequestProperty("User-Agent", AppConfig.UA);
        conn.setRequestProperty("Accept", "application/json");
        if (headers != null) {
            for (Map.Entry<String, String> e : headers.entrySet()) {
                conn.setRequestProperty(e.getKey(), e.getValue());
            }
        }
    }

    private static String messageOf(Exception e) {
        String m = e.getMessage();
        return m == null || m.trim().isEmpty() ? e.getClass().getSimpleName() : m;
    }
}
