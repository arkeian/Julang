package com.example.julang.rework.server;

import com.example.julang.rework.auth.AuthSession;
import com.example.julang.rework.auth.TokenPair;
import com.example.julang.rework.core.contracts.AccountRef;
import com.example.julang.rework.core.contracts.AppResult;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Pure-Java HttpURLConnection client speaking Julang API v1 envelopes over validated endpoints.
 */
public final class HttpAuthApiClient implements JulangAuthApiClient {

    private static final int CONNECT_TIMEOUT_MS = 8000;
    private static final int READ_TIMEOUT_MS = 12000;
    private static final Gson GSON = new Gson();

    private final BackendEndpointConfig endpointConfig;

    public HttpAuthApiClient(BackendEndpointConfig endpointConfig) {
        this.endpointConfig = endpointConfig;
    }

    @Override
    public AppResult<AuthPayload> register(
            String username,
            String email,
            String password,
            String displayName,
            boolean acceptedTerms,
            boolean remoteAiConsent) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("username", username);
        body.put("email", email);
        body.put("password", password);
        if (displayName != null && !displayName.trim().isEmpty()) {
            body.put("displayName", displayName.trim());
        }
        body.put("acceptedTerms", acceptedTerms);
        body.put("remoteAiConsent", remoteAiConsent);
        return execute("POST", "/api/v1/auth/register", null, body, HttpAuthApiClient::mapAuthPayload);
    }

    @Override
    public AppResult<AuthPayload> login(String email, String password) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("email", email);
        body.put("password", password);
        return execute("POST", "/api/v1/auth/login", null, body, HttpAuthApiClient::mapAuthPayload);
    }

    @Override
    public AppResult<AuthPayload> googleSignIn(
            String idToken,
            String nonce,
            boolean acceptedTerms,
            boolean remoteAiConsent) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("idToken", idToken);
        if (nonce != null && !nonce.trim().isEmpty()) {
            body.put("nonce", nonce.trim());
        }
        body.put("acceptedTerms", acceptedTerms);
        body.put("remoteAiConsent", remoteAiConsent);
        return execute("POST", "/api/v1/auth/google", null, body, HttpAuthApiClient::mapAuthPayload);
    }

    @Override
    public AppResult<AuthPayload> refresh(String refreshToken) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("refreshToken", refreshToken);
        return execute("POST", "/api/v1/auth/refresh", null, body, HttpAuthApiClient::mapAuthPayload);
    }

    @Override
    public AppResult<Boolean> logout(String accessToken, String refreshToken) {
        Map<String, Object> body = new LinkedHashMap<>();
        if (refreshToken != null && !refreshToken.trim().isEmpty()) {
            body.put("refreshToken", refreshToken);
        }
        return execute("POST", "/api/v1/auth/logout", accessToken, body, data -> Boolean.TRUE);
    }

    @Override
    public AppResult<String> requestRecovery(String email) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("email", email);
        return execute("POST", "/api/v1/auth/recovery", null, body, data -> {
            if (data != null && data.isJsonObject()) {
                String msg = ApiEnvelopeParser.getString(data.getAsJsonObject(), "message");
                if (msg != null) {
                    return msg;
                }
            }
            return "Permintaan pemulihan diterima.";
        });
    }

    @Override
    public AppResult<Boolean> confirmRecovery(String recoveryToken, String newPassword) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("recoveryToken", recoveryToken);
        body.put("newPassword", newPassword);
        return execute("POST", "/api/v1/auth/recovery/confirm", null, body, data -> Boolean.TRUE);
    }

    @Override
    public AppResult<AuthSession.UserProfile> getSelf(String accessToken) {
        return execute("GET", "/api/v1/users/me", accessToken, null, data -> {
            JsonObject obj = data.getAsJsonObject();
            return mapUserProfile(obj.getAsJsonObject("user"));
        });
    }

    @Override
    public AppResult<AuthSession.UserProfile> updateProfile(String accessToken, ProfilePatch patch) {
        Map<String, Object> body = new LinkedHashMap<>();
        if (patch.displayName != null) body.put("displayName", patch.displayName);
        if (patch.bio != null) body.put("bio", patch.bio);
        if (patch.avatarUrl != null) body.put("avatarUrl", patch.avatarUrl);
        if (patch.interests != null) body.put("interests", patch.interests);
        if (patch.language != null) body.put("language", patch.language);
        if (patch.profileVisibility != null || patch.remoteAiConsent != null) {
            Map<String, Object> privacy = new LinkedHashMap<>();
            if (patch.profileVisibility != null) {
                privacy.put("profileVisibility", patch.profileVisibility.name());
            }
            if (patch.remoteAiConsent != null) {
                privacy.put("remoteAiConsent", patch.remoteAiConsent);
            }
            body.put("privacy", privacy);
        }
        return execute("PATCH", "/api/v1/users/me", accessToken, body, data -> {
            JsonObject obj = data.getAsJsonObject();
            return mapUserProfile(obj.getAsJsonObject("user"));
        });
    }

    @Override
    public AppResult<Boolean> deleteSelf(
            String accessToken,
            String password,
            String confirmDeletePhrase) {
        Map<String, Object> body = new LinkedHashMap<>();
        if (password != null) body.put("password", password);
        if (confirmDeletePhrase != null) body.put("confirmDelete", confirmDeletePhrase);
        return execute("DELETE", "/api/v1/users/me", accessToken, body, data -> Boolean.TRUE);
    }

    private <T> AppResult<T> execute(
            String method,
            String path,
            String bearerToken,
            Object body,
            ApiEnvelopeParser.DataMapper<T> mapper) {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(endpointConfig.endpointUrl(path));
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod(method);
            conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
            conn.setReadTimeout(READ_TIMEOUT_MS);
            conn.setInstanceFollowRedirects(false);
            conn.setRequestProperty("Accept", "application/json");
            if (bearerToken != null && !bearerToken.trim().isEmpty()) {
                conn.setRequestProperty("Authorization", "Bearer " + bearerToken.trim());
            }
            if (body != null) {
                conn.setDoOutput(true);
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                byte[] bytes = GSON.toJson(body).getBytes(StandardCharsets.UTF_8);
                try (OutputStream os = conn.getOutputStream()) {
                    os.write(bytes);
                }
            }

            int status = conn.getResponseCode();
            InputStream stream = status >= 400 ? conn.getErrorStream() : conn.getInputStream();
            String raw = readAll(stream);
            return ApiEnvelopeParser.parse(status, raw, mapper);
        } catch (IOException ex) {
            return AppResult.offline(null,
                    "Tidak dapat terhubung ke server Julang. Periksa koneksi internet Anda.");
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    private static final int MAX_RESPONSE_BYTES = 256 * 1024;

    private static String readAll(InputStream stream) throws IOException {
        if (stream == null) return "";
        try (InputStream in = stream; java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) != -1) {
                if (out.size() + n > MAX_RESPONSE_BYTES) {
                    throw new IOException("Auth response exceeds size limit");
                }
                out.write(buf, 0, n);
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    private static AuthPayload mapAuthPayload(JsonElement dataElem) {
        JsonObject root = dataElem.getAsJsonObject();
        JsonObject acctObj = root.getAsJsonObject("accountRef");
        String userId = ApiEnvelopeParser.getString(acctObj, "userId");
        String roleStr = ApiEnvelopeParser.getString(acctObj, "role");
        String sessionContextId = ApiEnvelopeParser.getString(acctObj, "sessionContextId");
        String displayName = ApiEnvelopeParser.getString(acctObj, "displayName");

        AccountRef.Role role = AccountRef.Role.valueOf(roleStr);
        AccountRef accountRef = AccountRef.authenticated(userId, role, sessionContextId, displayName);

        JsonObject tokObj = root.getAsJsonObject("tokens");
        long expiresInSec = tokObj.get("expiresInSec").getAsLong();
        TokenPair tokens = new TokenPair(
                ApiEnvelopeParser.getString(tokObj, "accessToken"),
                ApiEnvelopeParser.getString(tokObj, "refreshToken"),
                System.currentTimeMillis() + (expiresInSec * 1000L),
                ApiEnvelopeParser.getString(tokObj, "sessionContextId"));

        AuthSession.UserProfile profile = root.has("user") && root.get("user").isJsonObject()
                ? mapUserProfile(root.getAsJsonObject("user"))
                : null;
        return new AuthPayload(accountRef, profile, tokens);
    }

    private static AuthSession.UserProfile mapUserProfile(JsonObject userObj) {
        List<String> interests = new ArrayList<>();
        if (userObj.has("interests") && userObj.get("interests").isJsonArray()) {
            JsonArray arr = userObj.getAsJsonArray("interests");
            for (JsonElement el : arr) {
                interests.add(el.getAsString());
            }
        }
        AuthSession.ProfileVisibility visibility = AuthSession.ProfileVisibility.PUBLIC;
        boolean remoteAi = false;
        if (userObj.has("privacy") && userObj.get("privacy").isJsonObject()) {
            JsonObject priv = userObj.getAsJsonObject("privacy");
            String visStr = ApiEnvelopeParser.getString(priv, "profileVisibility");
            if (visStr != null) {
                visibility = AuthSession.ProfileVisibility.valueOf(visStr);
            }
            if (priv.has("remoteAiConsent") && !priv.get("remoteAiConsent").isJsonNull()) {
                remoteAi = priv.get("remoteAiConsent").getAsBoolean();
            }
        }
        return new AuthSession.UserProfile(
                ApiEnvelopeParser.getString(userObj, "userId"),
                ApiEnvelopeParser.getString(userObj, "username"),
                ApiEnvelopeParser.getString(userObj, "email"),
                ApiEnvelopeParser.getString(userObj, "displayName"),
                ApiEnvelopeParser.getString(userObj, "bio"),
                ApiEnvelopeParser.getString(userObj, "avatarUrl"),
                Collections.unmodifiableList(interests),
                ApiEnvelopeParser.getString(userObj, "language"),
                visibility,
                remoteAi);
    }
}
