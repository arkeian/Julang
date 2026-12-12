package com.example.julang.rework.weather;

import android.content.Context;
import android.location.Address;
import android.location.Geocoder;

import androidx.annotation.Nullable;

import java.util.List;
import java.util.Locale;

/**
 * Resolves a coordinate to a short place name (city, then district, then province) with the
 * platform {@link Geocoder}. Blocking: call from a worker thread. Returns null when the device
 * has no geocoder backend, is offline, or finds nothing, so callers keep a generic label.
 */
public final class LocationNameResolver {
    private static double lastLat = Double.NaN;
    private static double lastLng = Double.NaN;
    private static String lastName;

    private LocationNameResolver() {}

    @Nullable
    public static synchronized String resolve(Context context, double lat, double lng) {
        // Same ~1 km cell as the last lookup: reuse it instead of hitting the geocoder again.
        if (lastName != null && Math.abs(lat - lastLat) < 0.01 && Math.abs(lng - lastLng) < 0.01) {
            return lastName;
        }
        if (!Geocoder.isPresent()) return null;
        try {
            List<Address> found = new Geocoder(context.getApplicationContext(), Locale.getDefault())
                    .getFromLocation(lat, lng, 1);
            if (found == null || found.isEmpty()) return null;
            Address a = found.get(0);
            String name = pick(a.getSubAdminArea(), a.getLocality(), a.getAdminArea());
            if (name != null) {
                lastLat = lat;
                lastLng = lng;
                lastName = name;
            }
            return name;
        } catch (Exception e) { // IOException offline, IllegalArgumentException bad coords
            return null;
        }
    }

    /** City or regency name only ("Surabaya"), never district or street. */
    @Nullable
    static String pick(String subAdminArea, String locality, String adminArea) {
        for (String candidate : new String[]{subAdminArea, locality, adminArea}) {
            if (candidate == null) continue;
            String city = candidate.trim()
                    .replaceFirst("(?i)^(kota administrasi|kota|kabupaten|kab\\.|city of)\\s+", "")
                    .replaceFirst("(?i)\\s+(city|regency)$", "")
                    .trim();
            if (!city.isEmpty()) return city;
        }
        return null;
    }
}
