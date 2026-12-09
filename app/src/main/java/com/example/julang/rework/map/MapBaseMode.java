package com.example.julang.rework.map;

import java.util.Locale;

/**
 * Optional free map base layers: standard vector, terrain raster, and satellite hybrid.
 *
 * <p>Terrain tiles are served by EOX with OSM/EOX attribution. Satellite hybrid uses Esri World
 * Imagery with OpenFreeMap label/road layers rendered above it.</p>
 */
public enum MapBaseMode {
    STANDARD(
            "standard",
            null,
            null),
    TERRAIN(
            "terrain",
            "https://tiles.maps.eox.at/wmts/1.0.0/terrain-light_3857/default/g/{z}/{y}/{x}.jpg",
            "Terrain Light by EOX IT Services GmbH · Data © OpenStreetMap contributors"),
    SATELLITE_HYBRID(
            "satellite_hybrid",
            "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}",
            "Imagery © Esri, Maxar, Earthstar Geographics, and the GIS User Community");

    public final String key;
    public final String tileUrlTemplate;
    public final String tileAttribution;

    MapBaseMode(String key, String tileUrlTemplate, String tileAttribution) {
        this.key = key;
        this.tileUrlTemplate = tileUrlTemplate;
        this.tileAttribution = tileAttribution;
    }

    public boolean isRasterBase() {
        return tileUrlTemplate != null;
    }

    public int maxTileZoom() {
        return this == SATELLITE_HYBRID ? 19 : 17;
    }

    public static MapBaseMode fromKey(String rawKey) {
        if (rawKey == null) {
            return STANDARD;
        }
        String normalized = rawKey.trim().toLowerCase(Locale.ROOT);
        for (MapBaseMode mode : values()) {
            if (mode.key.equals(normalized)) {
                return mode;
            }
        }
        return STANDARD;
    }
}
