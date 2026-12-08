package com.example.julang.rework.map;

import com.example.julang.data.CulturePlace;
import com.example.julang.data.CultureRepository;
import com.example.julang.rework.core.contracts.ContractIds;
import com.example.julang.rework.core.contracts.DataProvenance;
import com.example.julang.rework.core.contracts.PlaceRef;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Bridges existing CulturePlace / culture_places.json into canonical PlaceRef contracts ([MAP011]).
 */
public final class LegacyCulturePlaceAdapter implements PlaceCatalogSource {

    private final List<PlaceRef> places;

    public LegacyCulturePlaceAdapter(List<PlaceRef> places) {
        this.places = places == null
                ? Collections.emptyList()
                : Collections.unmodifiableList(new ArrayList<>(places));
    }

    public static LegacyCulturePlaceAdapter fromRepository(CultureRepository repository) {
        if (repository == null) {
            return new LegacyCulturePlaceAdapter(Collections.emptyList());
        }
        return fromCulturePlaces(repository.getPlaces());
    }

    public static LegacyCulturePlaceAdapter fromCulturePlaces(List<CulturePlace> source) {
        if (source == null || source.isEmpty()) {
            return new LegacyCulturePlaceAdapter(Collections.emptyList());
        }
        List<PlaceRef> refs = new ArrayList<>();
        for (CulturePlace cp : source) {
            PlaceRef ref = toPlaceRef(cp);
            if (ref != null) {
                refs.add(ref);
            }
        }
        return new LegacyCulturePlaceAdapter(refs);
    }

    public static LegacyCulturePlaceAdapter fromCultureJson(String rawJson) {
        if (rawJson == null || rawJson.trim().isEmpty()) {
            return new LegacyCulturePlaceAdapter(Collections.emptyList());
        }
        JsonArray arr = JsonParser.parseString(rawJson).getAsJsonArray();
        List<PlaceRef> refs = new ArrayList<>();
        for (JsonElement el : arr) {
            if (!el.isJsonObject()) {
                continue;
            }
            JsonObject obj = el.getAsJsonObject();
            String rawId = strOrNull(obj, "id");
            String name = strOrNull(obj, "name");
            String category = strOrNull(obj, "category");
            String region = strOrNull(obj, "region");
            Double lat = doubleOrNull(obj, "lat");
            Double lng = doubleOrNull(obj, "lng");
            if (!isUsableCoordPair(lat, lng)) {
                lat = null;
                lng = null;
            }
            String id = normalizeId(rawId, name);
            if (id == null || name == null) {
                continue;
            }
            refs.add(new PlaceRef(
                    id,
                    "julang_catalog",
                    rawId != null ? rawId : id,
                    lat,
                    lng,
                    name,
                    category != null ? category : "Budaya",
                    region,
                    DataProvenance.VERIFIED_CATALOG,
                    null,
                    null,
                    inferIndonesianTimezone(lng)));
        }
        return new LegacyCulturePlaceAdapter(refs);
    }

    public static PlaceRef toPlaceRef(CulturePlace place) {
        if (place == null) {
            return null;
        }
        String id = normalizeId(place.id, place.name);
        if (id == null) {
            return null;
        }
        Double lat = place.lat;
        Double lng = place.lng;
        if (!isUsableCoordPair(lat, lng)) {
            lat = null;
            lng = null;
        }
        return new PlaceRef(
                id,
                "julang_catalog",
                place.id == null || place.id.trim().isEmpty() ? id : place.id.trim(),
                lat,
                lng,
                place.name == null || place.name.trim().isEmpty() ? id : place.name.trim(),
                place.category == null || place.category.trim().isEmpty() ? "Budaya" : place.category.trim(),
                place.region,
                DataProvenance.VERIFIED_CATALOG,
                null,
                null,
                inferIndonesianTimezone(lng));
    }

    @Override
    public List<PlaceRef> listAll() {
        return places;
    }

    private static boolean isUsableCoordPair(Double lat, Double lng) {
        if (lat == null || lng == null) {
            return false;
        }
        if (!MapGeoMath.isValidCoordinate(lat, lng)) {
            return false;
        }
        // Baseline JSON uses 0.0 / 0.0 when coordinates are missing.
        return !(Math.abs(lat) < 1e-6 && Math.abs(lng) < 1e-6);
    }

    private static String inferIndonesianTimezone(Double lng) {
        if (lng == null) {
            return null;
        }
        if (lng >= 131.0) {
            return "Asia/Jayapura";
        }
        if (lng >= 115.0) {
            return "Asia/Makassar";
        }
        return "Asia/Jakarta";
    }

    private static String strOrNull(JsonObject obj, String key) {
        JsonElement el = obj.get(key);
        if (el == null || el.isJsonNull()) {
            return null;
        }
        String s = el.getAsString().trim();
        return s.isEmpty() ? null : s;
    }

    private static Double doubleOrNull(JsonObject obj, String key) {
        JsonElement el = obj.get(key);
        if (el == null || el.isJsonNull()) {
            return null;
        }
        try {
            return el.getAsDouble();
        } catch (Exception ignored) {
            return null;
        }
    }

    private static String normalizeId(String rawId, String fallbackName) {
        if (ContractIds.isValidId(rawId)) {
            return rawId;
        }
        String source = rawId != null ? rawId : fallbackName;
        if (source == null) {
            return null;
        }
        String slug = source.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9_-]+", "_")
                .replaceAll("^[^a-z]+", "");
        if (slug.length() > 64) {
            slug = slug.substring(0, 64);
        }
        return ContractIds.isValidId(slug) ? slug : null;
    }
}
