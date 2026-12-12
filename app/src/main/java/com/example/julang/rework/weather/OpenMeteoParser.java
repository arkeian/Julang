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

/** Pure-Java Gson parser for Open-Meteo responses distinguishing OBSERVATION from FORECAST. */
public final class OpenMeteoParser {

    public static final String OPEN_METEO_ENDPOINT = "https://api.open-meteo.com/v1/forecast";
    public static final String SOURCE_PROVIDER = "open_meteo";

    private OpenMeteoParser() {}

    public static String buildRequestUrl(CoordinatePrivacyMinimizer.MinimizedCoordinate coord) {
        return String.format(Locale.US,
                "%s?latitude=%.2f&longitude=%.2f"
                        + "&current=temperature_2m,relative_humidity_2m,apparent_temperature,"
                        + "is_day,precipitation,weather_code,wind_speed_10m,surface_pressure"
                        + "&hourly=temperature_2m,weather_code,precipitation_probability"
                        + "&daily=weather_code,temperature_2m_max,temperature_2m_min,"
                        + "precipitation_probability_max,sunrise,sunset"
                        + "&timezone=auto&forecast_days=7",
                OPEN_METEO_ENDPOINT, coord.latitude, coord.longitude);
    }

    public static AppResult<WeatherBundle> parse(
            String rawJson, String areaLabel, long fetchedAtEpochMs, long maxFreshAgeMs, DataProvenance provenance) {
        if (rawJson == null || rawJson.trim().isEmpty()) {
            return AppResult.error("Data cuaca kosong dari penyedia.", "Empty Open-Meteo payload", true);
        }
        final JsonObject root;
        try {
            JsonElement el = JsonParser.parseString(rawJson);
            if (!el.isJsonObject()) return AppResult.error("Format data cuaca tidak valid.", "Root is not JSON object", false);
            root = el.getAsJsonObject();
        } catch (Exception e) {
            return AppResult.error("Data cuaca tidak dapat dibaca.", e.getMessage(), false);
        }

        if (root.has("error") && root.get("error").isJsonPrimitive() && root.get("error").getAsBoolean()) {
            return AppResult.error("Penyedia cuaca menolak permintaan.", str(root, "reason", "Open-Meteo error"), false);
        }

        double lat = dbl(root, "latitude", Double.NaN);
        double lng = dbl(root, "longitude", Double.NaN);
        if (!MapGeoMath.isValidCoordinate(lat, lng)) {
            return AppResult.error("Koordinat respons cuaca tidak valid.", "Invalid coordinates in JSON", false);
        }

        String rawTz = str(root, "timezone", "").trim();
        String ianaTimezone = rawTz.isEmpty() ? "UTC" : rawTz;
        if (!Arrays.asList(TimeZone.getAvailableIDs()).contains(ianaTimezone)) {
            return AppResult.error("Zona waktu data cuaca tidak valid.", "Invalid timezone: " + rawTz, false);
        }
        TimeZone timeZone = TimeZone.getTimeZone(ianaTimezone);
        ianaTimezone = timeZone.getID();
        String safeArea = (areaLabel == null || areaLabel.trim().isEmpty())
                ? String.format(Locale.US, "%.2f, %.2f", lat, lng) : areaLabel.trim();

        JsonObject current = obj(root, "current");
        if (current == null) return AppResult.empty("Data kondisi cuaca terkini tidak tersedia pada respons.");

        Double currentTemp = dblNull(current.get("temperature_2m"));
        if (currentTemp == null || Double.isNaN(currentTemp)) {
            return AppResult.error("Suhu cuaca saat ini tidak valid.", "Missing or malformed temperature_2m", false);
        }

        long freshMs = maxFreshAgeMs > 0 ? maxFreshAgeMs : WeatherSnapshot.DEFAULT_MAX_FRESH_MS;
        WeatherSnapshot obs = new WeatherSnapshot(
                SOURCE_PROVIDER, WeatherSnapshot.Kind.OBSERVATION, safeArea, lat, lng,
                fetchedAtEpochMs, ianaTimezone, currentTemp, intVal(current.get("weather_code"), -1), null, null, freshMs);

        List<WeatherSnapshot> hourly = parseHourly(obj(root, "hourly"), str(current, "time", ""),
                safeArea, lat, lng, timeZone, fetchedAtEpochMs, freshMs);
        List<WeatherBundle.DailyEntry> daily = parseDaily(obj(root, "daily"));

        return AppResult.success(new WeatherBundle(
                obs, hourly, daily, null, null, null, ianaTimezone,
                dbl(current, "apparent_temperature", currentTemp),
                intVal(current.get("relative_humidity_2m"), 0),
                dbl(current, "wind_speed_10m", 0.0),
                dbl(current, "surface_pressure", 0.0),
                intVal(current.get("is_day"), 1) == 1,
                provenance == null ? DataProvenance.PROVIDER_LIVE : provenance,
                fetchedAtEpochMs));
    }

    private static List<WeatherSnapshot> parseHourly(
            JsonObject hourly, String currentTimeStr, String areaLabel,
            double lat, double lng, TimeZone tz, long fallbackMs, long freshMs) {
        List<WeatherSnapshot> out = new ArrayList<>();
        JsonArray times = hourly == null ? null : arr(hourly, "time");
        if (times == null || times.size() == 0) return out;
        JsonArray temps = arr(hourly, "temperature_2m");
        JsonArray codes = arr(hourly, "weather_code");
        JsonArray rains = arr(hourly, "precipitation_probability");

        String prefix = currentTimeStr.length() >= 13 ? currentTimeStr.substring(0, 13) : "";
        int start = 0;
        if (!prefix.isEmpty()) {
            for (int i = 0; i < times.size(); i++) {
                if (elemStr(times, i).startsWith(prefix)) { start = i; break; }
            }
        }
        for (int i = start; i < times.size() && out.size() < 24; i++) {
            out.add(new WeatherSnapshot(
                    SOURCE_PROVIDER, WeatherSnapshot.Kind.FORECAST, areaLabel, lat, lng,
                    parseIsoLocalTime(elemStr(times, i), tz, fallbackMs), tz.getID(),
                    dblNull(elem(temps, i)), intVal(elem(codes, i), -1),
                    clampPercent(intVal(elem(rains, i), 0)), null, freshMs));
        }
        return out;
    }

    private static List<WeatherBundle.DailyEntry> parseDaily(JsonObject daily) {
        List<WeatherBundle.DailyEntry> out = new ArrayList<>();
        JsonArray dates = daily == null ? null : arr(daily, "time");
        if (dates == null) return out;
        JsonArray codes = arr(daily, "weather_code");
        JsonArray tmax = arr(daily, "temperature_2m_max");
        JsonArray tmin = arr(daily, "temperature_2m_min");
        JsonArray rains = arr(daily, "precipitation_probability_max");
        JsonArray sunrise = arr(daily, "sunrise");
        JsonArray sunset = arr(daily, "sunset");

        for (int i = 0; i < dates.size() && out.size() < 7; i++) {
            Double hi = dblNull(elem(tmax, i));
            Double lo = dblNull(elem(tmin, i));
            out.add(new WeatherBundle.DailyEntry(
                    elemStr(dates, i), intVal(elem(codes, i), -1),
                    hi != null ? hi : 0.0, lo != null ? lo : 0.0,
                    clampPercent(intVal(elem(rains, i), 0)),
                    elemStr(sunrise, i), elemStr(sunset, i)));
        }
        return out;
    }

    private static long parseIsoLocalTime(String iso, TimeZone tz, long fallback) {
        if (iso.isEmpty()) return fallback;
        try {
            SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm", Locale.US);
            fmt.setTimeZone(tz);
            fmt.setLenient(false);
            Date parsed = fmt.parse(iso);
            return parsed != null ? parsed.getTime() : fallback;
        } catch (Exception ignored) { return fallback; }
    }

    private static int clampPercent(int raw) { return Math.max(0, Math.min(100, raw)); }
    private static JsonObject obj(JsonObject o, String k) { JsonElement e = o.get(k); return e != null && e.isJsonObject() ? e.getAsJsonObject() : null; }
    private static JsonArray arr(JsonObject o, String k) { JsonElement e = o.get(k); return e != null && e.isJsonArray() ? e.getAsJsonArray() : null; }
    private static JsonElement elem(JsonArray a, int i) { return a != null && i >= 0 && i < a.size() ? a.get(i) : null; }
    private static String str(JsonObject o, String k, String d) { JsonElement e = o.get(k); return e != null && !e.isJsonNull() ? e.getAsString() : d; }
    private static String elemStr(JsonArray a, int i) { JsonElement e = elem(a, i); return e != null && !e.isJsonNull() ? e.getAsString() : ""; }
    private static double dbl(JsonObject o, String k, double d) { Double v = dblNull(o.get(k)); return v != null ? v : d; }

    private static Double dblNull(JsonElement e) {
        if (e == null || e.isJsonNull()) return null;
        try { return e.getAsDouble(); } catch (Exception ignored) { return null; }
    }

    private static int intVal(JsonElement e, int d) {
        if (e == null || e.isJsonNull()) return d;
        try { return e.getAsInt(); } catch (Exception ignored) { return d; }
    }
}
