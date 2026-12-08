package com.example.julang.rework.map;

import com.example.julang.rework.core.contracts.RouteRef;

import java.util.List;
import java.util.Locale;

/**
 * Pure-Java geospatial helpers for search distance sorting, off-route checks, and Indonesian formatting.
 */
public final class MapGeoMath {

    private static final double EARTH_RADIUS_M = 6371008.8;

    private MapGeoMath() {
    }

    public static boolean isValidCoordinate(double lat, double lng) {
        return !Double.isNaN(lat)
                && !Double.isInfinite(lat)
                && !Double.isNaN(lng)
                && !Double.isInfinite(lng)
                && lat >= -90.0
                && lat <= 90.0
                && lng >= -180.0
                && lng <= 180.0;
    }

    public static double distanceMeters(double lat1, double lng1, double lat2, double lng2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dLat / 2.0) * Math.sin(dLat / 2.0)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLng / 2.0) * Math.sin(dLng / 2.0);
        return 2.0 * EARTH_RADIUS_M * Math.asin(Math.min(1.0, Math.sqrt(a)));
    }

    /**
     * Approximate minimum distance in meters from (lat, lng) to a polyline using local equirectangular projection.
     */
    public static double distanceToPolylineMeters(
            double lat,
            double lng,
            List<RouteRef.LatLngPoint> polyline) {
        if (polyline == null || polyline.isEmpty()) {
            return Double.POSITIVE_INFINITY;
        }
        if (polyline.size() == 1) {
            RouteRef.LatLngPoint p = polyline.get(0);
            return distanceMeters(lat, lng, p.latitude, p.longitude);
        }
        double minDist = Double.POSITIVE_INFINITY;
        double cosLat = Math.cos(Math.toRadians(lat));
        double metersPerDegLat = 111132.92;
        double metersPerDegLng = Math.max(1.0, 111412.84 * cosLat);

        for (int i = 0; i < polyline.size() - 1; i++) {
            RouteRef.LatLngPoint a = polyline.get(i);
            RouteRef.LatLngPoint b = polyline.get(i + 1);
            double ax = (a.longitude - lng) * metersPerDegLng;
            double ay = (a.latitude - lat) * metersPerDegLat;
            double bx = (b.longitude - lng) * metersPerDegLng;
            double by = (b.latitude - lat) * metersPerDegLat;
            double dx = bx - ax;
            double dy = by - ay;
            double lenSq = dx * dx + dy * dy;
            double t = lenSq <= 1e-9 ? 0.0 : Math.max(0.0, Math.min(1.0, -(ax * dx + ay * dy) / lenSq));
            double px = ax + t * dx;
            double py = ay + t * dy;
            double dist = Math.hypot(px, py);
            if (dist < minDist) {
                minDist = dist;
            }
        }
        return minDist;
    }

    public static String formatDistanceIndonesian(double meters) {
        if (meters < 0 || Double.isNaN(meters)) {
            return "Jarak belum tersedia";
        }
        if (meters < 1000.0) {
            return String.format(Locale.US, "%.0f m", meters);
        }
        return String.format(Locale.US, "%.1f km", meters / 1000.0);
    }

    public static String formatDurationIndonesian(double seconds) {
        if (seconds < 0 || Double.isNaN(seconds)) {
            return "Durasi belum tersedia";
        }
        int minutes = (int) Math.round(seconds / 60.0);
        if (minutes < 60) {
            return minutes + " mnt";
        }
        return String.format(Locale.US, "%.1f jam", minutes / 60.0);
    }
}
