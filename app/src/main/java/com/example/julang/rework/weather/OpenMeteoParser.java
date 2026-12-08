package com.example.julang.rework.weather;

import com.example.julang.rework.core.contracts.AppResult;
import com.example.julang.rework.core.contracts.DataProvenance;
import com.example.julang.rework.core.contracts.WeatherSnapshot;
import com.example.julang.rework.map.MapGeoMath;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Pure-Java Gson parser for Open-Meteo responses distinguishing OBSERVATION (current)
 * from FORECAST (hourly/daily) with timezone and staleness metadata ([WTH001]–[WTH004], [WTH009]).
 */
public final class OpenMeteoParser {

    public static final String OPEN_METEO_ENDPOINT = "https://api.open-meteo.com/v1/forecast";
    public static final String SOURCE_PROVIDER = "open_meteo";

    private OpenMeteoParser() {
    }

    public static String buildRequestUrl(CoordinatePrivacyMinimizer.MinimizedCoordinate coord) {
        return String.format(Locale.US,
                "%s?latitude=%.2f&longitude=%.2f"
                        + "&current=temperature_2m,relative_humidity_2m,apparent_temperature,"
                        + "is_day,precipitation,weather_code,wind_speed_10m,surface_pressure"
                        + "&hourly=temperature_2m,weather_code,precipitation_probability"
                        + "&daily=weather_code,temperature_2m_max,temperature_2m_min,"
                        + "precipitation_probability_max,sunrise,sunset"
                        + "&timezone=auto&forecast_days=7",
                OPEN_METEO_ENDPOINT,
                coord.latitude,
                coord.longitude);
    }

    public static AppResult<WeatherBundle> parse(
            String rawJson,
            String areaLabel,
            long fetchedAtEpochMs,
            long maxFreshAgeMs,
            DataProvenance provenance) {
        if (rawJson == null || rawJson.trim().isEmpty()) {
            return AppResult.error("Data cuaca kosong dari penyedia.", "Empty Open-Meteo payload", true);
        }
        final JsonObject root;
        try {
            JsonElement el = JsonParser.parseString(rawJson);
            if (!el.isJsonObject()) {
                return AppResult.error("Format data cuaca tidak valid.", "Root is not JSON object", false);
            }
            root = el.getAsJsonObject();
        } catch (Exception e) {
            return AppResult.error("Data cuaca tidak dapat dibaca.", e.getMessage(), false);
        }

        if (root.has("error") && root.get("error").isJsonPrimitive() && root.get("error").getAsBoolean()) {
            return AppResult.error("Penyedia cuaca menolak permintaan.",
                    strOrDefault(root, "reason", "Open-Meteo error"), false);
        }

        double lat = doubleOrDefault(root, "latitude", Double.NaN);
        double lng = doubleOrDefault(root, "longitude", Double.NaN);
        if (!MapGeoMath.isValidCoordinate(lat, lng)) {
            return AppResult.error("Koordinat respons cuaca tidak valid.", "Invalid coordinates in JSON", false);
        }

        String rawTz = strOrDefault(root, "timezone", "").trim();
        String ianaTimezone = rawTz.isEmpty() ? "UTC" : rawTz;
        if (!Arrays.asList(TimeZone.getAvailableIDs()).contains(ianaTimezone)) {
            return AppResult.error("Zona waktu data cuaca tidak valid.", "Invalid timezone: " + rawTz, false);
        }
        TimeZone timeZone = TimeZone.getTimeZone(ianaTimezone);
        ianaTimezone = timeZone.getID();
        String safeArea = (areaLabel == null || areaLabel.trim().isEmpty())
                ? String.format(Locale.US, "%.2f, %.2f", lat, lng)
                : areaLabel.trim();

        JsonObject current = objOrNull(root, "current");
        if (current == null) {
            return AppResult.empty("Data kondisi cuaca terkini tidak tersedia pada respons.");
        }

        Double currentTemp = doubleOrNull(current, "temperature_2m");
        if (currentTemp == null || Double.isNaN(currentTemp)) {
            return AppResult.error("Suhu cuaca saat ini tidak valid.", "Missing or malformed temperature_2m", false);
        }

        double apparentTemp = doubleOrDefault(current, "apparent_temperature", currentTemp);
        int humidity = intOrDefault(current, "relative_humidity_2m", 0);
        int currentCode = intOrDefault(current, "weather_code", -1);
        double wind = doubleOrDefault(current, "wind_speed_10m", 0.0);
        double pressure = doubleOrDefault(current, "surface_pressure", 0.0);
        boolean isDay = intOrDefault(current, "is_day", 1) == 1;
        String currentTimeStr = strOrDefault(current, "time", "");
        long effectiveFreshMs = maxFreshAgeMs > 0 ? maxFreshAgeMs : WeatherSnapshot.DEFAULT_MAX_FRESH_MS;

        WeatherSnapshot observation = new WeatherSnapshot(
                SOURCE_PROVIDER,
                WeatherSnapshot.Kind.OBSERVATION,
                safeArea,
                lat,
                lng,
                fetchedAtEpochMs,
                ianaTimezone,
                currentTemp,
                currentCode,
                null,
                null,
                effectiveFreshMs);

        List<WeatherSnapshot> hourlyList = parseHourly(
                objOrNull(root, "hourly"),
                currentTimeStr,
                safeArea,
                lat,
                lng,
                timeZone,
                fetchedAtEpochMs,
                effectiveFreshMs);

        List<WeatherBundle.DailyEntry> dailyList = parseDaily(objOrNull(root, "daily"));

        return AppResult.success(new WeatherBundle(
                observation,
                hourlyList,
                dailyList,
                null,
                null,
                null,
                ianaTimezone,
                apparentTemp,
                humidity,
                wind,
                pressure,
                isDay,
                provenance == null ? DataProvenance.PROVIDER_LIVE : provenance,
                fetchedAtEpochMs));
    }

    private static List<WeatherSnapshot> parseHourly(
            JsonObject hourly,
            String currentTimeStr,
            String areaLabel,
            double lat,
            double lng,
            TimeZone timeZone,
            long fallbackEpochMs,
            long freshMs) {
        List<WeatherSnapshot> out = new ArrayList<>();
        if (hourly == null) {
            return out;
        }
        JsonArray times = arrayOrNull(hourly, "time");
        if (times == null || times.size() == 0) {
            return out;
        }
        JsonArray temps = arrayOrNull(hourly, "temperature_2m");
        JsonArray codes = arrayOrNull(hourly, "weather_code");
        JsonArray rains = arrayOrNull(hourly, "precipitation_probability");

        String currentPrefix = currentTimeStr.length() >= 13 ? currentTimeStr.substring(0, 13) : "";
        int start = 0;
        if (!currentPrefix.isEmpty()) {
            for (int i = 0; i < times.size(); i++) {
                String t = elemStr(times, i, "");
                if (t.startsWith(currentPrefix)) {
                    start = i;
                    break;
                }
            }
        }

        for (int i = start; i < times.size() && out.size() < 24; i++) {
            String timeIso = elemStr(times, i, "");
            long epoch = parseIsoLocalTime(timeIso, timeZone, fallbackEpochMs);
            Double temp = elemDoubleOrNull(temps, i);
            int code = elemIntOrDefault(codes, i, -1);
            int rainProb = clampPercent(elemIntOrDefault(rains, i, 0));
            out.add(new WeatherSnapshot(
                    SOURCE_PROVIDER,
                    WeatherSnapshot.Kind.FORECAST,
                    areaLabel,
                    lat,
                    lng,
                    epoch,
                    timeZone.getID(),
                    temp,
                    code,
                    rainProb,
                    null,
                    freshMs));
        }
        return out;
    }

    private static List<WeatherBundle.DailyEntry> parseDaily(JsonObject daily) {
        List<WeatherBundle.DailyEntry> out = new ArrayList<>();
        if (daily == null) {
            return out;
        }
        JsonArray dates = arrayOrNull(daily, "time");
        if (dates == null) {
            return out;
        }
        JsonArray codes = arrayOrNull(daily, "weather_code");
        JsonArray tmax = arrayOrNull(daily, "temperature_2m_max");
        JsonArray tmin = arrayOrNull(daily, "temperature_2m_min");
        JsonArray rains = arrayOrNull(daily, "precipitation_probability_max");
        JsonArray sunrise = arrayOrNull(daily, "sunrise");
        JsonArray sunset = arrayOrNull(daily, "sunset");

        for (int i = 0; i < dates.size() && out.size() < 7; i++) {
            out.add(new WeatherBundle.DailyEntry(
                    elemStr(dates, i, ""),
                    elemIntOrDefault(codes, i, -1),
                    elemDoubleOrDefault(tmax, i, 0.0),
                    elemDoubleOrDefault(tmin, i, 0.0),
                    clampPercent(elemIntOrDefault(rains, i, 0)),
                    elemStr(sunrise, i, ""),
                    elemStr(sunset, i, "")));
        }
        return out;
    }

    private static long parseIsoLocalTime(String iso, TimeZone timeZone, long fallback) {
        if (iso == null || iso.isEmpty()) {
            return fallback;
        }
        try {
            SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm", Locale.US);
            fmt.setTimeZone(timeZone);
            fmt.setLenient(false);
            Date parsed = fmt.parse(iso);
            return parsed != null ? parsed.getTime() : fallback;
        } catch (Exception ignored) {
            return fallback;
        }
    }

    private static int clampPercent(int raw) {
        return Math.max(0, Math.min(100, raw));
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
        return el != null && !el.isJsonNull() ? el.getAsString() : def;
    }

    private static double doubleOrDefault(JsonObject obj, String key, double def) {
        Double v = doubleOrNull(obj, key);
        return v != null ? v : def;
    }

    private static Double doubleOrNull(JsonObject obj, String key) {
        JsonElement el = obj.get(key);
        if (el == null || el.isJsonNull()) {
            return null;
        }
        try {
            return el.getAsDouble();
        } catch (Exception ignored) {
            return null;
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

    private static String elemStr(JsonArray arr, int idx, String def) {
        if (arr == null || idx < 0 || idx >= arr.size()) {
            return def;
        }
        JsonElement el = arr.get(idx);
        return el != null && !el.isJsonNull() ? el.getAsString() : def;
    }

    private static Double elemDoubleOrNull(JsonArray arr, int idx) {
        if (arr == null || idx < 0 || idx >= arr.size()) {
            return null;
        }
        JsonElement el = arr.get(idx);
        if (el == null || el.isJsonNull()) {
            return null;
        }
        try {
            return el.getAsDouble();
        } catch (Exception ignored) {
            return null;
        }
    }

    private static double elemDoubleOrDefault(JsonArray arr, int idx, double def) {
        Double v = elemDoubleOrNull(arr, idx);
        return v != null ? v : def;
    }

    private static int elemIntOrDefault(JsonArray arr, int idx, int def) {
        if (arr == null || idx < 0 || idx >= arr.size()) {
            return def;
        }
        JsonElement el = arr.get(idx);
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
