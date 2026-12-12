package com.example.julang.rework.community;

import com.example.julang.rework.core.contracts.ContractIds;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/** Synchronous worker API. No optimistic content: pending writes remain explicit until accepted. */
public final class CommunityRepository {
    public static final int MAX_UPLOAD_BYTES = 2 * 1024 * 1024;

    public interface Session {
        Identity current();
    }

    public static final class Identity {
        public final String account, session;

        public Identity(String account, String session) {
            this.account = ContractIds.requireValidId("account", account);
            this.session = session;
        }
    }

    public static final class Result<T> {
        public final String state, code;
        public final T data;

        public Result(String state, String code, T data) {
            this.state = state;
            this.code = code;
            this.data = data;
        }
    }

    private final Session sessions;
    private final CommunityApi api;
    private final CommunityStorage storage;
    private final CommunityAccountGate gate = new CommunityAccountGate();
    private final Gson gson = new Gson();

    public CommunityRepository(Session sessions, CommunityApi api, CommunityStorage storage) {
        this.sessions = sessions;
        this.api = api;
        this.storage = storage;
    }

    public Identity current() {
        return sessions.current();
    }

    public boolean canModify(CommunityModels.Content content) {
        Identity i = current();
        return i != null && content != null && i.account.equals(content.authorUserId);
    }

    private Identity identity() {
        Identity i = current();
        gate.activate(i == null ? null : i.account, i == null ? null : i.session);
        return i;
    }

    private boolean valid(Identity i, long generation) {
        Identity now = identity();
        if (i == null) return now == null && gate.generation() == generation;
        return gate.accepts(i.account, generation);
    }

    private Result<JsonElement> load(String path) {
        return loadPublicOrAuth(path, false);
    }

    private Result<JsonElement> loadPublicOrAuth(String path, boolean allowGuestPublic) {
        Identity i = identity();
        if (i == null && !allowGuestPublic) return new Result<>("AUTH_REQUIRED", "UNAUTHORIZED", null);
        String acct = i == null ? "guest_local" : i.account;
        String sess = i == null ? null : i.session;
        String wirePath = i == null ? "/public" + path : path;
        long generation = gate.generation();
        CommunityApi.Response response = api.request(acct, sess, "GET", wirePath, null, null);
        if (!valid(i, generation)) return new Result<>("CANCELED", "ACCOUNT_CHANGED", null);
        if (response.status == 401) {
            storage.invalidate(acct);
            return new Result<>("AUTH_REQUIRED", "UNAUTHORIZED", null);
        }
        if (response.status == 0 || response.status >= 500) {
            String cached = storage.cached(acct, wirePath, System.currentTimeMillis());
            if (cached == null) return new Result<>("OFFLINE", "OFFLINE", null);
            try {
                return new Result<>("STALE", "OFFLINE", data(cached));
            } catch (RuntimeException corrupt) {
                storage.invalidate(acct);
                return new Result<>("OFFLINE", "OFFLINE", null);
            }
        }
        if (response.status != 200) {
            storage.invalidate(acct);
            return new Result<>("ERROR", errorCode(response), null);
        }
        try {
            JsonElement parsed = data(response.json);
            storage.cache(acct, wirePath, response.json, System.currentTimeMillis());
            return new Result<>("SUCCESS", null, parsed);
        } catch (RuntimeException e) {
            storage.invalidate(acct);
            return new Result<>("ERROR", "INVALID_RESPONSE", null);
        }
    }

    private JsonElement data(String raw) {
        JsonObject e = JsonParser.parseString(raw).getAsJsonObject();
        if (!e.has("contractVersion") || !"v1".equals(e.get("contractVersion").getAsString())
                || !e.get("ok").getAsBoolean() || !e.has("data") || e.get("data").isJsonNull()) {
            throw new IllegalArgumentException("Invalid envelope");
        }
        return e.get("data");
    }

    private String errorCode(CommunityApi.Response r) {
        try {
            return JsonParser.parseString(r.json).getAsJsonObject().getAsJsonObject("error").get("code").getAsString();
        } catch (RuntimeException e) {
            return "REQUEST_FAILED";
        }
    }

    public Result<CommunityModels.Page> feed(String text, String community, String place, String kind, boolean saved, String cursor, String order) {
        String path = "/threads?q=" + encode(text) + "&saved=" + saved + "&order=" + encode(order);
        if (community != null && !community.isEmpty()) path += "&community=" + ContractIds.requireValidId("community", community);
        if (place != null) path += "&placeId=" + ContractIds.requireValidId("place", place);
        if (kind != null && !kind.isEmpty()) path += "&kind=" + encode(kind);
        if (cursor != null) {
            if (!cursor.matches("[0-9]{1,16}")) throw new IllegalArgumentException("cursor");
            path += "&cursor=" + cursor;
        }
        return page(loadPublicOrAuth(path, !saved));
    }

    public Result<CommunityModels.Page> comments(String thread, String cursor) {
        if (cursor != null && !cursor.matches("[0-9]{1,16}")) throw new IllegalArgumentException("cursor");
        return page(loadPublicOrAuth("/threads/" + ContractIds.requireValidId("thread", thread)
                + "/comments?order=OLDEST" + (cursor == null ? "" : "&cursor=" + cursor), true));
    }

    private Result<CommunityModels.Page> page(Result<JsonElement> response) {
        try {
            CommunityModels.Page p = response.data == null ? null : gson.fromJson(response.data, CommunityModels.Page.class);
            if (p != null) p.validate();
            return new Result<>(response.state, response.code, p);
        } catch (RuntimeException e) {
            return new Result<>("ERROR", "INVALID_RESPONSE", null);
        }
    }

    public Result<CommunityModels.Content> detail(String id) {
        Result<JsonElement> r = loadPublicOrAuth("/content/" + ContractIds.requireValidId("content", id), true);
        try {
            CommunityModels.Content c = r.data == null ? null : gson.fromJson(r.data, CommunityModels.Content.class);
            if (c != null) c.validate();
            return new Result<>(r.state, r.code, c);
        } catch (RuntimeException e) {
            return new Result<>("ERROR", "INVALID_RESPONSE", null);
        }
    }

    public Result<JsonElement> owned(String cursor) {
        return load("/mine" + (cursor == null ? "" : "?cursor=" + encode(cursor)));
    }

    public Result<JsonElement> blocked(String cursor) {
        return load("/blocks" + (cursor == null ? "" : "?cursor=" + encode(cursor)));
    }

    public Result<JsonElement> moderation(String cursor) {
        return load("/moderation" + (cursor == null ? "" : "?cursor=" + encode(cursor)));
    }

    public Result<JsonElement> status(String id) {
        return load("/content/" + ContractIds.requireValidId("content", id) + "/status");
    }

    public String queue(String method, String path, JsonObject body) {
        return queueFor(identity(), method, path, body);
    }

    public String queueFor(Identity expected, String method, String path, JsonObject body) {
        Identity i = identity();
        if (i == null || expected == null || !i.account.equals(expected.account)
                || !java.util.Objects.equals(i.session, expected.session)) {
            throw new SecurityException("ACCOUNT_CHANGED");
        }
        validateMutation(method, path);
        String json = gson.toJson(body);
        if (json.getBytes(StandardCharsets.UTF_8).length > 8192) throw new IllegalArgumentException("PAYLOAD_TOO_LARGE");
        CommunityModels.Pending p = new CommunityModels.Pending();
        p.operationId = "op_" + UUID.randomUUID().toString().replace("-", "");
        p.method = method;
        p.path = path;
        p.json = json;
        p.state = "PENDING";
        storage.enqueue(i.account, p);
        storage.invalidate(i.account);
        return p.operationId;
    }

    public void sync() {
        Identity i = identity();
        if (i == null) return;
        long generation = gate.generation();
        for (CommunityModels.Pending p : storage.pending(i.account)) {
            if (!valid(i, generation) || !"PENDING".equals(p.state) || p.nextAttempt > System.currentTimeMillis()) break;
            validateMutation(p.method, p.path);
            CommunityApi.Response r = api.request(i.account, i.session, p.method, p.path, p.json, p.operationId);
            if (!valid(i, generation)) return;
            String state = CommunityRules.syncState(r.status);
            if ("SYNCED".equals(state)) {
                try {
                    data(r.json);
                } catch (RuntimeException e) {
                    state = "REJECTED";
                }
            }
            storage.finish(i.account, p.operationId, state, System.currentTimeMillis() + 60000);
            storage.invalidate(i.account);
            if (!"SYNCED".equals(state)) break;
        }
    }

    public List<CommunityModels.Pending> pending() {
        Identity i = identity();
        return i == null ? Collections.emptyList() : storage.pending(i.account);
    }

    public void discard(String operation) {
        Identity i = identity();
        if (i != null) storage.discard(i.account, ContractIds.requireValidId("operation", operation));
    }

    public void resumeAfterLogin() {
        Identity i = identity();
        if (i != null) {
            for (CommunityModels.Pending p : storage.pending(i.account)) {
                if ("AUTH_REQUIRED".equals(p.state)) storage.finish(i.account, p.operationId, "PENDING", 0);
            }
        }
    }

    public void saveDraftFor(Identity expected, String key, String json) {
        Identity i = identity();
        if (i != null && expected != null && i.account.equals(expected.account)
                && java.util.Objects.equals(i.session, expected.session)) {
            storage.draft(i.account, key, json);
        }
    }

    public String draft(String key) {
        Identity i = identity();
        return i == null ? null : storage.draft(i.account, key);
    }

    public void clearAccount(String account) {
        storage.clearAccount(account);
    }

    public Result<CommunityModels.MediaUpload> uploadImage(String mime, byte[] bytes) {
        Identity i = identity();
        if (i == null || !(api instanceof CommunityMediaApi)) {
            return new Result<>("AUTH_REQUIRED", "UNAUTHORIZED", null);
        }
        if (bytes == null || bytes.length == 0 || bytes.length > MAX_UPLOAD_BYTES
                || !("image/jpeg".equals(mime) || "image/png".equals(mime) || "image/webp".equals(mime))) {
            return new Result<>("ERROR", "VALIDATION_ERROR", null);
        }
        long generation = gate.generation();
        CommunityApi.Response res = ((CommunityMediaApi) api).uploadMedia(i.account, i.session, mime, bytes);
        if (!valid(i, generation)) return new Result<>("CANCELED", "ACCOUNT_CHANGED", null);
        if (res.status == 401) return new Result<>("AUTH_REQUIRED", "UNAUTHORIZED", null);
        if (res.status == 0) return new Result<>("OFFLINE", "OFFLINE", null);
        if (res.status != 201 && res.status != 200) return new Result<>("ERROR", errorCode(res), null);
        try {
            CommunityModels.MediaUpload up = gson.fromJson(data(res.json), CommunityModels.MediaUpload.class);
            if (up == null || up.id == null) return new Result<>("ERROR", "INVALID_RESPONSE", null);
            ContractIds.requireValidId("media", up.id);
            return new Result<>("SUCCESS", null, up);
        } catch (RuntimeException e) {
            return new Result<>("ERROR", "INVALID_RESPONSE", null);
        }
    }

    public Result<CommunityModels.PublicProfile> publicProfile(String userId) {
        if (!(api instanceof CommunityMediaApi)) return new Result<>("ERROR", "UNAVAILABLE", null);
        String cleanId = ContractIds.requireValidId("user", userId);
        Identity i = identity();
        long generation = gate.generation();
        CommunityApi.Response res = ((CommunityMediaApi) api).fetchPublicUser(cleanId);
        if (!valid(i, generation)) return new Result<>("CANCELED", "ACCOUNT_CHANGED", null);
        if (res.status == 0) return new Result<>("OFFLINE", "OFFLINE", null);
        if (res.status != 200) return new Result<>("ERROR", errorCode(res), null);
        try {
            JsonObject obj = data(res.json).getAsJsonObject();
            CommunityModels.PublicProfile prof = gson.fromJson(obj.get("user"), CommunityModels.PublicProfile.class);
            return new Result<>("SUCCESS", null, prof);
        } catch (RuntimeException e) {
            return new Result<>("ERROR", "INVALID_RESPONSE", null);
        }
    }

    public byte[] loadImageBytes(String relativePath) {
        if (!(api instanceof CommunityMediaApi)) return null;
        return ((CommunityMediaApi) api).downloadRelativeImage(relativePath);
    }

    public static void validateMutation(String method, String path) {
        boolean allowed = ("POST".equals(method) && (path.equals("/policy") || path.equals("/threads")
                || path.matches("/threads/[a-z][a-z0-9_-]{1,63}/comments")
                || path.matches("/content/[a-z][a-z0-9_-]{1,63}/(reports|moderation|appeals|hide)")))
                || (("PATCH".equals(method) || "PUT".equals(method) || "DELETE".equals(method))
                && path.matches("/content/[a-z][a-z0-9_-]{1,63}"))
                || ("DELETE".equals(method) && path.matches("/content/[a-z][a-z0-9_-]{1,63}/hide"))
                || ("PUT".equals(method) && (path.matches("/content/[a-z][a-z0-9_-]{1,63}/(vote|saved)")
                || path.matches("/accounts/[a-z][a-z0-9_-]{1,63}/block")));
        if (!allowed) throw new IllegalArgumentException("INVALID_OPERATION");
    }

    private static String encode(String value) {
        try {
            return URLEncoder.encode(value == null ? "" : value, "UTF-8");
        } catch (java.io.UnsupportedEncodingException e) {
            throw new AssertionError(e);
        }
    }
}
