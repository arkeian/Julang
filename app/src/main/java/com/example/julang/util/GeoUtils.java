package com.example.julang.util;

import org.maplibre.android.geometry.LatLng;
import org.maplibre.android.geometry.LatLngBounds;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Utilitas geospasial: jarak haversine, lingkaran radius, luas poligon, format koordinat. */
public final class GeoUtils {

    private static final double EARTH_R = 6371008.8; // meter rata-rata

    private GeoUtils() {
    }

    /** Jarak dua titik (haversine) dalam meter. */
    public static double distance(double lat1, double lng1, double lat2, double lng2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        return 2 * EARTH_R * Math.asin(Math.min(1.0, Math.sqrt(a)));
    }

    /** Jarak dua titik LatLng dalam meter (dipakai untuk hitungJarak ala P7). */
    public static double distance(LatLng a, LatLng b) {
        return distance(a.getLatitude(), a.getLongitude(), b.getLatitude(), b.getLongitude());
    }

    /** Bearing awal dari titik 1 ke titik 2, 0..360 derajat. */
    public static float bearing(double lat1, double lng1, double lat2, double lng2) {
        double phi1 = Math.toRadians(lat1);
        double phi2 = Math.toRadians(lat2);
        double dLambda = Math.toRadians(lng2 - lng1);
        double y = Math.sin(dLambda) * Math.cos(phi2);
        double x = Math.cos(phi1) * Math.sin(phi2)
                - Math.sin(phi1) * Math.cos(phi2) * Math.cos(dLambda);
        return normalizeAngle((float) Math.toDegrees(Math.atan2(y, x)));
    }

    /** Normalisasi sudut ke 0..360. */
    public static float normalizeAngle(float degrees) {
        float d = degrees % 360f;
        return d < 0 ? d + 360f : d;
    }

    /** Selisih sudut terpendek dari a ke b, -180..180. */
    public static float angleDelta(float a, float b) {
        float d = normalizeAngle(b) - normalizeAngle(a);
        while (d > 180) {
            d -= 360;
        }
        while (d < -180) {
            d += 360;
        }
        return d;
    }

    /** Total panjang jalur (meter). */
    public static double pathLength(List<LatLng> pts) {
        double total = 0;
        for (int i = 1; i < pts.size(); i++) {
            total += distance(pts.get(i - 1), pts.get(i));
        }
        return total;
    }

    /**
     * Poligon lingkaran (untuk Circle layer / geofence) di sekitar center beradius r meter.
     * Perlu proyeksi lokal karena di Web Mercator lingkaran meter melengkung per lintang.
     */
    public static List<List<LatLng>> circlePolygon(LatLng center, double radiusM, int segments) {
        List<List<LatLng>> rings = new ArrayList<>();
        List<LatLng> ring = new ArrayList<>();
        double latR = Math.toRadians(center.getLatitude());
        for (int i = 0; i <= segments; i++) {
            double th = Math.toRadians((i * 360.0) / segments);
            double dx = (radiusM * Math.cos(th)) / (111320.0 * Math.cos(latR));
            double dy = (radiusM * Math.sin(th)) / 110574.0;
            ring.add(new LatLng(center.getLatitude() + dy, center.getLongitude() + dx));
        }
        rings.add(ring);
        return rings;
    }

    /** Luas poligon (m^2) dengan rumus shoelace pada proyeksi equirectangular lokal. */
    public static double polygonAreaM2(List<LatLng> pts) {
        if (pts.size() < 3) {
            return 0;
        }
        double latR = Math.toRadians(pts.get(0).getLatitude());
        double mx = 111320.0 * Math.cos(latR);
        double my = 110574.0;
        double area = 0;
        for (int i = 0; i < pts.size(); i++) {
            LatLng a = pts.get(i);
            LatLng b = pts.get((i + 1) % pts.size());
            double ax = a.getLongitude() * mx;
            double ay = a.getLatitude() * my;
            double bx = b.getLongitude() * mx;
            double by = b.getLatitude() * my;
            area += (ax * by - bx * ay);
        }
        return Math.abs(area) / 2;
    }

    /** Bounding box yang memuat semua titik. */
    public static LatLngBounds boundsOf(List<LatLng> pts) {
        LatLngBounds.Builder b = new LatLngBounds.Builder();
        for (LatLng p : pts) {
            b.include(p);
        }
        return b.build();
    }

    /** Format desimal ringkas. */
    public static String fmtLatLng(LatLng p) {
        return String.format(Locale.US, "%.6f, %.6f", p.getLatitude(), p.getLongitude());
    }

    /** Konversi derajat ke format Derajat-Menit-Detik. */
    public static String toDms(double value, boolean isLatitude) {
        String arah;
        if (isLatitude) {
            arah = value >= 0 ? "U" : "S";
        } else {
            arah = value >= 0 ? "T" : "B";
        }
        value = Math.abs(value);
        int d = (int) value;
        double mFloat = (value - d) * 60;
        int m = (int) mFloat;
        double s = (mFloat - m) * 60;
        return String.format(Locale.US, "%d° %d' %.1f\" %s", d, m, s, arah);
    }

    /** Geo URI (dapat dibuka aplikasi peta lain). */
    public static String geoUri(LatLng p) {
        return String.format(Locale.US, "geo:%.6f,%.6f", p.getLatitude(), p.getLongitude());
    }

    /** Jarak manusiawi: 850 m / 12,3 km. */
    public static String fmtJarak(double meter) {
        return meter < 1000
                ? String.format(Locale.US, "%.0f m", meter)
                : String.format(Locale.US, "%.1f km", meter / 1000);
    }

    /** Durasi manusiawi: 45 mnt / 1,2 jam. */
    public static String fmtDurasi(double detik) {
        int mnt = (int) Math.round(detik / 60.0);
        if (mnt < 60) {
            return mnt + " mnt";
        }
        return String.format(Locale.US, "%.1f jam", mnt / 60.0);
    }
}

