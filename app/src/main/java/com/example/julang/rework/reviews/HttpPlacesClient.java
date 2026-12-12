package com.example.julang.rework.reviews;

import com.example.julang.rework.auth.AuthSessionManager;
import com.example.julang.rework.core.contracts.*;
import com.example.julang.rework.server.*;
import com.google.gson.*;
import android.content.res.Resources;
import com.example.julang.R;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

public final class HttpPlacesClient implements PlacesClient {
    private final AuthSessionManager auth;
    private final BackendEndpointConfig endpoint;
    private final Resources resources;
    private final ReviewReadCache cache = new ReviewReadCache();
    private final AccountOperationScope scope = new AccountOperationScope(this::accountId);

    public HttpPlacesClient(AuthSessionManager auth, BackendEndpointConfig endpoint, Resources resources) {
        this.auth = Objects.requireNonNull(auth);
        this.endpoint = Objects.requireNonNull(endpoint);
        this.resources = Objects.requireNonNull(resources);
        auth.addObserver((session)->cache.switchAccount(session.getAccountRef().getUserId()));
    }

    @Override
    public String accountId() {
        return auth.getCurrentAccountRef().getUserId();
    }

    @Override
    public <T>AppResult<T> asAccount(String account, java.util.function.Supplier<AppResult<T>> operation) {
        return scope.run(account, operation);
    }

    @Override
    public Runnable subscribeAccount(Runnable changed) {
        java.util.concurrent.atomic.AtomicReference<String> previous = new java.util.concurrent.atomic.AtomicReference<>(accountId());
        AuthSessionManager.SessionObserver observer = (session)->{
            String id = session.getAccountRef().getUserId();
            if (!Objects.equals(previous.getAndSet(id), id)) changed.run();
        };
        auth.addObserver(observer);
        return ()->auth.removeObserver(observer);
    }

    private static String id(String id) {
        return ContractIds.requireValidId("id", id);
    }

    private static String path(String id) {
        return "/api/v1/places/" + id(id);
    }

    @Override
    public AppResult<JsonObject> reviews(String placeId, String cursor) {
        String account = accountId();
        long generation = cache.switchAccount(account);
        String suffix = "/reviews?limit=20" + (cursor == null ? "" : "&cursor=" + encode(cursor));
        AppResult<JsonObject> result = checked(json("GET", path(placeId) + suffix, null, null, false, null), data -> PlacesPayloadValidator.reviews(data, placeId));
        if (cursor == null && result.getState() == AppResult.State.SUCCESS) cache.put(account, generation, placeId, result.getData(), System.currentTimeMillis());
        if (cursor == null && result.getState() == AppResult.State.OFFLINE) {
            JsonObject old = cache.get(account, placeId, System.currentTimeMillis());
            if (old != null) return AppResult.stale(old, resources.getString(R.string.rw_reviews_cached));
        }
        return result;
    }

    @Override
    public AppResult<JsonObject> mine(String placeId) {
        String account = accountId();
        return checked(json("GET", path(placeId) + "/reviews/mine", null, null, true, null), data -> PlacesPayloadValidator.mine(data, placeId, account));
    }

    @Override
    public AppResult<JsonObject> save(String placeId, int rating, String comment, String key) {
        String account = accountId();
        JsonObject b = new JsonObject();
        b.addProperty("rating", rating);
        b.addProperty("comment", comment);
        AppResult<JsonObject> r = checked(json("PUT", path(placeId) + "/reviews/mine", b, key, true, null), data -> PlacesPayloadValidator.savedReview(data, placeId, account));
        if (r.hasData()) cache.clear();
        return r;
    }

    @Override
    public AppResult<JsonObject> delete(String placeId, String reviewId, String key) {
        AppResult<JsonObject> r = checked(json("DELETE", path(placeId) + "/reviews/" + id(reviewId), null, key, true, null), PlacesPayloadValidator::deleted);
        if (r.hasData()) cache.clear();
        return r;
    }

    @Override
    public AppResult<JsonObject> report(String kind, String targetId, String reason, String key) {
        if (!"review".equals(kind) && !"photo".equals(kind)) throw new IllegalArgumentException("Invalid report kind");
        JsonObject b = new JsonObject();
        b.addProperty("reason", reason);
        return json("POST", "/api/v1/places/reports/" + kind + "/" + id(targetId), b, key, true, null);
    }

    @Override
    public AppResult<JsonObject> photos(String placeId, String cursor) {
        return checked(json("GET", path(placeId) + "/photos?limit=20" + (cursor == null ? "" : "&cursor=" + encode(cursor)), null, null, false, null), PlacesPayloadValidator::photos);
    }

    @Override
    public AppResult<JsonObject> upload(String placeId, byte[] png, String alt, String license, String key) {
        if (png.length > 2 * 1024 * 1024) return AppResult.error(resources.getString(R.string.rw_reviews_photo_large), "media_too_large", false);
        Map<String, String> headers = new HashMap<>();
        headers.put("X-Photo-Description", encode(alt));
        headers.put("X-Photo-License", license);
        return checked(request("POST", path(placeId) + "/photos", png, key, true, "image/png", headers, false), (data)->PlacesPayloadValidator.photo(data.getAsJsonObject("photo")));
    }

    private AppResult<JsonObject> checked(AppResult<JsonObject> result, java.util.function.Consumer<JsonObject> validate) {
        if (result.hasData()) try {
            validate.accept(result.getData());
        } catch (RuntimeException error) {
            return AppResult.error(resources.getString(R.string.rw_reviews_response_error), "places_payload", false);
        }
        return result;
    }

    @Override
    public AppResult<byte[]> thumbnail(String mediaId) {
        return request("GET", "/api/v1/places/media/" + id(mediaId) + "/thumbnail", null, null, false, null, null, true);
    }

    @Override
    public AppResult<JsonObject> deletePhoto(String mediaId, String key) {
        return json("DELETE", "/api/v1/places/media/" + id(mediaId), null, key, true, null);
    }

    @Override
    public AppResult<JsonObject> correction(String placeId, String details, String duplicateOf, String key) {
        JsonObject b = new JsonObject();
        b.addProperty("details", details);
        b.addProperty("kind", duplicateOf == null ? "correction" : "duplicate");
        b.addProperty("duplicateOf", duplicateOf == null ? null : id(duplicateOf));
        return json("POST", path(placeId) + "/corrections", b, key, true, null);
    }

    private AppResult<JsonObject> json(String method, String path, JsonObject body, String key, boolean required, Map<String, String> headers) {
        return request(method, path, body == null ? null : body.toString().getBytes(StandardCharsets.UTF_8), key, required, "application/json", headers, false);
    }

    @SuppressWarnings("unchecked")
    private <T>AppResult<T> request(String method, String path, byte[] body, String key, boolean required, String mime, Map<String, String> headers, boolean binary) {
        String account = accountId();
        String session = auth.getCurrentAccountRef().getSessionContextId();
        if (!scope.matches()) return AppResult.canceled();
        String token = null;
        if (!auth.getCurrentAccountRef().isGuest()) {
            AppResult<String> fresh = auth.ensureFreshAccessToken(System.currentTimeMillis());
            if (fresh.getState() != AppResult.State.SUCCESS) return (AppResult<T>)fresh;
            token = fresh.getData();
        } else if (required) return AppResult.unauthorized(resources.getString(R.string.rw_reviews_signin));
        if (!scope.matches() || !account.equals(accountId()) || !Objects.equals(session, auth.getCurrentAccountRef().getSessionContextId())) return AppResult.canceled();
        HttpURLConnection connection = null;
        try {
            if (Thread.currentThread().isInterrupted()) return AppResult.canceled();
            connection = (HttpURLConnection)new URL(endpoint.endpointUrl(path)).openConnection();
            connection.setConnectTimeout(7000);
            connection.setReadTimeout(10000);
            connection.setInstanceFollowRedirects(false);
            connection.setRequestMethod(method);
            if (token != null) connection.setRequestProperty("Authorization", "Bearer " + token);
            if (key != null) connection.setRequestProperty("Idempotency-Key", key);
            if (headers != null) for (Map.Entry<String, String> e : headers.entrySet()) connection.setRequestProperty(e.getKey(), e.getValue());
            if (body != null) {
                connection.setDoOutput(true);
                connection.setRequestProperty("Content-Type", mime);
                connection.setFixedLengthStreamingMode(body.length);
                try (OutputStream out = connection.getOutputStream();) {
                    out.write(body);
                }
            }
            int status = connection.getResponseCode();
            byte[] raw = read(connection, status, binary ? 2 * 1024 * 1024 : 512 * 1024);
            if (!account.equals(accountId()) || !Objects.equals(session, auth.getCurrentAccountRef().getSessionContextId())) return AppResult.canceled();
            if (binary && status == 200) {
                if (!"image/png".equals(connection.getContentType()) || !PlacesPayloadValidator.boundedThumbnail(raw)) return AppResult.error(resources.getString(R.string.rw_reviews_media_type), "media_type", false);
                return AppResult.success((T)raw);
            }
            String response = new String(raw, StandardCharsets.UTF_8);
            return (AppResult<T>)ApiEnvelopeParser.parse(status, response, (data)->{
                JsonObject value = data.getAsJsonObject().deepCopy();
                JsonObject envelope = JsonParser.parseString(response).getAsJsonObject();
                if (envelope.has("meta") && envelope.getAsJsonObject("meta").has("nextCursor")) value.add("nextCursor", envelope.getAsJsonObject("meta").get("nextCursor"));
                return value;
            });
        } catch (IOException e) {
            if (!scope.matches() || !account.equals(accountId()) || !Objects.equals(session, auth.getCurrentAccountRef().getSessionContextId())) return AppResult.canceled();
            return AppResult.offline(null, resources.getString(R.string.rw_reviews_offline));
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private static byte[] read(HttpURLConnection c, int status, int max) throws IOException {
        InputStream stream = status >= 400 ? c.getErrorStream() : c.getInputStream();
        if (stream == null) return new byte[0];
        try (InputStream in = stream;
ByteArrayOutputStream out = new ByteArrayOutputStream();) {
                byte[] b = new byte[8192];
                int n;
                while ((n = in.read(b)) != -1) {
                    if (out.size() + n > max) throw new IOException("Response exceeds bound");
                    out.write(b, 0, n);
                }
                return out.toByteArray();
            }
        }

        private static String encode(String s) {
            try {
                return URLEncoder.encode(s, "UTF-8");
            } catch (UnsupportedEncodingException e) {
                throw new AssertionError(e);
            }
        }
    }
