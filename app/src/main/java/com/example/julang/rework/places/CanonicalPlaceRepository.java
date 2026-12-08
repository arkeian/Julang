package com.example.julang.rework.places;

import com.example.julang.rework.core.contracts.*;
import com.example.julang.rework.map.PlaceCatalogSource;
import com.google.gson.*;
import java.util.*;

/** Single immutable directory. Import preserves IDs; corrections require human review. */
public final class CanonicalPlaceRepository implements PlaceCatalogSource {
    public static final class Detail {
        public final PlaceRef ref;
        public final String description;
        public final String source = "legacy_culture_catalog";
        public final String openingHours = null;
        public final String contact = null;
        public final String license = null;
        public final boolean mediaReuseApproved = false;
        private Detail(PlaceRef ref, String description) {
            this.ref = ref;
            this.description = description;
        }
    }
    private final Map<String, Detail> entries;
    private final Map<String, PlaceRef> providers;
    private final List<PlaceRef> places;

    private CanonicalPlaceRepository(Map<String, Detail> entries, Map<String, PlaceRef> providers) {
        this.entries = Collections.unmodifiableMap(new LinkedHashMap<>(entries));
        this.providers = Collections.unmodifiableMap(new HashMap<>(providers));
        List<PlaceRef> refs = new ArrayList<>();
        for (Detail d : entries.values()) refs.add(d.ref);
        places = Collections.unmodifiableList(refs);
    }

    public static CanonicalPlaceRepository fromLegacyJson(String json) {
        try {
            JsonArray rows = JsonParser.parseString(json).getAsJsonArray();
            Map<String, Detail> entries = new LinkedHashMap<>();
            Map<String, PlaceRef> providers = new HashMap<>();
            for (JsonElement row : rows) {
                JsonObject o = row.getAsJsonObject();
                String id = ContractIds.requireValidId("placeId", text(o, "id"));
                String name = ContractIds.requireNonBlank("displayName", text(o, "name"));
                Double lat = number(o, "lat"), lon = number(o, "lng");
                if (lat == null || lon == null || !Double.isFinite(lat) || !Double.isFinite(lon)
                        || lat < -90 || lat > 90 || lon < -180 || lon > 180 || (lat == 0 && lon == 0)) {
                    lat = null; lon = null;
                }
                // Legacy data has no verification date/license. CACHED does not assert verified facts.
                PlaceRef ref = new PlaceRef(id, "julang_catalog", id, lat, lon, name,
                        text(o, "category") == null ? "Lainnya" : text(o, "category"),
                        text(o, "region"), DataProvenance.PROVIDER_CACHED, null, null, null);
                if (entries.put(id, new Detail(ref, text(o, "description"))) != null
                        || providers.put(key(ref.getSourceNamespace(), ref.getSourceProviderId()), ref) != null) {
                    throw new IllegalArgumentException("Duplicate place or provider ID");
                }
            }
            return new CanonicalPlaceRepository(entries, providers);
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("Invalid place catalog", e);
        }
    }

    @Override public List<PlaceRef> listAll() { return places; }
    @Override public PlaceRef findById(String id) { Detail d = entries.get(id); return d == null ? null : d.ref; }
    public Detail detail(String id) { return entries.get(id); }
    public PlaceRef findByProvider(String namespace, String providerId) { return providers.get(key(namespace, providerId)); }
    public List<PlaceRef> search(String query, String category) {
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        List<PlaceRef> out = new ArrayList<>();
        for (PlaceRef p : places) {
            String hay = (p.getDisplayName()+" "+p.getCategory()+" "+Objects.toString(p.getRegion(), "")).toLowerCase(Locale.ROOT);
            if (hay.contains(q) && (category == null || category.isEmpty() || "Semua".equals(category)
                    || p.getCategory().equalsIgnoreCase(category))) out.add(p);
        }
        return Collections.unmodifiableList(out);
    }
    private static String key(String namespace, String id) { return namespace + "\u0000" + id; }
    private static String text(JsonObject o, String k) {
        JsonElement v = o.get(k);
        return v == null || v.isJsonNull() || v.getAsString().trim().isEmpty() ? null : v.getAsString().trim();
    }
    private static Double number(JsonObject o, String k) {
        try { return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsDouble() : null; }
        catch (NumberFormatException | UnsupportedOperationException e) { return null; }
    }
}
