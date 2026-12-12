package com.example.julang.rework.community;

import com.example.julang.rework.auth.AuthSessionManager;
import com.example.julang.rework.core.contracts.AccountRef;
import com.example.julang.rework.core.contracts.AppResult;
import com.example.julang.rework.server.BackendEndpointConfig;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/** Call on a worker. TLS is platform verified; redirects and response sizes are bounded. */
public final class HttpCommunityApi implements CommunityMediaApi {
    private final BackendEndpointConfig endpoint;
    private final AuthSessionManager sessions;

    public HttpCommunityApi(BackendEndpointConfig endpoint, AuthSessionManager sessions) {
        this.endpoint = endpoint;
        this.sessions = sessions;
    }

    private boolean same(String account, String session) {
        return !sessions.getCurrentSession().isGuest()
                && account.equals(sessions.getCurrentAccountRef().getUserId())
                && java.util.Objects.equals(session, sessions.getCurrentAccountRef().getSessionContextId());
    }

    private HttpURLConnection open(String url, String method, int connectMs, int readMs, String bearer) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setInstanceFollowRedirects(false);
        conn.setConnectTimeout(connectMs);
        conn.setReadTimeout(readMs);
        conn.setRequestMethod(method);
        conn.setUseCaches(false);
        if (bearer != null) conn.setRequestProperty("Authorization", "Bearer " + bearer);
        return conn;
    }

    private static Response readTextResponse(HttpURLConnection conn, int maxBytes) throws IOException {
        int status = conn.getResponseCode();
        if (status >= 300 && status < 400) return new Response(400, "");
        InputStream input = status < 400 ? conn.getInputStream() : conn.getErrorStream();
        if (input == null) return new Response(status, "");
        try (InputStream stream = input; ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int n;
            while ((n = stream.read(buf)) != -1) {
                if (bytes.size() + n > maxBytes) throw new IllegalArgumentException("Respons terlalu besar");
                bytes.write(buf, 0, n);
            }
            return new Response(status, bytes.toString(StandardCharsets.UTF_8.name()));
        }
    }

    @Override
    public Response request(String account, String session, String method, String path, String json, String operationId) {
        boolean guestPublicRead = "guest_local".equals(account) && "GET".equalsIgnoreCase(method)
                && path != null && path.startsWith("/public/");
        String bearer = null;
        if (!guestPublicRead) {
            if (!same(account, session)) return new Response(401, "");
            AppResult<String> token = sessions.ensureFreshAccessToken(System.currentTimeMillis());
            if (token.getState() != AppResult.State.SUCCESS) {
                return new Response(token.getState() == AppResult.State.UNAUTHORIZED ? 401 : 0, "");
            }
            if (!same(account, session)) return new Response(401, "");
            bearer = token.getData();
        }
        HttpURLConnection connection = null;
        try {
            URI relative = URI.create(path);
            String route = relative.getRawPath();
            if (!route.startsWith("/") || route.contains("..") || relative.getRawAuthority() != null
                    || relative.getRawFragment() != null || path.contains("\\") || path.contains("\r") || path.contains("\n")) {
                throw new IllegalArgumentException("Invalid path");
            }
            String wireMethod = CommunityRules.wireMethod(method);
            String wirePath = path;
            boolean sendBody = json != null;
            // Android's platform HttpURLConnection rejects output streams on HTTP DELETE with ProtocolException.
            if ("DELETE".equalsIgnoreCase(wireMethod) && json != null) {
                sendBody = false;
                try {
                    JsonObject parsed = JsonParser.parseString(json).getAsJsonObject();
                    if (parsed.has("revision")) {
                        wirePath += (wirePath.contains("?") ? "&" : "?") + "revision=" + parsed.get("revision").getAsInt();
                    }
                } catch (RuntimeException ignored) {}
            }
            connection = open(endpoint.endpointUrl("/api/v1/community") + wirePath, wireMethod, 8000, 8000, bearer);
            connection.setRequestProperty("Accept", "application/json");
            if (operationId != null) connection.setRequestProperty("Idempotency-Key", operationId);
            if (sendBody) {
                byte[] body = json.getBytes(StandardCharsets.UTF_8);
                if (body.length > 8192) throw new IllegalArgumentException("Payload terlalu besar");
                connection.setDoOutput(true);
                connection.setRequestProperty("Content-Type", "application/json");
                connection.setFixedLengthStreamingMode(body.length);
                try (OutputStream stream = connection.getOutputStream()) {
                    stream.write(body);
                }
            }
            return readTextResponse(connection, 262144);
        } catch (IOException e) {
            return new Response(0, "");
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    @Override
    public Response uploadMedia(String account, String session, String mime, byte[] payload) {
        if (!same(account, session)) return new Response(401, "");
        if (payload == null || payload.length == 0 || payload.length > CommunityRepository.MAX_UPLOAD_BYTES
                || !("image/jpeg".equals(mime) || "image/png".equals(mime) || "image/webp".equals(mime))) {
            return new Response(400, "");
        }
        AppResult<String> token = sessions.ensureFreshAccessToken(System.currentTimeMillis());
        if (token.getState() != AppResult.State.SUCCESS) {
            return new Response(token.getState() == AppResult.State.UNAUTHORIZED ? 401 : 0, "");
        }
        if (!same(account, session)) return new Response(401, "");
        HttpURLConnection connection = null;
        try {
            connection = open(endpoint.endpointUrl("/api/v1/community") + "/media", "POST", 10000, 12000, token.getData());
            connection.setRequestProperty("Content-Type", mime);
            connection.setRequestProperty("Accept", "application/json");
            connection.setDoOutput(true);
            connection.setFixedLengthStreamingMode(payload.length);
            try (OutputStream out = connection.getOutputStream()) {
                out.write(payload);
            }
            return readTextResponse(connection, 65536);
        } catch (IOException e) {
            return new Response(0, "");
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    @Override
    public byte[] downloadRelativeImage(String relativePath) {
        if (relativePath == null || !relativePath.matches("^/api/v1/community/media/[a-z][a-z0-9_-]{1,63}$")) {
            return null;
        }
        AccountRef requester = sessions.getCurrentAccountRef();
        String bearer = null;
        if (!requester.isGuest()) {
            AppResult<String> token = sessions.ensureFreshAccessToken(System.currentTimeMillis());
            if (token.getState() != AppResult.State.SUCCESS
                    || !same(requester.getUserId(), requester.getSessionContextId())) return null;
            bearer = token.getData();
        }
        HttpURLConnection connection = null;
        try {
            connection = open(endpoint.getBaseUrl() + relativePath, "GET", 6000, 8000, bearer);
            if (connection.getResponseCode() != 200) return null;
            String contentType = connection.getContentType();
            if (contentType != null && !contentType.toLowerCase(Locale.ROOT).startsWith("image/")) return null;
            try (InputStream stream = connection.getInputStream(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] buf = new byte[4096];
                int n;
                while ((n = stream.read(buf)) != -1) {
                    if (out.size() + n > CommunityRepository.MAX_UPLOAD_BYTES) return null;
                    out.write(buf, 0, n);
                }
                if (requester.isGuest() ? !sessions.getCurrentSession().isGuest()
                        : !same(requester.getUserId(), requester.getSessionContextId())) return null;
                return out.toByteArray();
            }
        } catch (IOException e) {
            return null;
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    @Override
    public Response fetchPublicUser(String userId) {
        if (userId == null || !userId.matches("^[a-z][a-z0-9_-]{1,63}$")) {
            return new Response(400, "");
        }
        AccountRef requester = sessions.getCurrentAccountRef();
        String bearer = null;
        if (!requester.isGuest()) {
            AppResult<String> token = sessions.ensureFreshAccessToken(System.currentTimeMillis());
            if (token.getState() == AppResult.State.SUCCESS && token.getData() != null
                    && same(requester.getUserId(), requester.getSessionContextId())) {
                bearer = token.getData();
            }
        }
        HttpURLConnection connection = null;
        try {
            connection = open(endpoint.getBaseUrl() + "/api/v1/users/" + userId, "GET", 6000, 8000, bearer);
            return readTextResponse(connection, 65536);
        } catch (IOException e) {
            return new Response(0, "");
        } finally {
            if (connection != null) connection.disconnect();
        }
    }
}
