package com.example.julang.rework.weather;

import com.example.julang.rework.map.MapGeoMath;

import java.util.Locale;

/**
 * Rounds coordinates to 2 decimal places (~1.1 km regional precision) before external weather requests ([WTH010]).
 */
public final class CoordinatePrivacyMinimizer {

    public static final class MinimizedCoordinate {
        public final double latitude;
        public final double longitude;
        public final String cacheKey;

        public MinimizedCoordinate(double latitude, double longitude, String cacheKey) {
            this.latitude = latitude;
            this.longitude = longitude;
            this.cacheKey = cacheKey;
        }
    }

    private CoordinatePrivacyMinimizer() {
    }

    public static MinimizedCoordinate minimize(double rawLat, double rawLng) {
        if (!MapGeoMath.isValidCoordinate(rawLat, rawLng)) {
            throw new IllegalArgumentException("Koordinat di luar batas WGS84 yang valid");
        }
        double roundedLat = Math.round(rawLat * 100.0) / 100.0;
        double roundedLng = Math.round(rawLng * 100.0) / 100.0;
        if (Math.abs(roundedLat) < 1e-9) {
            roundedLat = 0.0;
        }
        if (Math.abs(roundedLng) < 1e-9) {
            roundedLng = 0.0;
        }
        String key = String.format(Locale.US, "wth_%.2f_%.2f", roundedLat, roundedLng);
        return new MinimizedCoordinate(roundedLat, roundedLng, key);
    }
}
