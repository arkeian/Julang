package com.example.julang.rework.weather;

import com.example.julang.rework.core.contracts.AppResult;
import com.example.julang.rework.core.contracts.ContractIds;
import com.example.julang.rework.core.contracts.WeatherSnapshot;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.Arrays;
import java.util.Locale;
import java.util.TimeZone;

/** Pure-Java Gson parser seam for official Indonesian BMKG weather warnings. */
public final class BmkgWarningParser {

    public static final String SOURCE_PROVIDER = "bmkg_indonesia";

    public static final class WarningPayload {
        public final WeatherSnapshot snapshot;
        public final WmoWeatherCatalog.Severity severity;
        public final String headline;
        public final String description;

        public WarningPayload(WeatherSnapshot snapshot, WmoWeatherCatalog.Severity severity,
                              String headline, String description) {
            this.snapshot = snapshot;
            this.severity = severity;
            this.headline = headline;
            this.description = description;
        }
    }

    private BmkgWarningParser() {}

    public static AppResult<WarningPayload> parse(String rawJson) {
        if (rawJson == null || rawJson.trim().isEmpty()) {
            return AppResult.empty("Belum ada data peringatan dini BMKG.");
        }
        final JsonObject root;
        try {
            JsonElement el = JsonParser.parseString(rawJson);
            if (!el.isJsonObject()) return AppResult.error("Format peringatan BMKG tidak valid.", "Not a JSON object", false);
            root = el.getAsJsonObject();
        } catch (Exception e) {
            return AppResult.error("Gagal membaca peringatan BMKG.", e.getMessage(), false);
        }

        String severityRaw = str(root, "severity", "NONE").trim().toUpperCase(Locale.ROOT);
        String headline = str(root, "headline", "").trim();
        String description = str(root, "description", "").trim();
        if ("NONE".equals(severityRaw) || headline.isEmpty()) {
            return AppResult.empty("Tidak ada peringatan dini BMKG aktif untuk wilayah ini.");
        }

        WmoWeatherCatalog.Severity severity = "SEVERE".equals(severityRaw)
                ? WmoWeatherCatalog.Severity.SEVERE : WmoWeatherCatalog.Severity.CAUTION;
        String area = str(root, "area", "Indonesia").trim();
        String tzRaw = str(root, "timezone", "Asia/Jakarta").trim();
        if (tzRaw.isEmpty() || !Arrays.asList(TimeZone.getAvailableIDs()).contains(tzRaw)) {
            return AppResult.error("Zona waktu peringatan BMKG tidak valid.", "Invalid tz: " + tzRaw, false);
        }

        String sourceUrl = str(root, "sourceUrl", "").trim();
        if (!sourceUrl.toLowerCase(Locale.ROOT).startsWith("https://")) {
            return AppResult.error("Tautan sumber peringatan BMKG harus menggunakan HTTPS yang valid.",
                    "Unsafe or missing sourceUrl", false);
        }
        try {
            ContractIds.requireSafeUri("warningSourceUrl", sourceUrl);
        } catch (IllegalArgumentException e) {
            return AppResult.error("Tautan sumber peringatan BMKG tidak aman.", e.getMessage(), false);
        }

        WeatherSnapshot snapshot = new WeatherSnapshot(
                SOURCE_PROVIDER, WeatherSnapshot.Kind.WARNING, area, null, null,
                lng(root, "issuedAtEpochMs", 0L), TimeZone.getTimeZone(tzRaw).getID(),
                null, severity == WmoWeatherCatalog.Severity.SEVERE ? 95 : 65, null, sourceUrl,
                lng(root, "maxFreshAgeMs", WeatherSnapshot.DEFAULT_MAX_FRESH_MS));
        return AppResult.success(new WarningPayload(snapshot, severity, headline, description));
    }

    private static String str(JsonObject o, String k, String d) {
        JsonElement e = o.get(k);
        return e != null && !e.isJsonNull() ? e.getAsString() : d;
    }

    private static long lng(JsonObject o, String k, long d) {
        JsonElement e = o.get(k);
        if (e == null || e.isJsonNull()) return d;
        try { return e.getAsLong(); } catch (Exception ignored) { return d; }
    }
}
