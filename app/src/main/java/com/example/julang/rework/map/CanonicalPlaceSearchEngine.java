package com.example.julang.rework.map;

import com.example.julang.rework.core.contracts.AppResult;
import com.example.julang.rework.core.contracts.PlaceRef;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Compliant local PlaceRef search engine with Indonesian normalization, category filtering,
 * distance sorting, duplicate-name disambiguation, and bounded recent queries ([MAP009]–[MAP011]).
 * Never issues public Nominatim keystroke autocomplete calls.
 */
public final class CanonicalPlaceSearchEngine {

    public static final int DEFAULT_MAX_RECENT = 8;

    public static final class SearchHit {
        public final PlaceRef place;
        public final String displayTitle;
        public final Double distanceMeters;
        public final String distanceLabel;

        public SearchHit(PlaceRef place, String displayTitle, Double distanceMeters, String distanceLabel) {
            this.place = place;
            this.displayTitle = displayTitle;
            this.distanceMeters = distanceMeters;
            this.distanceLabel = distanceLabel;
        }
    }

    public static final class SearchOutcome {
        public final List<SearchHit> hits;
        public final List<String> categories;
        public final List<String> recentQueries;

        public SearchOutcome(List<SearchHit> hits, List<String> categories, List<String> recentQueries) {
            this.hits = Collections.unmodifiableList(hits);
            this.categories = Collections.unmodifiableList(categories);
            this.recentQueries = Collections.unmodifiableList(recentQueries);
        }
    }

    private final PlaceCatalogSource catalog;
    private final int maxRecent;
    private final Deque<String> recentQueries = new ArrayDeque<>();

    public CanonicalPlaceSearchEngine(PlaceCatalogSource catalog) {
        this(catalog, DEFAULT_MAX_RECENT);
    }

    public CanonicalPlaceSearchEngine(PlaceCatalogSource catalog, int maxRecent) {
        this.catalog = Objects.requireNonNull(catalog, "catalog");
        this.maxRecent = Math.max(1, maxRecent);
    }

    public AppResult<SearchOutcome> search(
            String rawQuery,
            String categoryFilter,
            Double userLat,
            Double userLng) {
        String normalizedQuery = normalizeText(rawQuery);
        if (!normalizedQuery.isEmpty()) {
            recordRecentQuery(rawQuery.trim());
        }

        List<PlaceRef> all = catalog.listAll();
        if (all == null || all.isEmpty()) {
            return AppResult.empty("Katalog tempat belum tersedia.");
        }

        boolean filterCategory = categoryFilter != null
                && !categoryFilter.trim().isEmpty()
                && !"Semua".equalsIgnoreCase(categoryFilter.trim());
        String normalizedCat = filterCategory ? normalizeText(categoryFilter) : "";

        boolean hasUserPos = userLat != null && userLng != null
                && MapGeoMath.isValidCoordinate(userLat, userLng);

        List<PlaceRef> matched = new ArrayList<>();
        Set<String> allCategories = new LinkedHashSet<>();
        for (PlaceRef place : all) {
            allCategories.add(place.getCategory());
            if (filterCategory && !normalizeText(place.getCategory()).equals(normalizedCat)) {
                continue;
            }
            if (!normalizedQuery.isEmpty() && !matchesQuery(place, normalizedQuery)) {
                continue;
            }
            matched.add(place);
        }

        if (matched.isEmpty()) {
            return AppResult.empty("Tidak ada destinasi yang cocok dengan pencarian Anda.");
        }

        // Count normalized display names for disambiguation ([MAP009])
        Map<String, Integer> nameCounts = new HashMap<>();
        for (PlaceRef place : matched) {
            String key = normalizeText(place.getDisplayName());
            nameCounts.put(key, nameCounts.getOrDefault(key, 0) + 1);
        }

        List<SearchHit> hits = new ArrayList<>(matched.size());
        for (PlaceRef place : matched) {
            Double dist = null;
            if (hasUserPos && place.hasCoordinates()) {
                dist = MapGeoMath.distanceMeters(
                        userLat, userLng, place.getLatitude(), place.getLongitude());
            }
            String distLabel = dist == null
                    ? (place.hasCoordinates() ? "Lokasi pengguna belum aktif" : "Koordinat belum tersedia")
                    : MapGeoMath.formatDistanceIndonesian(dist);

            boolean needsDisambig = nameCounts.getOrDefault(normalizeText(place.getDisplayName()), 0) > 1;
            String title = needsDisambig
                    ? place.getDisplayName() + " — "
                            + (place.getRegion() != null ? place.getRegion() : "Wilayah belum tercatat")
                    : place.getDisplayName();

            hits.add(new SearchHit(place, title, dist, distLabel));
        }

        if (hasUserPos) {
            hits.sort((a, b) -> {
                if (a.distanceMeters == null && b.distanceMeters == null) {
                    return a.displayTitle.compareToIgnoreCase(b.displayTitle);
                }
                if (a.distanceMeters == null) {
                    return 1;
                }
                if (b.distanceMeters == null) {
                    return -1;
                }
                return Double.compare(a.distanceMeters, b.distanceMeters);
            });
        } else {
            hits.sort((a, b) -> a.displayTitle.compareToIgnoreCase(b.displayTitle));
        }

        return AppResult.success(new SearchOutcome(
                hits,
                new ArrayList<>(allCategories),
                getRecentQueries()));
    }

    public synchronized void recordRecentQuery(String query) {
        if (query == null) {
            return;
        }
        String trimmed = query.trim();
        if (trimmed.isEmpty()) {
            return;
        }
        String norm = normalizeText(trimmed);
        recentQueries.removeIf(existing -> normalizeText(existing).equals(norm));
        recentQueries.addFirst(trimmed);
        while (recentQueries.size() > maxRecent) {
            recentQueries.removeLast();
        }
    }

    public synchronized List<String> getRecentQueries() {
        return Collections.unmodifiableList(new ArrayList<>(recentQueries));
    }

    public synchronized void clearRecentQueries() {
        recentQueries.clear();
    }

    private static boolean matchesQuery(PlaceRef place, String normalizedQuery) {
        String hay = normalizeText(
                place.getDisplayName() + " "
                        + (place.getRegion() == null ? "" : place.getRegion()) + " "
                        + place.getCategory() + " "
                        + place.getPlaceId());
        for (String token : normalizedQuery.split(" ")) {
            if (!token.isEmpty() && !hay.contains(token)) {
                return false;
            }
        }
        return true;
    }

    public static String normalizeText(String raw) {
        if (raw == null) {
            return "";
        }
        String lower = raw.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9\\s]", " ")
                .replaceAll("\\s+", " ")
                .trim();
        return lower;
    }
}
