package com.example.julang.rework.map;

import com.example.julang.rework.core.contracts.AppResult;
import com.example.julang.rework.core.contracts.DataProvenance;
import com.example.julang.rework.core.contracts.PlaceRef;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.LongSupplier;

/**
 * Explicit-submit geocoding for arbitrary locations on the map.
 *
 * <p>This service intentionally never runs keystroke-by-keystroke autocomplete. The map calls it
 * only after the user submits a search, which keeps public Nominatim traffic within its occasional
 * direct-search policy. Results are cached per query and requests are spaced at least one second
 * apart.</p>
 */
public final class LocationSearchService {

    public static final String NOMINATIM_SEARCH_URL =
            "https://nominatim.openstreetmap.org/search";
    public static final long MIN_REQUEST_INTERVAL_MS = 1100L;
    public static final int MAX_RESULTS = 6;

    public interface Transport {
        String get(String url) throws IOException;
    }

    private final Transport transport;
    private final LongSupplier clockMs;
    private final long minIntervalMs;

    private long lastRequestAtMs;
    private String lastQuery = "";
    private AppResult<List<CanonicalPlaceSearchEngine.SearchHit>> lastResult;

    public LocationSearchService(Transport transport, LongSupplier clockMs) {
        this(transport, clockMs, MIN_REQUEST_INTERVAL_MS);
    }

    public LocationSearchService(Transport transport, LongSupplier clockMs, long minIntervalMs) {
        this.transport = Objects.requireNonNull(transport, "transport");
        this.clockMs = Objects.requireNonNull(clockMs, "clockMs");
        this.minIntervalMs = Math.max(0L, minIntervalMs);
    }

    public synchronized AppResult<List<CanonicalPlaceSearchEngine.SearchHit>> search(
            String rawQuery,
            Double userLat,
            Double userLng) {
        String query = rawQuery == null ? "" : rawQuery.trim();
        if (query.length() < 2) {
            return AppResult.empty("Ketik minimal 2 karakter untuk mencari lokasi.");
        }
        if (query.equals(lastQuery) && lastResult != null) {
            return lastResult;
        }

        waitForRateLimit();
        AppResult<List<CanonicalPlaceSearchEngine.SearchHit>> result;
        try {
            result = parseResponse(
                    transport.get(buildRequestUrl(query, userLat, userLng)), userLat, userLng);
        } catch (IOException e) {
            result = AppResult.offline(null,
                    "Pencarian lokasi membutuhkan koneksi internet. Hasil lokal tetap tersedia.");
        } catch (RuntimeException e) {
            result = AppResult.error("Gagal membaca hasil pencarian lokasi.",
                    e.getMessage(), true);
        }
        if (result.getState() == AppResult.State.SUCCESS
                || result.getState() == AppResult.State.EMPTY) {
            lastQuery = query;
            lastResult = result;
        }
        return result;
    }

    public static String buildRequestUrl(String rawQuery) {
        String query = rawQuery == null ? "" : rawQuery.trim();
        String encoded;
        try {
            encoded = URLEncoder.encode(query, StandardCharsets.UTF_8.name());
        } catch (java.io.UnsupportedEncodingException e) {
            throw new IllegalStateException("UTF-8 is unavailable", e);
        }
        return NOMINATIM_SEARCH_URL
                + "?format=jsonv2&addressdetails=1&dedupe=1&limit=" + MAX_RESULTS
                + "&accept-language=id&q=" + encoded;
    }

    public static String buildRequestUrl(String rawQuery, Double userLat, Double userLng) {
        String base = buildRequestUrl(rawQuery);
        if (userLat == null || userLng == null
                || !MapGeoMath.isValidCoordinate(userLat, userLng)) {
            return base;
        }
        double delta = 0.35;
        String viewbox = String.format(Locale.US, "%.4f,%.4f,%.4f,%.4f",
                userLng - delta, userLat + delta, userLng + delta, userLat - delta);
        return base + "&viewbox=" + viewbox + "&bounded=0";
    }

    public static AppResult<List<CanonicalPlaceSearchEngine.SearchHit>> parseResponse(
            String rawJson,
            Double userLat,
            Double userLng) {
        if (rawJson == null || rawJson.trim().isEmpty()) {
            return AppResult.error("Respons pencarian lokasi kosong.", "Empty geocoder payload", true);
        }

        final JsonElement root;
        try {
            root = JsonParser.parseString(rawJson);
        } catch (RuntimeException e) {
            return AppResult.error("Format hasil pencarian lokasi tidak valid.", e.getMessage(), true);
        }
        if (!root.isJsonArray()) {
            return AppResult.error("Format hasil pencarian lokasi tidak valid.",
                    "Root is not a JSON array", true);
        }

        boolean hasUserPosition = userLat != null && userLng != null
                && MapGeoMath.isValidCoordinate(userLat, userLng);
        JsonArray rows = root.getAsJsonArray();
        List<CanonicalPlaceSearchEngine.SearchHit> hits = new ArrayList<>();
        for (JsonElement row : rows) {
            if (!row.isJsonObject()) {
                continue;
            }
            try {
                JsonObject obj = row.getAsJsonObject();
                Double lat = doubleOrNull(obj, "lat");
                Double lng = doubleOrNull(obj, "lon");
                if (lat == null || lng == null
                        || !MapGeoMath.isValidCoordinate(lat, lng)
                        || (Math.abs(lat) < 1e-6 && Math.abs(lng) < 1e-6)) {
                    continue;
                }

                String displayName = stringOrNull(obj, "display_name");
                String name = stringOrNull(obj, "name");
                if (name == null) {
                    name = firstSegment(displayName);
                }
                if (name == null || name.isEmpty()) {
                    continue;
                }

                String osmType = stringOrNull(obj, "osm_type");
                String osmId = stringOrNull(obj, "osm_id");
                String placeIdValue = stringOrNull(obj, "place_id");
                String placeId = buildPlaceId(osmType, osmId, placeIdValue);
                String sourceProviderId = firstSegment(osmType) + ":" + firstSegment(osmId);
                if (sourceProviderId.endsWith(":null")) {
                    sourceProviderId = "nominatim:" + firstSegment(placeIdValue);
                }

                String region = regionFrom(obj, displayName);
                PlaceRef place = new PlaceRef(
                        placeId,
                        "osm_nominatim",
                        sourceProviderId,
                        lat,
                        lng,
                        name,
                        categoryFrom(obj),
                        region,
                        DataProvenance.PROVIDER_LIVE,
                        null,
                        null,
                        null);

                Double distanceMeters = null;
                String distanceLabel;
                if (hasUserPosition) {
                    distanceMeters = MapGeoMath.distanceMeters(
                            userLat, userLng, lat, lng);
                    distanceLabel = MapGeoMath.formatDistanceIndonesian(distanceMeters);
                } else {
                    distanceLabel = "OSM";
                }
                hits.add(new CanonicalPlaceSearchEngine.SearchHit(
                        place, name, distanceMeters, distanceLabel));
                if (hits.size() >= MAX_RESULTS) {
                    break;
                }
            } catch (RuntimeException ignored) {
                // Skip one malformed row but keep valid search results.
            }
        }

        if (hits.isEmpty()) {
            return AppResult.empty("Lokasi tidak ditemukan. Coba kata kunci lain.");
        }
        return AppResult.success(hits);
    }

    private void waitForRateLimit() {
        long now = clockMs.getAsLong();
        if (lastRequestAtMs > 0L) {
            long waitMs = minIntervalMs - (now - lastRequestAtMs);
            if (waitMs > 0L) {
                try {
                    Thread.sleep(waitMs);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return;
                }
            }
        }
        lastRequestAtMs = clockMs.getAsLong();
    }

    private static String buildPlaceId(String osmType, String osmId, String placeIdValue) {
        String type = osmType == null ? "place" : osmType.toLowerCase(Locale.ROOT);
        String identifier = osmId != null ? osmId : placeIdValue;
        if (identifier == null) {
            identifier = "unknown";
        }
        String raw = "osm_" + type + "_" + identifier;
        raw = raw.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_-]+", "_");
        if (raw.length() > 64) {
            raw = raw.substring(0, 64);
        }
        return raw;
    }

    private static String regionFrom(JsonObject obj, String displayName) {
        JsonObject address = objOrNull(obj, "address");
        if (address != null) {
            String locality = firstNonBlank(
                    stringOrNull(address, "village"),
                    stringOrNull(address, "hamlet"),
                    stringOrNull(address, "town"),
                    stringOrNull(address, "city"),
                    stringOrNull(address, "municipality"),
                    stringOrNull(address, "county"));
            String state = firstNonBlank(
                    stringOrNull(address, "state"),
                    stringOrNull(address, "region"));
            String country = stringOrNull(address, "country");

            StringBuilder region = new StringBuilder();
            if (locality != null) {
                region.append(locality);
            }
            if (state != null && !state.equalsIgnoreCase(locality)) {
                if (region.length() > 0) {
                    region.append(", ");
                }
                region.append(state);
            }
            if (region.length() == 0 && country != null) {
                region.append(country);
            }
            if (region.length() > 0) {
                return truncate(region.toString(), 90);
            }
        }

        if (displayName != null) {
            int comma = displayName.indexOf(',');
            if (comma >= 0 && comma + 1 < displayName.length()) {
                return truncate(displayName.substring(comma + 1).trim(), 90);
            }
        }
        return null;
    }

    private static String categoryFrom(JsonObject obj) {
        String type = stringOrNull(obj, "type");
        String cls = stringOrNull(obj, "class");
        String normalizedType = type == null ? "" : type.toLowerCase(Locale.ROOT);
        String normalizedClass = cls == null ? "" : cls.toLowerCase(Locale.ROOT);

        if ("place".equals(normalizedClass)) {
            return "Wilayah";
        }
        if ("highway".equals(normalizedClass)) {
            return "Jalan";
        }
        if ("tourism".equals(normalizedClass)) {
            return "Wisata";
        }
        if ("historic".equals(normalizedClass)) {
            return "Situs";
        }
        if ("natural".equals(normalizedClass)) {
            return "Alam";
        }
        if ("amenity".equals(normalizedClass)
                && ("restaurant".equals(normalizedType)
                || "cafe".equals(normalizedType)
                || "fast_food".equals(normalizedType)
                || "food_court".equals(normalizedType))) {
            return "Kuliner";
        }
        if ("shop".equals(normalizedClass)) {
            return "Toko";
        }
        return "Lokasi";
    }

    private static String firstSegment(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        int comma = trimmed.indexOf(',');
        String segment = comma >= 0 ? trimmed.substring(0, comma).trim() : trimmed;
        return segment.isEmpty() ? null : segment;
    }

    private static String firstNonBlank(String... values) {
        if (values == null) {
            return null;
        }
        for (String value : values) {
            if (value != null && !value.trim().isEmpty()) {
                return value.trim();
            }
        }
        return null;
    }

    private static String truncate(String value, int maxLength) {
        if (value == null || value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, Math.max(0, maxLength - 1)).trim() + "…";
    }

    private static JsonObject objOrNull(JsonObject obj, String key) {
        JsonElement element = obj.get(key);
        return element != null && element.isJsonObject() ? element.getAsJsonObject() : null;
    }

    private static String stringOrNull(JsonObject obj, String key) {
        JsonElement element = obj.get(key);
        if (element == null || element.isJsonNull()) {
            return null;
        }
        String value = element.getAsString().trim();
        return value.isEmpty() ? null : value;
    }

    private static Double doubleOrNull(JsonObject obj, String key) {
        JsonElement element = obj.get(key);
        if (element == null || element.isJsonNull()) {
            return null;
        }
        try {
            return element.getAsDouble();
        } catch (RuntimeException ignored) {
            return null;
        }
    }
}
