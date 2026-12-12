package com.example.julang.rework.map;

import com.example.julang.rework.core.contracts.AppResult;
import com.example.julang.rework.core.contracts.RouteRef;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Pure-Java Gson parser for OSRM route responses enforcing valid coordinates, >= 2 polyline points,
 * shortest-route selection, Indonesian maneuver instructions, and honest profile uncertainty ([MAP012], [MAP013]).
 */
public final class OsrmRouteParser {

    public static final String PROVIDER_ATTRIBUTION = "OSRM (FOSSGIS · OpenStreetMap)";

    public static final class RouteBundle {
        public final RouteRef primaryRoute;
        public final List<RouteRef> alternatives;
        public final String providerAttribution;

        public RouteBundle(RouteRef primaryRoute, List<RouteRef> alternatives, String providerAttribution) {
            this.primaryRoute = primaryRoute;
            this.alternatives = Collections.unmodifiableList(alternatives);
            this.providerAttribution = providerAttribution;
        }
    }

    private OsrmRouteParser() {
    }

    public static AppResult<RouteBundle> parse(
            String rawJson,
            RouteRef.Profile requestedProfile,
            boolean excludeTollApplied,
            boolean fallbackUsed,
            long sourceTimestampEpochMs) {
        if (rawJson == null || rawJson.trim().isEmpty()) {
            return AppResult.error("Respons rute kosong dari server.", "Empty OSRM payload", true);
        }
        if (requestedProfile == null) {
            return AppResult.error("Profil perjalanan belum dipilih.", "Null profile", false);
        }

        final JsonObject root;
        try {
            JsonElement parsed = JsonParser.parseString(rawJson);
            if (!parsed.isJsonObject()) {
                return AppResult.error("Format data rute tidak valid.", "Root is not JSON object", false);
            }
            root = parsed.getAsJsonObject();
        } catch (Exception e) {
            return AppResult.error("Gagal membaca respons rute.", e.getMessage(), false);
        }

        String code;
        try {
            code = strOrDefault(root, "code", "");
        } catch (RuntimeException e) {
            return AppResult.error("Format data rute tidak valid.", "Invalid status", false);
        }
        if (!"Ok".equals(code)) {
            if ("NoRoute".equals(code) || "NoSegment".equals(code)) {
                return AppResult.empty("Rute tidak ditemukan untuk titik asal dan tujuan tersebut.");
            }
            return AppResult.error("Server rute mengembalikan status: " + code,
                    strOrDefault(root, "message", code), false);
        }

        JsonArray routesArr = arrayOrNull(root, "routes");
        if (routesArr == null || routesArr.size() == 0) {
            return AppResult.empty("Tidak ada rute yang tersedia.");
        }

        List<JsonObject> routeObjects = new ArrayList<>();
        for (JsonElement el : routesArr) {
            if (el.isJsonObject()) {
                routeObjects.add(el.getAsJsonObject());
            }
        }
        if (routeObjects.isEmpty()) {
            return AppResult.empty("Data rute tidak lengkap.");
        }

        // Preserve baseline behavior: sort by shortest distance first.
        routeObjects.sort((a, b) -> Double.compare(
                doubleOrDefault(a, "distance", Double.MAX_VALUE),
                doubleOrDefault(b, "distance", Double.MAX_VALUE)));

        String uncertainty = buildUncertaintyNote(requestedProfile, excludeTollApplied, fallbackUsed);
        List<RouteRef> parsedRoutes = new ArrayList<>();
        for (int i = 0; i < routeObjects.size(); i++) {
            try {
                RouteRef ref = parseSingleRoute(
                        routeObjects.get(i),
                        "osrm_" + requestedProfile.name().toLowerCase(java.util.Locale.ROOT) + "_" + i,
                        requestedProfile,
                        sourceTimestampEpochMs,
                        uncertainty,
                        fallbackUsed);
                parsedRoutes.add(ref);
            } catch (RuntimeException e) {
                // A malformed alternative must not hide another valid route.
            }
        }

        if (parsedRoutes.isEmpty()) {
            return AppResult.error("Tidak ada geometri rute yang valid.", "Zero valid routes", false);
        }

        RouteRef primary = parsedRoutes.get(0);
        List<RouteRef> alternatives = parsedRoutes.size() > 1
                ? parsedRoutes.subList(1, parsedRoutes.size())
                : Collections.emptyList();
        return AppResult.success(new RouteBundle(primary, alternatives, PROVIDER_ATTRIBUTION));
    }

    private static RouteRef parseSingleRoute(
            JsonObject routeObj,
            String routeId,
            RouteRef.Profile profile,
            long sourceTimestampEpochMs,
            String uncertaintyNote,
            boolean fallback) {
        double distance = doubleOrDefault(routeObj, "distance", -1.0);
        double duration = doubleOrDefault(routeObj, "duration", -1.0);
        if (!Double.isFinite(distance) || !Double.isFinite(duration) || distance < 0 || duration < 0) {
            throw new IllegalArgumentException("Missing or negative distance/duration");
        }

        JsonObject geom = objOrNull(routeObj, "geometry");
        JsonArray coords = geom == null ? null : arrayOrNull(geom, "coordinates");
        if (coords == null || coords.size() < 2) {
            throw new IllegalArgumentException("Route geometry requires at least 2 points");
        }

        List<RouteRef.LatLngPoint> geometry = new ArrayList<>(coords.size());
        for (JsonElement coordEl : coords) {
            if (!coordEl.isJsonArray()) {
                throw new IllegalArgumentException("Malformed coordinate entry");
            }
            JsonArray pair = coordEl.getAsJsonArray();
            if (pair.size() < 2) {
                throw new IllegalArgumentException("Coordinate pair must have [lng, lat]");
            }
            double lng = pair.get(0).getAsDouble();
            double lat = pair.get(1).getAsDouble();
            if (!MapGeoMath.isValidCoordinate(lat, lng)) {
                throw new IllegalArgumentException("Coordinate out of WGS84 bounds");
            }
            geometry.add(new RouteRef.LatLngPoint(lat, lng));
        }

        List<RouteRef.Maneuver> maneuvers = new ArrayList<>();
        JsonArray legs = arrayOrNull(routeObj, "legs");
        int stepCounter = 0;
        if (legs != null) {
            for (int legIndex = 0; legIndex < legs.size(); legIndex++) {
                JsonElement legEl = legs.get(legIndex);
                if (!legEl.isJsonObject()) {
                    continue;
                }
                JsonArray steps = arrayOrNull(legEl.getAsJsonObject(), "steps");
                if (steps == null) {
                    continue;
                }
                for (JsonElement stepEl : steps) {
                    if (!stepEl.isJsonObject()) {
                        continue;
                    }
                    RouteRef.Maneuver mv = parseManeuver(
                            stepEl.getAsJsonObject(),
                            "leg_" + legIndex + "_step_" + (stepCounter++),
                            geometry.get(0), legIndex < legs.size() - 1);
                    maneuvers.add(mv);
                }
            }
        }

        return new RouteRef(
                routeId,
                profile,
                geometry,
                maneuvers,
                distance,
                duration,
                sourceTimestampEpochMs,
                uncertaintyNote,
                fallback);
    }

    private static RouteRef.Maneuver parseManeuver(
            JsonObject step,
            String instructionId,
            RouteRef.LatLngPoint fallbackPoint,
            boolean intermediateLeg) {
        String roadName = strOrDefault(step, "name", "");
        double dist = doubleOrDefault(step, "distance", -1.0);
        if (!Double.isFinite(dist) || dist < 0) {
            throw new IllegalArgumentException("Invalid step distance");
        }
        JsonObject mv = objOrNull(step, "maneuver");
        RouteRef.LatLngPoint point = fallbackPoint;
        String instruction = "Lanjutkan";
        if (mv == null || arrayOrNull(mv, "location") == null
                || arrayOrNull(mv, "location").size() < 2) {
            throw new IllegalArgumentException("Missing maneuver location");
        }
        if (mv != null) {
            JsonArray loc = arrayOrNull(mv, "location");
            if (loc != null && loc.size() >= 2) {
                double lng = loc.get(0).getAsDouble();
                double lat = loc.get(1).getAsDouble();
                if (!MapGeoMath.isValidCoordinate(lat, lng)) {
                    throw new IllegalArgumentException("Invalid maneuver location");
                }
                point = new RouteRef.LatLngPoint(lat, lng);
            }
            String type = strOrDefault(mv, "type", "");
            String modifier = strOrDefault(mv, "modifier", "");
            int exit = intOrDefault(mv, "exit", 0);
            instruction = intermediateLeg && "arrive".equals(type)
                    ? "Tiba di persinggahan"
                    : buildIndonesianInstruction(type, modifier, roadName, exit, dist);
        }
        if (intermediateLeg && mv != null && "arrive".equals(strOrDefault(mv, "type", ""))) {
            instructionId = "stop_" + instructionId;
        }
        return new RouteRef.Maneuver(instructionId, instruction, roadName, dist, point);
    }

    public static String buildUncertaintyNote(
            RouteRef.Profile profile,
            boolean excludeTollApplied,
            boolean fallbackUsed) {
        switch (profile) {
            case MOTOR_CAR_APPROX:
                if (fallbackUsed || !excludeTollApplied) {
                    return "Perkiraan rute motor (fallback): penghindaran tol tidak diterapkan, "
                            + "sehingga rute berbasis profil mobil ini dapat melewati jalan tol.";
                }
                return "Perkiraan rute motor: menggunakan profil mobil OSRM dengan exclude=toll "
                        + "(menghindari jalan tol). Jalur khusus roda dua tidak dijamin.";
            case FOOT:
                return "Rute jalan kaki menggunakan profil foot OSRM (FOSSGIS). "
                        + "Periksa kondisi trotoar dan penyeberangan di lapangan.";
            case CAR:
            default:
                return "Rute mobil menggunakan profil car OSRM (FOSSGIS). "
                        + "Kondisi lalu lintas dan rambu aktual dapat berubah.";
        }
    }

    public static String buildIndonesianInstruction(
            String type,
            String modifier,
            String roadName,
            int exit,
            double distanceMeters) {
        String cleanRoad = roadName == null ? "" : roadName.trim();
        String target = cleanRoad.isEmpty() ? "" : " ke " + cleanRoad;
        String jarakStr = "";
        switch (type == null ? "" : type) {
            case "depart":
                return "Mulai berangkat" + target;
            case "arrive":
                return "Tiba di tujuan";
            case "turn":
                return "Belok " + directionLabel(modifier) + target + jarakStr;
            case "new name":
                return "Lanjut di jalan " + (cleanRoad.isEmpty() ? "berikutnya" : cleanRoad) + jarakStr;
            case "merge":
                return "Gabung ke arah " + directionLabel(modifier) + target + jarakStr;
            case "on ramp":
                return "Masuk jalur on-ramp " + directionLabel(modifier) + jarakStr;
            case "off ramp":
                return "Keluar jalur " + directionLabel(modifier) + target + jarakStr;
            case "fork":
                return "Ambil percabangan " + directionLabel(modifier) + jarakStr;
            case "end of road":
                return "Di ujung jalan belok " + directionLabel(modifier) + target + jarakStr;
            case "roundabout":
            case "rotary":
                return exit > 0 ? "Masuk bundaran, ambil keluar " + exit : "Ikuti bundaran";
            case "roundabout turn":
                return "Di bundaran belok " + directionLabel(modifier) + jarakStr;
            case "continue":
                return "putar balik".equals(directionLabel(modifier))
                        ? "Putar balik" + target
                        : "Lanjutkan" + jarakStr;
            case "use lane":
                return "Gunakan jalur " + directionLabel(modifier);
            default:
                return "Lanjut" + (cleanRoad.isEmpty() ? "" : " di " + cleanRoad) + jarakStr;
        }
    }

    private static String directionLabel(String modifier) {
        switch (modifier == null ? "" : modifier) {
            case "left":
                return "kiri";
            case "right":
                return "kanan";
            case "slight left":
                return "sedikit kiri";
            case "slight right":
                return "sedikit kanan";
            case "sharp left":
                return "tajam kiri";
            case "sharp right":
                return "tajam kanan";
            case "straight":
                return "lurus";
            case "uturn":
                return "putar balik";
            default:
                return "ke depan";
        }
    }

    private static JsonObject objOrNull(JsonObject obj, String key) {
        JsonElement el = obj.get(key);
        return el != null && el.isJsonObject() ? el.getAsJsonObject() : null;
    }

    private static JsonArray arrayOrNull(JsonObject obj, String key) {
        JsonElement el = obj.get(key);
        return el != null && el.isJsonArray() ? el.getAsJsonArray() : null;
    }

    private static String strOrDefault(JsonObject obj, String key, String def) {
        JsonElement el = obj.get(key);
        if (el == null || el.isJsonNull()) {
            return def;
        }
        try {
            return el.getAsString();
        } catch (RuntimeException ignored) {
            return def;
        }
    }

    private static double doubleOrDefault(JsonObject obj, String key, double def) {
        JsonElement el = obj.get(key);
        if (el == null || el.isJsonNull()) {
            return def;
        }
        try {
            return el.getAsDouble();
        } catch (Exception ignored) {
            return def;
        }
    }

    private static int intOrDefault(JsonObject obj, String key, int def) {
        JsonElement el = obj.get(key);
        if (el == null || el.isJsonNull()) {
            return def;
        }
        try {
            return el.getAsInt();
        } catch (Exception ignored) {
            return def;
        }
    }
}
