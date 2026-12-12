package com.example.julang.rework.map;

import com.example.julang.rework.core.contracts.AppResult;
import com.example.julang.rework.core.contracts.RouteRef;

import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.LongSupplier;

/**
 * Pure-Java OSRM route planner supporting CAR, MOTOR_CAR_APPROX (car+exclude=toll with fallback),
 * FOOT, and honest road speed-limit disclosure ([MAP012]–[MAP014]).
 */
public final class RoutePlannerService {

    public static final String OSRM_CAR_BASE =
            "https://routing.openstreetmap.de/routed-car/route/v1/driving/";
    public static final String OSRM_FOOT_BASE =
            "https://routing.openstreetmap.de/routed-foot/route/v1/foot/";

    public interface Transport {
        String get(String url) throws IOException;
    }

    private static long nextRequestNanos;

    private final Transport transport;
    private final LongSupplier clockMs;

    public RoutePlannerService(Transport transport, LongSupplier clockMs) {
        this.transport = Objects.requireNonNull(transport, "transport");
        this.clockMs = Objects.requireNonNull(clockMs, "clockMs");
    }

    public static String buildRequestUrl(
            RouteRef.Profile profile,
            List<RouteRef.LatLngPoint> waypoints,
            boolean applyExcludeToll) {
        Objects.requireNonNull(profile, "profile");
        if (waypoints == null || waypoints.size() < 2) {
            throw new IllegalArgumentException("Butuh minimal 2 titik (asal dan tujuan)");
        }
        StringBuilder coords = new StringBuilder();
        for (RouteRef.LatLngPoint pt : waypoints) {
            if (pt == null || !MapGeoMath.isValidCoordinate(pt.latitude, pt.longitude)) {
                throw new IllegalArgumentException("Koordinat rute tidak valid");
            }
            if (coords.length() > 0) {
                coords.append(';');
            }
            coords.append(String.format(Locale.US, "%.6f,%.6f", pt.longitude, pt.latitude));
        }

        String base = profile == RouteRef.Profile.FOOT ? OSRM_FOOT_BASE : OSRM_CAR_BASE;
        boolean allowAlternatives = waypoints.size() == 2 && profile != RouteRef.Profile.FOOT;
        boolean excludeToll = profile == RouteRef.Profile.MOTOR_CAR_APPROX && applyExcludeToll;

        return base + coords
                + "?overview=full&geometries=geojson&steps=true"
                + (allowAlternatives ? "&alternatives=2" : "")
                + (excludeToll ? "&exclude=toll" : "");
    }

    public AppResult<OsrmRouteParser.RouteBundle> planRoute(
            RouteRef.Profile profile,
            List<RouteRef.LatLngPoint> waypoints) {
        if (profile == null) {
            return AppResult.error("Profil perjalanan belum dipilih.", "Null profile", false);
        }
        if (waypoints == null || waypoints.size() < 2) {
            return AppResult.error("Butuh minimal titik asal dan tujuan untuk mencari rute.",
                    "Less than 2 waypoints", false);
        }

        final String primaryUrl;
        try {
            primaryUrl = buildRequestUrl(profile, waypoints, profile == RouteRef.Profile.MOTOR_CAR_APPROX);
        } catch (IllegalArgumentException e) {
            return AppResult.error("Titik koordinat rute tidak valid.", e.getMessage(), false);
        }

        boolean requestedExcludeToll = profile == RouteRef.Profile.MOTOR_CAR_APPROX;
        try {
            String body = getRateLimited(primaryUrl);
            AppResult<OsrmRouteParser.RouteBundle> parsed = OsrmRouteParser.parse(
                    body, profile, requestedExcludeToll, false, clockMs.getAsLong());
            if (!requestedExcludeToll || !isInvalidOptions(body)) {
                return parsed;
            }
            // Retry only when the provider rejects routing options.
            return retryWithoutExcludeToll(profile, waypoints);
        } catch (IOException firstError) {
            if (requestedExcludeToll && "HTTP 400".equals(firstError.getMessage())) {
                return retryWithoutExcludeToll(profile, waypoints);
            }
            return AppResult.offline(null, "Server rute tidak dapat dijangkau. Periksa koneksi internet.");
        }
    }

    private String getRateLimited(String url) throws IOException {
        synchronized (RoutePlannerService.class) {
            long remaining;
            while ((remaining = nextRequestNanos - System.nanoTime()) > 0) {
                try {
                    long millis = remaining / 1_000_000L;
                    int nanos = (int) (remaining % 1_000_000L);
                    Thread.sleep(millis, nanos);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new IOException("Route request interrupted", e);
                }
            }
            nextRequestNanos = System.nanoTime() + 1_000_000_000L;
            return transport.get(url);
        }
    }

    private static boolean isInvalidOptions(String body) {
        try {
            com.google.gson.JsonObject root = com.google.gson.JsonParser.parseString(body).getAsJsonObject();
            return root.has("code") && "InvalidOptions".equals(root.get("code").getAsString());
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    private AppResult<OsrmRouteParser.RouteBundle> retryWithoutExcludeToll(
            RouteRef.Profile profile,
            List<RouteRef.LatLngPoint> waypoints) {
        String fallbackUrl = buildRequestUrl(profile, waypoints, false);
        try {
            String body = getRateLimited(fallbackUrl);
            return OsrmRouteParser.parse(body, profile, false, true, clockMs.getAsLong());
        } catch (IOException retryErr) {
            return AppResult.offline(null,
                    "Gagal menghubungi layanan rute OSRM. Coba lagi saat koneksi stabil.");
        }
    }

    /**
     * Never invents speed limits; only displays verified permitted data with uncertainty ([MAP014]).
     */
    public static String formatSpeedLimitDisclosure(Integer verifiedOsmMaxSpeedKmh) {
        if (verifiedOsmMaxSpeedKmh == null || verifiedOsmMaxSpeedKmh <= 0) {
            return "Batas kecepatan jalan tidak tersedia dari data berizin — selalu patuhi rambu lalu lintas setempat.";
        }
        return "Referensi data peta: " + verifiedOsmMaxSpeedKmh
                + " km/jam (indikatif; rambu dan aturan setempat tetap berlaku).";
    }
}
