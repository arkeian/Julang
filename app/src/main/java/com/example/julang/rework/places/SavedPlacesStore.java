package com.example.julang.rework.places;

import com.example.julang.rework.core.contracts.ContractIds;
import com.google.gson.*;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/** Device-only selections, never a second catalog. All I/O belongs on a worker. */
public final class SavedPlacesStore {
    public static final int MAX_BYTES = 64 * 1024;
    private static final int MAX_IDS = 512;
    public enum Status { READY, CORRUPT, UNSUPPORTED_VERSION }
    /** Adapter must commit writes atomically and exclude this private data from backups. */
    public interface Storage {
        byte[] read(String key) throws IOException;
        void write(String key, byte[] value) throws IOException;
        void delete(String key) throws IOException;
    }
    public static final class Selection {
        public final Status status;
        public final Set<String> ids;
        private Selection(Status status, Collection<String> ids) {
            this.status = status;
            this.ids = Collections.unmodifiableSet(new TreeSet<>(ids));
        }
        public List<String> missing(CanonicalPlaceRepository catalog) {
            List<String> missing = new ArrayList<>();
            for (String id : ids) if (catalog.findById(id) == null) missing.add(id);
            return Collections.unmodifiableList(missing);
        }
    }
    private final Storage storage;
    private final Map<String, AtomicLong> epochs = new ConcurrentHashMap<>();
    public SavedPlacesStore(Storage storage) { this.storage = Objects.requireNonNull(storage); }
    public Session open(String accountId) {
        String key = storageKey(accountId);
        AtomicLong epoch = epochs.computeIfAbsent(key, k -> new AtomicLong());
        return new Session(key, epoch, epoch.get());
    }
    /** Call after disabling the deleted account's UI; revokes all already-open sessions. */
    public synchronized void purgeAccount(String accountId) throws IOException {
        String key = storageKey(accountId);
        epochs.computeIfAbsent(key, k -> new AtomicLong()).incrementAndGet();
        storage.delete(key);
    }
    public final class Session implements AutoCloseable {
        private final String key;
        private final AtomicLong epoch;
        private final long started;
        private volatile boolean closed;
        private Session(String key, AtomicLong epoch, long started) {
            this.key = key; this.epoch = epoch; this.started = started;
        }
        private void check() throws IOException {
            if (closed || epoch.get() != started) throw new IOException("Saved places session expired");
        }
        public Selection load() throws IOException {
            synchronized (SavedPlacesStore.this) { check(); return decode(storage.read(key)); }
        }
        /** Explicit desired state makes a repeated retry idempotent; never toggles on disk blindly. */
        public Selection set(String id, boolean saved, CanonicalPlaceRepository catalog) throws IOException {
            ContractIds.requireValidId("place", id);
            if (saved && catalog.findById(id) == null) throw new IllegalArgumentException("Place absent from canonical catalog");
            synchronized (SavedPlacesStore.this) {
                check(); Selection old = decode(storage.read(key));
                if (old.status != Status.READY) throw new IOException("Saved places require explicit reset");
                Set<String> next = new TreeSet<>(old.ids);
                if (saved) next.add(id); else next.remove(id);
                if (next.size() > MAX_IDS) throw new IOException("Saved places capacity reached");
                if (!next.equals(old.ids)) { check(); storage.write(key, encode(next)); }
                return new Selection(Status.READY, next);
            }
        }
        /** Explicit user reset also recovers corrupt/future-version data; no silent salvage. */
        public Selection clear() throws IOException {
            synchronized (SavedPlacesStore.this) {
                check(); storage.delete(key); return new Selection(Status.READY, Collections.emptySet());
            }
        }
        @Override public void close() { closed = true; }
    }
    /** Hash even validated IDs: neither account IDs nor path fragments become filenames. */
    static String storageKey(String accountId) {
        ContractIds.requireValidId("account", accountId);
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(("julang.saved.v1\u0000" + accountId).getBytes(StandardCharsets.UTF_8));
            StringBuilder out = new StringBuilder();
            for (byte b : hash) out.append(String.format(Locale.ROOT, "%02x", b & 255));
            return out + ".json";
        } catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
    private static Selection decode(byte[] bytes) {
        if (bytes == null) return new Selection(Status.READY, Collections.emptySet());
        if (bytes.length > MAX_BYTES) return invalid(Status.CORRUPT);
        try {
            // Streaming parser rejects duplicate keys and non-string IDs instead of coercing them.
            JsonReader reader = new JsonReader(new StringReader(new String(bytes, StandardCharsets.UTF_8)));
            reader.setStrictness(Strictness.STRICT);
            reader.beginObject();
            Set<String> keys = new HashSet<>(), ids = new TreeSet<>();
            int version = -1, count = 0;
            while (reader.hasNext()) {
                String name = reader.nextName();
                if (!keys.add(name)) return invalid(Status.CORRUPT);
                if ("version".equals(name)) {
                    if (reader.peek() != JsonToken.NUMBER) return invalid(Status.CORRUPT);
                    String number = reader.nextString();
                    if (!number.matches("[0-9]{1,9}")) return invalid(Status.CORRUPT);
                    version = Integer.parseInt(number);
                } else if ("placeIds".equals(name)) {
                    reader.beginArray();
                    while (reader.hasNext()) {
                        if (++count > MAX_IDS || reader.peek() != JsonToken.STRING) return invalid(Status.CORRUPT);
                        ids.add(ContractIds.requireValidId("place", reader.nextString()));
                    }
                    reader.endArray();
                } else return invalid(Status.CORRUPT);
            }
            reader.endObject();
            if (reader.peek() != JsonToken.END_DOCUMENT || keys.size() != 2) return invalid(Status.CORRUPT);
            return version == 1 ? new Selection(Status.READY, ids) : invalid(Status.UNSUPPORTED_VERSION);
        } catch (IOException | RuntimeException e) { return invalid(Status.CORRUPT); }
    }
    private static Selection invalid(Status status) { return new Selection(status, Collections.emptySet()); }
    private static byte[] encode(Set<String> ids) {
        JsonObject root = new JsonObject(); root.addProperty("version", 1);
        JsonArray array = new JsonArray(); for (String id : ids) array.add(id);
        root.add("placeIds", array); return root.toString().getBytes(StandardCharsets.UTF_8);
    }
}
