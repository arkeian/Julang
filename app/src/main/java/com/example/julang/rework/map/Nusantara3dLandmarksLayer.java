package com.example.julang.rework.map;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.maplibre.android.style.expressions.Expression;
import org.maplibre.android.style.layers.FillExtrusionLayer;
import org.maplibre.android.style.layers.Layer;
import org.maplibre.android.style.layers.Property;
import org.maplibre.android.style.layers.PropertyFactory;
import org.maplibre.android.style.sources.GeoJsonSource;

import org.maplibre.android.maps.Style;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Installs OpenFreeMap 3D vector buildings plus multi-tier custom GeoJSON FillExtrusionLayer
 * models for iconic Indonesian cultural landmarks directly onto MapLibre 13.7.1.
 */
public final class Nusantara3dLandmarksLayer {

    public static final String SOURCE_LANDMARKS_3D = "rw_nusantara_3d_src";
    public static final String LAYER_LANDMARKS_3D = "rw_nusantara_3d_layer";
    public static final String LAYER_OSM_BUILDINGS_3D = "rw_openfreemap_3d_buildings";

    private static final Set<String> SUPPORTED_3D_IDS = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            "borobudur",
            "prambanan",
            "keraton_yogyakarta",
            "gunung_padang",
            "istiqlal"
    )));

    private Nusantara3dLandmarksLayer() {}

    public static boolean has3dModel(@Nullable String placeId) {
        return placeId != null && SUPPORTED_3D_IDS.contains(placeId);
    }

    public static void install(@NonNull Style style, boolean show3d) {
        if (!style.isFullyLoaded()) {
            return;
        }
        String vis = show3d ? Property.VISIBLE : Property.NONE;

        // 1. OpenFreeMap 3D buildings across cities/towns at street zoom
        if (style.getSource("openmaptiles") != null && style.getLayer(LAYER_OSM_BUILDINGS_3D) == null) {
            FillExtrusionLayer osm3d = new FillExtrusionLayer(LAYER_OSM_BUILDINGS_3D, "openmaptiles");
            osm3d.setSourceLayer("building");
            osm3d.setMinZoom(14.0f);
            osm3d.setProperties(
                    PropertyFactory.fillExtrusionColor("#D3DBE3"),
                    PropertyFactory.fillExtrusionOpacity(0.72f),
                    PropertyFactory.fillExtrusionHeight(Expression.coalesce(Expression.get("render_height"), Expression.literal(10.0))),
                    PropertyFactory.fillExtrusionBase(Expression.coalesce(Expression.get("render_min_height"), Expression.literal(0.0))),
                    PropertyFactory.visibility(vis)
            );
            style.addLayer(osm3d);
        }

        // 2. Bespoke multi-tier Indonesian cultural landmark 3D extrusions
        String geoJson = buildGeoJsonFeatureCollection();
        GeoJsonSource existing = style.getSourceAs(SOURCE_LANDMARKS_3D);
        if (existing == null) {
            style.addSource(new GeoJsonSource(SOURCE_LANDMARKS_3D, geoJson));
        } else {
            existing.setGeoJson(geoJson);
        }

        if (style.getLayer(LAYER_LANDMARKS_3D) == null) {
            FillExtrusionLayer landmarkLayer = new FillExtrusionLayer(LAYER_LANDMARKS_3D, SOURCE_LANDMARKS_3D);
            landmarkLayer.setProperties(
                    PropertyFactory.fillExtrusionColor(Expression.get("color")),
                    PropertyFactory.fillExtrusionHeight(Expression.get("height")),
                    PropertyFactory.fillExtrusionBase(Expression.get("base_height")),
                    PropertyFactory.fillExtrusionOpacity(0.94f),
                    PropertyFactory.visibility(vis)
            );
            style.addLayer(landmarkLayer);
        } else {
            setVisible(style, show3d);
        }
    }

    public static void setVisible(@Nullable Style style, boolean show3d) {
        if (style == null || !style.isFullyLoaded()) {
            return;
        }
        String vis = show3d ? Property.VISIBLE : Property.NONE;
        Layer buildings = style.getLayer(LAYER_OSM_BUILDINGS_3D);
        if (buildings != null) {
            buildings.setProperties(PropertyFactory.visibility(vis));
        }
        Layer landmarks = style.getLayer(LAYER_LANDMARKS_3D);
        if (landmarks != null) {
            landmarks.setProperties(PropertyFactory.visibility(vis));
        }
    }

    /** Builds multi-tier extruded polygons for 5 Indonesian heritage landmarks. */
    @NonNull
    public static String buildGeoJsonFeatureCollection() {
        StringBuilder sb = new StringBuilder(8192);
        sb.append("{\"type\":\"FeatureCollection\",\"features\":[");
        boolean first = true;

        // 1. Candi Borobudur (-7.6079, 110.2038): 6 square terraces + 3 stupa tiers + central stupa
        first = appendBorobudur(sb, first, -7.6079, 110.2038);
        // 2. Candi Prambanan (-7.7520, 110.4915): Trimurti towers + outer perwara rings
        first = appendPrambanan(sb, first, -7.7520, 110.4915);
        // 3. Keraton Yogyakarta (-7.8053, 110.3642): Joglo pendopo & stepped pavilions
        first = appendKeraton(sb, first, -7.8053, 110.3642);
        // 4. Situs Megalitik Gunung Padang (-6.9876, 107.0560): 5 ascending stone terraces
        first = appendGunungPadang(sb, first, -6.9876, 107.0560);
        // 5. Masjid Istiqlal (-6.1702, 106.8314): sanctuary hall + layered dome + 96.6m minaret
        appendIstiqlal(sb, first, -6.1702, 106.8314);

        sb.append("]}");
        return sb.toString();
    }

    private static boolean appendBorobudur(StringBuilder sb, boolean first, double lat, double lng) {
        double[][] tiers = {
                {59.0, 0.0, 4.0},
                {51.0, 4.0, 7.5},
                {43.0, 7.5, 11.0},
                {36.0, 11.0, 14.5},
                {29.0, 14.5, 18.0},
                {23.0, 18.0, 21.0}
        };
        for (int i = 0; i < tiers.length; i++) {
            String color = (i % 2 == 0) ? "#8B7E74" : "#9E9186";
            first = appendRect(sb, first, "borobudur", lat, lng, 0, 0,
                    tiers[i][0], tiers[i][0], tiers[i][1], tiers[i][2], color);
        }
        // Circular upper terraces & central stupa
        first = appendPolygon(sb, first, "borobudur", lat, lng, 0, 0, 17.5, 16, 21.0, 24.0, "#B0A498");
        first = appendPolygon(sb, first, "borobudur", lat, lng, 0, 0, 13.0, 16, 24.0, 27.0, "#9E9186");
        first = appendPolygon(sb, first, "borobudur", lat, lng, 0, 0, 8.2, 16, 27.0, 31.5, "#B0A498");
        first = appendPolygon(sb, first, "borobudur", lat, lng, 0, 0, 4.5, 16, 31.5, 35.5, "#786C63");
        return first;
    }

    private static boolean appendPrambanan(StringBuilder sb, boolean first, double lat, double lng) {
        // Raised inner courtyard plinth
        first = appendRect(sb, first, "prambanan", lat, lng, 0, 0, 52.0, 52.0, 0.0, 3.0, "#8C8278");
        // Central Shiva tower (47m), North Vishnu (33m), South Brahma (33m)
        first = appendRect(sb, first, "prambanan", lat, lng, -8.0, 0.0, 14.0, 14.0, 3.0, 24.0, "#7A7067");
        first = appendRect(sb, first, "prambanan", lat, lng, -8.0, 0.0, 9.0, 9.0, 24.0, 37.0, "#6F665E");
        first = appendRect(sb, first, "prambanan", lat, lng, -8.0, 0.0, 4.8, 4.8, 37.0, 47.0, "#5F5750");

        first = appendRect(sb, first, "prambanan", lat, lng, -8.0, 24.0, 10.5, 10.5, 3.0, 22.0, "#7A7067");
        first = appendRect(sb, first, "prambanan", lat, lng, -8.0, 24.0, 6.2, 6.2, 22.0, 33.0, "#5F5750");

        first = appendRect(sb, first, "prambanan", lat, lng, -8.0, -24.0, 10.5, 10.5, 3.0, 22.0, "#7A7067");
        first = appendRect(sb, first, "prambanan", lat, lng, -8.0, -24.0, 6.2, 6.2, 22.0, 33.0, "#5F5750");

        // Opposing Vahana temples
        double[] vahanaY = {-20.0, 0.0, 20.0};
        for (double vy : vahanaY) {
            first = appendRect(sb, first, "prambanan", lat, lng, 16.0, vy, 8.0, 8.0, 3.0, 18.0, "#7A7067");
            first = appendRect(sb, first, "prambanan", lat, lng, 16.0, vy, 4.5, 4.5, 18.0, 23.0, "#5F5750");
        }
        return first;
    }

    private static boolean appendKeraton(StringBuilder sb, boolean first, double lat, double lng) {
        // Whitewashed royal perimeter wall
        first = appendRect(sb, first, "keraton_yogyakarta", lat, lng, 0, 0, 66.0, 56.0, 0.0, 3.5, "#EFE7D8");
        // Bangsal Kencana main Joglo pavilion + double pitched terracotta roof tiers
        first = appendRect(sb, first, "keraton_yogyakarta", lat, lng, 0, 2.0, 28.0, 24.0, 3.5, 8.0, "#E3D6BF");
        first = appendRect(sb, first, "keraton_yogyakarta", lat, lng, 0, 2.0, 24.0, 20.0, 8.0, 12.5, "#A45D44");
        first = appendRect(sb, first, "keraton_yogyakarta", lat, lng, 0, 2.0, 11.0, 9.0, 12.5, 18.0, "#8B4B35");
        // Flanking pendopo halls
        first = appendRect(sb, first, "keraton_yogyakarta", lat, lng, -26.0, -14.0, 14.0, 16.0, 3.5, 10.5, "#A45D44");
        first = appendRect(sb, first, "keraton_yogyakarta", lat, lng, 26.0, -14.0, 14.0, 16.0, 3.5, 10.5, "#A45D44");
        return first;
    }

    private static boolean appendGunungPadang(StringBuilder sb, boolean first, double lat, double lng) {
        double[][] steps = {
                {-28.0, 36.0, 22.0, 0.0, 5.0},
                {-14.0, 32.0, 18.0, 5.0, 10.0},
                {0.0,   28.0, 16.0, 10.0, 15.0},
                {14.0,  24.0, 14.0, 15.0, 19.5},
                {26.0,  20.0, 12.0, 19.5, 24.0}
        };
        for (double[] s : steps) {
            first = appendRect(sb, first, "gunung_padang", lat, lng, 0.0, s[0],
                    s[1], s[2], s[3], s[4], s[0] == 14.0 ? "#848F7E" : (s[0] == 26.0 ? "#949E8D" : "#6E7B6A"));
        }
        return first;
    }

    private static boolean appendIstiqlal(StringBuilder sb, boolean first, double lat, double lng) {
        // Grand white marble prayer hall
        first = appendRect(sb, first, "istiqlal", lat, lng, 0, 0, 62.0, 62.0, 0.0, 22.0, "#E7ECF0");
        // Stepped dome tiers (diameter 45m -> height 48m)
        first = appendPolygon(sb, first, "istiqlal", lat, lng, 0, 0, 22.5, 20, 22.0, 34.0, "#CFD8E0");
        first = appendPolygon(sb, first, "istiqlal", lat, lng, 0, 0, 15.5, 20, 34.0, 44.0, "#DDE4EA");
        first = appendPolygon(sb, first, "istiqlal", lat, lng, 0, 0, 7.5, 16, 44.0, 51.0, "#F4F7FA");
        // Slender 96.6m minaret spire at courtyard corner
        first = appendPolygon(sb, first, "istiqlal", lat, lng, 44.0, -34.0, 4.2, 12, 0.0, 66.0, "#DDE4EA");
        appendPolygon(sb, first, "istiqlal", lat, lng, 44.0, -34.0, 2.2, 12, 66.0, 96.6, "#C4CFD9");
        return false;
    }

    private static boolean appendRect(
            StringBuilder sb, boolean first, String landmarkId,
            double originLat, double originLng, double offsetEastM, double offsetNorthM,
            double halfWidthM, double halfDepthM, double baseH, double heightH, String color) {
        if (!first) sb.append(',');
        double hw = halfWidthM;
        double hd = halfDepthM;
        double[] xs = {offsetEastM - hw, offsetEastM + hw, offsetEastM + hw, offsetEastM - hw, offsetEastM - hw};
        double[] ys = {offsetNorthM - hd, offsetNorthM - hd, offsetNorthM + hd, offsetNorthM + hd, offsetNorthM - hd};
        writeFeature(sb, landmarkId, originLat, originLng, xs, ys, baseH, heightH, color);
        return false;
    }

    private static boolean appendPolygon(
            StringBuilder sb, boolean first, String landmarkId,
            double originLat, double originLng, double offsetEastM, double offsetNorthM,
            double radiusM, int sides, double baseH, double heightH, String color) {
        if (!first) sb.append(',');
        double[] xs = new double[sides + 1];
        double[] ys = new double[sides + 1];
        for (int i = 0; i <= sides; i++) {
            double a = (2.0 * Math.PI * (i % sides)) / sides;
            xs[i] = offsetEastM + radiusM * Math.cos(a);
            ys[i] = offsetNorthM + radiusM * Math.sin(a);
        }
        writeFeature(sb, landmarkId, originLat, originLng, xs, ys, baseH, heightH, color);
        return false;
    }

    private static void writeFeature(
            StringBuilder sb, String landmarkId,
            double originLat, double originLng,
            double[] eastMeters, double[] northMeters,
            double baseH, double heightH, String color) {
        double metersPerDegLat = 111320.0;
        double metersPerDegLng = 111320.0 * Math.max(0.2, Math.cos(Math.toRadians(originLat)));
        sb.append("{\"type\":\"Feature\",\"properties\":{")
                .append("\"landmark_id\":\"").append(landmarkId).append("\",")
                .append("\"base_height\":").append(String.format(Locale.US, "%.1f", baseH)).append(',')
                .append("\"height\":").append(String.format(Locale.US, "%.1f", heightH)).append(',')
                .append("\"color\":\"").append(color).append("\"},")
                .append("\"geometry\":{\"type\":\"Polygon\",\"coordinates\":[[");
        for (int i = 0; i < eastMeters.length; i++) {
            if (i > 0) sb.append(',');
            double lng = originLng + (eastMeters[i] / metersPerDegLng);
            double lat = originLat + (northMeters[i] / metersPerDegLat);
            sb.append('[').append(String.format(Locale.US, "%.6f", lng))
                    .append(',').append(String.format(Locale.US, "%.6f", lat)).append(']');
        }
        sb.append("]]}}");
    }
}
