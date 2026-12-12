package com.example.julang.rework.community;

import android.content.res.AssetManager;

import androidx.annotation.Nullable;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UnsupportedEncodingException;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Read-only local corpus backed by {@code assets/rework/community/community_seed_v1.json}.
 * Lazily parses the bundled seed dataset on a worker thread when the live backend is unreachable
 * so community discussions from multiple accounts remain browsable.
 */
public final class BundledCommunitySeedStore {
    public static final String ASSET_PATH = "rework/community/community_seed_v1.json";
    private static final int DEFAULT_LIMIT = 20;
    private static final int MAX_LIMIT = 20;
    private static final String POLICY_TEXT =
            "Hormati sesama. Bagikan pengalaman dengan jujur. Jangan kirim data pribadi, spam, "
                    + "ancaman, atau konten ilegal. Tandai tempat melalui direktori. "
                    + "Laporkan pelanggaran; suara turun tidak menghapus diskusi. "
                    + "Keputusan moderasi dapat diajukan banding.";

    private interface JsonSupplier {
        @Nullable
        String load() throws IOException;
    }

    private static final class SeedUser {
        final String id;
        final String username;
        final String displayName;
        final String bio;

        SeedUser(String id, String username, String displayName, String bio) {
            this.id = id;
            this.username = username;
            this.displayName = displayName;
            this.bio = bio;
        }
    }

    private static final class SeedItem {
        final String id;
        final String threadId;
        @Nullable final String parentId;
        final String authorUserId;
        final String authorDisplayName;
        final String title;
        final String body;
        final String kind;
        final String community;
        final String visibility;
        final long createdAtEpochMs;
        final long updatedAtEpochMs;
        final List<String> placeIds;
        final int upvotes;
        final int downvotes;
        final int score;
        int commentCount;

        SeedItem(
                String id,
                String threadId,
                @Nullable String parentId,
                String authorUserId,
                String authorDisplayName,
                String title,
                String body,
                String kind,
                String community,
                String visibility,
                long createdAtEpochMs,
                long updatedAtEpochMs,
                List<String> placeIds,
                int upvotes,
                int downvotes) {
            this.id = id;
            this.threadId = threadId;
            this.parentId = parentId;
            this.authorUserId = authorUserId;
            this.authorDisplayName = authorDisplayName;
            this.title = title;
            this.body = body;
            this.kind = kind;
            this.community = community;
            this.visibility = visibility;
            this.createdAtEpochMs = createdAtEpochMs;
            this.updatedAtEpochMs = updatedAtEpochMs;
            this.placeIds = placeIds;
            this.upvotes = upvotes;
            this.downvotes = downvotes;
            this.score = upvotes - downvotes;
        }
    }

    private static final class Corpus {
        final long generatedAtEpochMs;
        final Map<String, SeedUser> usersById;
        final Map<String, SeedUser> usersByUsername;
        final List<SeedItem> threads;
        final Map<String, SeedItem> contentById;
        final Map<String, List<SeedItem>> commentsByThread;

        Corpus(
                long generatedAtEpochMs,
                Map<String, SeedUser> usersById,
                Map<String, SeedUser> usersByUsername,
                List<SeedItem> threads,
                Map<String, SeedItem> contentById,
                Map<String, List<SeedItem>> commentsByThread) {
            this.generatedAtEpochMs = generatedAtEpochMs;
            this.usersById = usersById;
            this.usersByUsername = usersByUsername;
            this.threads = threads;
            this.contentById = contentById;
            this.commentsByThread = commentsByThread;
        }
    }

    private final JsonSupplier supplier;
    private final Gson gson = new Gson();
    private volatile boolean loadAttempted;
    @Nullable private volatile Corpus cachedCorpus;

    private BundledCommunitySeedStore(JsonSupplier supplier) {
        this.supplier = supplier;
    }

    @Nullable
    public static BundledCommunitySeedStore fromAssets(@Nullable AssetManager assets) {
        if (assets == null) return null;
        return new BundledCommunitySeedStore(() -> {
            try (InputStream stream = assets.open(ASSET_PATH)) {
                return readUtf8(stream);
            }
        });
    }

    @Nullable
    public static BundledCommunitySeedStore fromJson(@Nullable String rawJson) {
        if (rawJson == null || rawJson.trim().isEmpty()) return null;
        return new BundledCommunitySeedStore(() -> rawJson);
    }

    @Nullable
    public static BundledCommunitySeedStore fromInputStream(@Nullable InputStream stream) {
        if (stream == null) return null;
        try {
            String raw = readUtf8(stream);
            return fromJson(raw);
        } catch (IOException e) {
            return null;
        }
    }

    @Nullable
    private Corpus getCorpus() {
        if (loadAttempted) return cachedCorpus;
        synchronized (this) {
            if (loadAttempted) return cachedCorpus;
            loadAttempted = true;
            try {
                String raw = supplier.load();
                if (raw != null && !raw.trim().isEmpty()) {
                    cachedCorpus = parseCorpus(raw);
                }
            } catch (Exception ignored) {
                cachedCorpus = null;
            }
            return cachedCorpus;
        }
    }

    @Nullable
    public CommunityApi.Response handleGet(String account, String path) {
        Corpus corpus = getCorpus();
        if (corpus == null || path == null || path.isEmpty()) return null;

        URI uri;
        try {
            uri = URI.create(path);
        } catch (IllegalArgumentException e) {
            return errorResponse(400, "VALIDATION_ERROR", "Permintaan tidak valid");
        }

        String rawPath = uri.getRawPath();
        if (rawPath == null) return null;
        String normalizedPath = rawPath.startsWith("/public/")
                ? rawPath.substring("/public".length())
                : rawPath;
        Map<String, String> query = parseQuery(uri.getRawQuery());

        if ("/threads".equals(normalizedPath)) {
            return handleThreads(corpus, query);
        }
        if (normalizedPath.startsWith("/content/")) {
            String rest = normalizedPath.substring("/content/".length());
            if (!rest.isEmpty() && !rest.contains("/")) {
                return handleContentDetail(corpus, rest);
            }
            return null;
        }
        if (normalizedPath.startsWith("/threads/") && normalizedPath.endsWith("/comments")) {
            String tid = normalizedPath.substring(
                    "/threads/".length(),
                    normalizedPath.length() - "/comments".length());
            if (!tid.isEmpty() && !tid.contains("/")) {
                return handleComments(corpus, tid, query);
            }
            return null;
        }
        if ("/policy".equals(normalizedPath)) {
            JsonObject data = new JsonObject();
            data.addProperty("version", "community-v1");
            data.addProperty("text", POLICY_TEXT);
            return okResponse(data);
        }
        if ("/mine".equals(normalizedPath) || "/blocks".equals(normalizedPath)) {
            JsonObject data = new JsonObject();
            data.add("items", new JsonArray());
            data.add("nextCursor", com.google.gson.JsonNull.INSTANCE);
            return okResponse(data);
        }
        return null;
    }

    @Nullable
    public CommunityApi.Response fetchPublicUser(String userId) {
        Corpus corpus = getCorpus();
        if (corpus == null || userId == null || userId.trim().isEmpty()) return null;
        String key = userId.trim();
        SeedUser user = corpus.usersById.get(key);
        if (user == null) {
            user = corpus.usersByUsername.get(key.toLowerCase(Locale.ROOT));
        }
        if (user == null) {
            return errorResponse(404, "NOT_FOUND", "Pengguna tidak ditemukan");
        }
        JsonObject profile = new JsonObject();
        profile.addProperty("userId", user.id);
        profile.addProperty("username", user.username);
        profile.addProperty("displayName", user.displayName);
        profile.addProperty("bio", user.bio);
        profile.add("avatarUrl", com.google.gson.JsonNull.INSTANCE);

        JsonObject data = new JsonObject();
        data.add("user", profile);
        return okResponse(data);
    }

    private CommunityApi.Response handleThreads(Corpus corpus, Map<String, String> query) {
        String searchText = query.getOrDefault("q", "").trim().toLowerCase(Locale.ROOT);
        String communityFilter = query.getOrDefault("community", "").trim();
        String placeFilter = query.getOrDefault("placeId", "").trim();
        String kindFilter = query.getOrDefault("kind", "").trim();
        boolean savedOnly = "true".equalsIgnoreCase(query.getOrDefault("saved", "false"));
        String order = query.getOrDefault("order", "NEWEST").trim().toUpperCase(Locale.ROOT);
        int limit = parseIntBounded(query.get("limit"), DEFAULT_LIMIT, 1, MAX_LIMIT);
        int offset = parseIntBounded(query.get("cursor"), 0, 0, Integer.MAX_VALUE);

        List<SeedItem> filtered = new ArrayList<>();
        if (!savedOnly) {
            for (SeedItem item : corpus.threads) {
                if (!kindFilter.isEmpty() && !kindFilter.equalsIgnoreCase(item.kind)) continue;
                if (!placeFilter.isEmpty() && !item.placeIds.contains(placeFilter)) continue;
                if (!communityFilter.isEmpty() && !matchesCommunity(item, communityFilter)) continue;
                if (!searchText.isEmpty()) {
                    String haystack = (item.title + "\n" + item.body + "\n" + item.authorDisplayName)
                            .toLowerCase(Locale.ROOT);
                    if (!haystack.contains(searchText)) continue;
                }
                filtered.add(item);
            }
        }

        sortItems(filtered, order, Math.max(System.currentTimeMillis(), corpus.generatedAtEpochMs));
        return paginate(filtered, offset, limit);
    }

    private CommunityApi.Response handleContentDetail(Corpus corpus, String contentId) {
        SeedItem item = corpus.contentById.get(contentId);
        if (item == null) {
            return errorResponse(404, "NOT_FOUND", "Diskusi tidak tersedia");
        }
        return okResponse(toContentJson(item));
    }

    private CommunityApi.Response handleComments(Corpus corpus, String threadId, Map<String, String> query) {
        SeedItem root = corpus.contentById.get(threadId);
        if (root == null || !root.id.equals(root.threadId)) {
            return errorResponse(404, "NOT_FOUND", "Diskusi tidak tersedia");
        }
        String order = query.getOrDefault("order", "OLDEST").trim().toUpperCase(Locale.ROOT);
        int limit = parseIntBounded(query.get("limit"), DEFAULT_LIMIT, 1, MAX_LIMIT);
        int offset = parseIntBounded(query.get("cursor"), 0, 0, Integer.MAX_VALUE);

        List<SeedItem> comments = corpus.commentsByThread.get(threadId);
        List<SeedItem> sorted = comments == null ? new ArrayList<>() : new ArrayList<>(comments);
        sortItems(sorted, order, Math.max(System.currentTimeMillis(), corpus.generatedAtEpochMs));
        return paginate(sorted, offset, limit);
    }

    private CommunityApi.Response paginate(List<SeedItem> items, int offset, int limit) {
        int start = Math.min(offset, items.size());
        int end = Math.min(start + limit, items.size());

        JsonArray arr = new JsonArray();
        for (int i = start; i < end; i++) {
            arr.add(toContentJson(items.get(i)));
        }

        JsonObject data = new JsonObject();
        data.add("items", arr);
        if (end < items.size()) {
            data.addProperty("nextCursor", String.valueOf(end));
        } else {
            data.add("nextCursor", com.google.gson.JsonNull.INSTANCE);
        }
        return okResponse(data);
    }

    private static boolean matchesCommunity(SeedItem item, String communityFilter) {
        if (communityFilter.equals(item.community)) return true;
        if (communityFilter.startsWith("place_")) {
            for (String placeId : item.placeIds) {
                try {
                    if (communityFilter.equals(CommunityRules.placeCommunity(placeId))) {
                        return true;
                    }
                } catch (IllegalArgumentException ignored) {
                }
            }
        }
        return false;
    }

    private static void sortItems(List<SeedItem> items, String order, long nowMs) {
        Comparator<SeedItem> cmp;
        switch (order) {
            case "OLDEST":
                cmp = (a, b) -> {
                    int t = Long.compare(a.createdAtEpochMs, b.createdAtEpochMs);
                    return t != 0 ? t : a.id.compareTo(b.id);
                };
                break;
            case "BEST":
                cmp = (a, b) -> {
                    int s = Integer.compare(b.score, a.score);
                    if (s != 0) return s;
                    int t = Long.compare(b.createdAtEpochMs, a.createdAtEpochMs);
                    return t != 0 ? t : b.id.compareTo(a.id);
                };
                break;
            case "HOT":
                cmp = (a, b) -> {
                    double ha = hotScore(a, nowMs);
                    double hb = hotScore(b, nowMs);
                    int h = Double.compare(hb, ha);
                    return h != 0 ? h : Long.compare(b.createdAtEpochMs, a.createdAtEpochMs);
                };
                break;
            case "CONTROVERSIAL":
                cmp = (a, b) -> {
                    int ca = (a.upvotes + a.downvotes) - Math.abs(a.upvotes - a.downvotes);
                    int cb = (b.upvotes + b.downvotes) - Math.abs(b.upvotes - b.downvotes);
                    int c = Integer.compare(cb, ca);
                    if (c != 0) return c;
                    int cc = Integer.compare(b.commentCount, a.commentCount);
                    return cc != 0 ? cc : Long.compare(b.createdAtEpochMs, a.createdAtEpochMs);
                };
                break;
            case "NEWEST":
            default:
                cmp = (a, b) -> {
                    int t = Long.compare(b.createdAtEpochMs, a.createdAtEpochMs);
                    return t != 0 ? t : b.id.compareTo(a.id);
                };
                break;
        }
        Collections.sort(items, cmp);
    }

    private static double hotScore(SeedItem item, long nowMs) {
        double ageHours = Math.max(1.0, (nowMs - item.createdAtEpochMs) / 3600000.0);
        return (item.score + item.commentCount * 0.5) / Math.pow(ageHours + 2.0, 1.3);
    }

    private JsonObject toContentJson(SeedItem item) {
        JsonObject o = new JsonObject();
        o.addProperty("id", item.id);
        o.addProperty("threadId", item.threadId);
        if (item.parentId != null) {
            o.addProperty("parentId", item.parentId);
        } else {
            o.add("parentId", com.google.gson.JsonNull.INSTANCE);
        }
        o.addProperty("authorUserId", item.authorUserId);
        o.addProperty("authorDisplayName", item.authorDisplayName);
        o.add("authorAvatarUrl", com.google.gson.JsonNull.INSTANCE);
        o.addProperty("title", item.title);
        o.addProperty("body", item.body);
        o.addProperty("kind", item.kind);
        o.addProperty("community", item.community);
        o.addProperty("visibility", item.visibility);
        o.addProperty("state", "ACTIVE");
        o.addProperty("approval", "APPROVED");
        o.addProperty("revision", 1);
        o.addProperty("createdAtEpochMs", item.createdAtEpochMs);
        o.addProperty("updatedAtEpochMs", item.updatedAtEpochMs);

        JsonArray places = new JsonArray();
        for (String p : item.placeIds) places.add(p);
        o.add("placeIds", places);
        o.add("mediaIds", new JsonArray());
        o.add("mediaUrls", new JsonArray());
        o.addProperty("score", item.score);
        o.addProperty("upvotes", item.upvotes);
        o.addProperty("downvotes", item.downvotes);
        o.addProperty("commentCount", item.commentCount);
        o.addProperty("myVote", 0);
        o.addProperty("saved", false);
        o.addProperty("hidden", false);
        return o;
    }

    private CommunityApi.Response okResponse(JsonElement data) {
        JsonObject envelope = new JsonObject();
        envelope.addProperty("ok", true);
        envelope.addProperty("contractVersion", "v1");
        envelope.add("data", data);
        return new CommunityApi.Response(200, gson.toJson(envelope));
    }

    private CommunityApi.Response errorResponse(int status, String code, String message) {
        JsonObject err = new JsonObject();
        err.addProperty("code", code);
        err.addProperty("message", message);
        JsonObject envelope = new JsonObject();
        envelope.addProperty("ok", false);
        envelope.addProperty("contractVersion", "v1");
        envelope.add("error", err);
        return new CommunityApi.Response(status, gson.toJson(envelope));
    }

    private static Corpus parseCorpus(String rawJson) {
        JsonObject root = JsonParser.parseString(rawJson).getAsJsonObject();
        long generatedAt = root.has("generatedAtEpochMs") && !root.get("generatedAtEpochMs").isJsonNull()
                ? root.get("generatedAtEpochMs").getAsLong()
                : System.currentTimeMillis();

        Map<String, SeedUser> usersById = new HashMap<>();
        Map<String, SeedUser> usersByUsername = new HashMap<>();
        if (root.has("users") && root.get("users").isJsonArray()) {
            for (JsonElement el : root.getAsJsonArray("users")) {
                JsonObject u = el.getAsJsonObject();
                String id = str(u, "id", "");
                String username = str(u, "username", id);
                String displayName = str(u, "displayName", username);
                String bio = str(u, "bio", "");
                if (id.isEmpty()) continue;
                SeedUser user = new SeedUser(id, username, displayName, bio);
                usersById.put(id, user);
                usersByUsername.put(username.toLowerCase(Locale.ROOT), user);
            }
        }

        List<SeedItem> threads = new ArrayList<>();
        Map<String, SeedItem> contentById = new LinkedHashMap<>();
        Map<String, List<SeedItem>> commentsByThread = new HashMap<>();

        if (root.has("threads") && root.get("threads").isJsonArray()) {
            for (JsonElement el : root.getAsJsonArray("threads")) {
                JsonObject t = el.getAsJsonObject();
                String id = str(t, "id", "");
                String authorId = str(t, "authorUserId", "");
                if (id.isEmpty() || authorId.isEmpty()) continue;
                SeedUser author = usersById.get(authorId);
                String authorName = author != null ? author.displayName : "Penjelajah";
                int[] votes = countVotes(t);
                long created = t.has("createdAtEpochMs") ? t.get("createdAtEpochMs").getAsLong() : generatedAt;
                long updated = t.has("updatedAtEpochMs") ? t.get("updatedAtEpochMs").getAsLong() : created;

                SeedItem item = new SeedItem(
                        id,
                        id,
                        null,
                        authorId,
                        authorName,
                        str(t, "title", ""),
                        str(t, "body", ""),
                        str(t, "kind", "DISCUSSION"),
                        str(t, "community", "topic_wisata"),
                        str(t, "visibility", "PUBLIC"),
                        created,
                        Math.max(created, updated),
                        stringList(t, "placeIds"),
                        votes[0],
                        votes[1]);
                threads.add(item);
                contentById.put(id, item);
            }
        }

        if (root.has("comments") && root.get("comments").isJsonArray()) {
            for (JsonElement el : root.getAsJsonArray("comments")) {
                JsonObject c = el.getAsJsonObject();
                String id = str(c, "id", "");
                String tid = str(c, "threadId", "");
                String authorId = str(c, "authorUserId", "");
                SeedItem parentThread = contentById.get(tid);
                if (id.isEmpty() || parentThread == null || authorId.isEmpty()) continue;

                String rawParent = (c.has("parentId") && !c.get("parentId").isJsonNull())
                        ? c.get("parentId").getAsString()
                        : null;
                String normalizedParent = (rawParent == null || rawParent.isEmpty() || tid.equals(rawParent))
                        ? null
                        : rawParent;

                SeedUser author = usersById.get(authorId);
                String authorName = author != null ? author.displayName : "Penjelajah";
                int[] votes = countVotes(c);
                long created = c.has("createdAtEpochMs") ? c.get("createdAtEpochMs").getAsLong() : generatedAt;
                long updated = c.has("updatedAtEpochMs") ? c.get("updatedAtEpochMs").getAsLong() : created;

                SeedItem item = new SeedItem(
                        id,
                        tid,
                        normalizedParent,
                        authorId,
                        authorName,
                        "",
                        str(c, "body", ""),
                        parentThread.kind,
                        parentThread.community,
                        parentThread.visibility,
                        created,
                        Math.max(created, updated),
                        stringList(c, "placeIds"),
                        votes[0],
                        votes[1]);
                contentById.put(id, item);
                commentsByThread.computeIfAbsent(tid, k -> new ArrayList<>()).add(item);
                parentThread.commentCount++;
            }
        }

        // Compute direct child reply counts on comments
        for (List<SeedItem> list : commentsByThread.values()) {
            for (SeedItem c : list) {
                if (c.parentId != null) {
                    SeedItem parentComment = contentById.get(c.parentId);
                    if (parentComment != null) {
                        parentComment.commentCount++;
                    }
                }
            }
        }

        return new Corpus(generatedAt, usersById, usersByUsername, threads, contentById, commentsByThread);
    }

    private static int[] countVotes(JsonObject obj) {
        int up = 0;
        int down = 0;
        if (obj.has("votes") && obj.get("votes").isJsonArray()) {
            for (JsonElement ve : obj.getAsJsonArray("votes")) {
                if (ve.isJsonObject() && ve.getAsJsonObject().has("value")) {
                    int val = ve.getAsJsonObject().get("value").getAsInt();
                    if (val > 0) up++;
                    else if (val < 0) down++;
                }
            }
        }
        return new int[]{up, down};
    }

    private static List<String> stringList(JsonObject obj, String key) {
        List<String> out = new ArrayList<>();
        if (obj.has(key) && obj.get(key).isJsonArray()) {
            for (JsonElement e : obj.getAsJsonArray(key)) {
                if (e != null && !e.isJsonNull()) {
                    out.add(e.getAsString());
                }
            }
        }
        return out;
    }

    private static String str(JsonObject obj, String key, String fallback) {
        if (!obj.has(key) || obj.get(key).isJsonNull()) return fallback;
        return obj.get(key).getAsString();
    }

    private static Map<String, String> parseQuery(@Nullable String rawQuery) {
        Map<String, String> params = new HashMap<>();
        if (rawQuery == null || rawQuery.isEmpty()) return params;
        for (String pair : rawQuery.split("&")) {
            if (pair.isEmpty()) continue;
            int eq = pair.indexOf('=');
            String key = eq >= 0 ? pair.substring(0, eq) : pair;
            String val = eq >= 0 ? pair.substring(eq + 1) : "";
            params.put(urlDecode(key), urlDecode(val));
        }
        return params;
    }

    private static String urlDecode(String value) {
        try {
            return URLDecoder.decode(value, StandardCharsets.UTF_8.name());
        } catch (UnsupportedEncodingException | IllegalArgumentException e) {
            return value;
        }
    }

    private static int parseIntBounded(@Nullable String raw, int fallback, int min, int max) {
        if (raw == null || raw.isEmpty()) return fallback;
        try {
            int parsed = Integer.parseInt(raw);
            return Math.max(min, Math.min(max, parsed));
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static String readUtf8(InputStream stream) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = stream.read(buf)) != -1) {
            out.write(buf, 0, n);
        }
        return out.toString(StandardCharsets.UTF_8.name());
    }
}
