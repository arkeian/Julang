package com.example.julang.rework.weather;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Pure-Java weather JSON cache with explicit timestamp storage ([WTH007]).
 */
public final class WeatherCacheStore {

    public interface KeyValueBackend {
        String getString(String key, String defaultValue);
        long getLong(String key, long defaultValue);
        void putString(String key, String value);
        void putLong(String key, long value);
    }

    public static final class InMemoryBackend implements KeyValueBackend {
        private final Map<String, String> strings = new HashMap<>();
        private final Map<String, Long> longs = new HashMap<>();

        @Override public String getString(String key, String def) { return strings.getOrDefault(key, def); }
        @Override public long getLong(String key, long def) { return longs.getOrDefault(key, def); }
        @Override public void putString(String key, String value) { strings.put(key, value); }
        @Override public void putLong(String key, long value) { longs.put(key, value); }
    }

    public static final class CachedRecord {
        public final String openMeteoJson;
        public final String bmkgWarningJson;
        public final String areaLabel;
        public final long fetchedAtEpochMs;

        public CachedRecord(String openMeteoJson, String bmkgWarningJson, String areaLabel, long fetchedAtEpochMs) {
            this.openMeteoJson = openMeteoJson;
            this.bmkgWarningJson = bmkgWarningJson;
            this.areaLabel = areaLabel;
            this.fetchedAtEpochMs = fetchedAtEpochMs;
        }
    }

    private final KeyValueBackend backend;

    public WeatherCacheStore(KeyValueBackend backend) {
        this.backend = Objects.requireNonNull(backend, "backend");
    }

    public void save(
            CoordinatePrivacyMinimizer.MinimizedCoordinate coord,
            String openMeteoJson,
            String bmkgWarningJson,
            String areaLabel,
            long fetchedAtEpochMs) {
        String base = coord.cacheKey;
        backend.putString(base + "_json", openMeteoJson == null ? "" : openMeteoJson);
        backend.putString(base + "_bmkg", bmkgWarningJson == null ? "" : bmkgWarningJson);
        backend.putString(base + "_label", areaLabel == null ? "" : areaLabel);
        backend.putLong(base + "_at", fetchedAtEpochMs);
    }

    public CachedRecord load(CoordinatePrivacyMinimizer.MinimizedCoordinate coord) {
        String base = coord.cacheKey;
        String json = backend.getString(base + "_json", "");
        if (json == null || json.isEmpty()) {
            return null;
        }
        String bmkg = backend.getString(base + "_bmkg", "");
        String label = backend.getString(base + "_label", "");
        long at = backend.getLong(base + "_at", 0L);
        return new CachedRecord(json, bmkg, label, at);
    }
}
