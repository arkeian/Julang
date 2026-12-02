package com.example.julang.data;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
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
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setRequestMethod("GET");
        applyHeaders(conn, headers);
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(30000);
        return readResponse(conn);
    }

    public static String postSync(String url, String jsonBody, Map<String, String> headers)
            throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setRequestMethod("POST");
        applyHeaders(conn, headers);
        conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(45000);
        conn.setDoOutput(true);
        try (OutputStream os = conn.getOutputStream()) {
            os.write(jsonBody.getBytes(StandardCharsets.UTF_8));
        }
        return readResponse(conn);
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

    private static String readResponse(HttpURLConnection conn) throws IOException {
        int code = conn.getResponseCode();
        InputStream is = code >= 400 ? conn.getErrorStream() : conn.getInputStream();
        if (is == null) {
            conn.disconnect();
            throw new IOException("HTTP " + code + " tanpa respons");
        }
        StringBuilder sb = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(is, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line);
            }
        } finally {
            conn.disconnect();
        }
        if (code >= 400) {
            String body = sb.toString();
            throw new IOException("HTTP " + code + ": "
                    + body.substring(0, Math.min(240, body.length())));
        }
        return sb.toString();
    }

    private static String messageOf(Exception e) {
        String m = e.getMessage();
        return m == null || m.trim().isEmpty() ? e.getClass().getSimpleName() : m;
    }
}
