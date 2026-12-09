package com.example.julang.rework.weather;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * Pure-Java WMO weather code catalog in Bahasa Indonesia with severity and non-emoji icon keys ([WTH009], [WTH011]).
 * Preserves full parity with legacy WeatherCodes labels and wet flags.
 */
public final class WmoWeatherCatalog {

    public enum Severity {
        NORMAL("AMAN"),
        CAUTION("WASPADA"),
        SEVERE("PERINGATAN BERAT");

        public final String badgePrefix;

        Severity(String badgePrefix) {
            this.badgePrefix = badgePrefix;
        }
    }

    public static final class Entry {
        public final int code;
        public final String label;
        public final boolean wet;
        public final Severity severity;
        public final String iconKey;
        public final boolean known;

        public Entry(int code, String label, boolean wet, Severity severity, String iconKey, boolean known) {
            this.code = code;
            this.label = label;
            this.wet = wet;
            this.severity = severity;
            this.iconKey = iconKey;
            this.known = known;
        }
    }

    private static final Map<Integer, Entry> ENTRIES;

    static {
        Map<Integer, Entry> m = new HashMap<>();
        put(m, 0, "Cerah", false, Severity.NORMAL, "rw_design_ic_weather");
        put(m, 1, "Sebagian besar cerah", false, Severity.NORMAL, "rw_design_ic_weather");
        put(m, 2, "Berawan", false, Severity.NORMAL, "rw_design_ic_weather");
        put(m, 3, "Mendung", false, Severity.NORMAL, "rw_design_ic_weather");
        put(m, 45, "Berkabut", false, Severity.CAUTION, "rw_design_ic_warning");
        put(m, 48, "Berkabut", false, Severity.CAUTION, "rw_design_ic_warning");
        put(m, 51, "Gerimis", true, Severity.CAUTION, "rw_design_ic_weather");
        put(m, 53, "Gerimis", true, Severity.CAUTION, "rw_design_ic_weather");
        put(m, 55, "Gerimis", true, Severity.CAUTION, "rw_design_ic_weather");
        put(m, 56, "Gerimis beku", true, Severity.CAUTION, "rw_design_ic_warning");
        put(m, 57, "Gerimis beku", true, Severity.CAUTION, "rw_design_ic_warning");
        put(m, 61, "Hujan ringan", true, Severity.CAUTION, "rw_design_ic_weather");
        put(m, 63, "Hujan sedang", true, Severity.CAUTION, "rw_design_ic_warning");
        put(m, 65, "Hujan lebat", true, Severity.SEVERE, "rw_design_ic_warning");
        put(m, 66, "Hujan beku", true, Severity.SEVERE, "rw_design_ic_warning");
        put(m, 67, "Hujan beku", true, Severity.SEVERE, "rw_design_ic_warning");
        put(m, 71, "Salju", true, Severity.CAUTION, "rw_design_ic_weather");
        put(m, 73, "Salju", true, Severity.CAUTION, "rw_design_ic_weather");
        put(m, 75, "Salju", true, Severity.SEVERE, "rw_design_ic_warning");
        put(m, 77, "Butir salju", true, Severity.CAUTION, "rw_design_ic_weather");
        put(m, 80, "Hujan lokal", true, Severity.CAUTION, "rw_design_ic_weather");
        put(m, 81, "Hujan lokal", true, Severity.CAUTION, "rw_design_ic_warning");
        put(m, 82, "Hujan lokal", true, Severity.SEVERE, "rw_design_ic_warning");
        put(m, 85, "Hujan salju", true, Severity.CAUTION, "rw_design_ic_warning");
        put(m, 86, "Hujan salju", true, Severity.SEVERE, "rw_design_ic_warning");
        put(m, 95, "Badai petir", true, Severity.SEVERE, "rw_design_ic_warning");
        put(m, 96, "Badai petir dan es", true, Severity.SEVERE, "rw_design_ic_warning");
        put(m, 99, "Badai petir dan es", true, Severity.SEVERE, "rw_design_ic_warning");
        ENTRIES = Collections.unmodifiableMap(m);
    }

    private static void put(Map<Integer, Entry> m, int code, String label, boolean wet,
                            Severity severity, String iconKey) {
        m.put(code, new Entry(code, label, wet, severity, iconKey, true));
    }

    private WmoWeatherCatalog() {
    }

    public static Entry lookup(Integer weatherCode) {
        if (weatherCode == null) {
            return new Entry(-1, "Cuaca tidak diketahui", false,
                    Severity.CAUTION, "rw_design_ic_info_help", false);
        }
        Entry e = ENTRIES.get(weatherCode);
        if (e != null) {
            return e;
        }
        return new Entry(weatherCode, "Cuaca tidak diketahui", false,
                Severity.CAUTION, "rw_design_ic_info_help", false);
    }

    public static String resolveVisualIconKey(int weatherCode, boolean isNight) {
        if (weatherCode == 95 || weatherCode == 96 || weatherCode == 99) {
            return "storm";
        }
        if ((weatherCode >= 61 && weatherCode <= 67)
                || (weatherCode >= 71 && weatherCode <= 77)
                || (weatherCode >= 80 && weatherCode <= 86)) {
            return "rain";
        }
        if (weatherCode >= 51 && weatherCode <= 57) {
            return "drizzle";
        }
        if (weatherCode == 3 || weatherCode == 45 || weatherCode == 48) {
            return "cloud";
        }
        if (weatherCode == 2) {
            return isNight ? "night" : "partly_cloudy";
        }
        return isNight ? "night" : "sun";
    }

    public static String travelCaution(int code, int rainChancePercent) {
        Entry e = lookup(code);
        if (!e.known) {
            return "Kode cuaca tidak dikenal (" + code + "). Tetap waspada dan periksa informasi resmi BMKG sebelum berangkat.";
        }
        if (e.severity == Severity.SEVERE) {
            return "Sebaiknya tunda aktivitas luar ruang. Pilih museum, keraton, atau ruang tertutup sambil memantau peringatan resmi BMKG.";
        }
        if (e.wet || rainChancePercent >= 65) {
            return "Peluang hujan cukup tinggi. Siapkan jas hujan dan utamakan destinasi beratap; prakiraan dapat berubah.";
        }
        if (e.severity == Severity.NORMAL && rainChancePercent < 25) {
            return "Prakiraan cukup mendukung untuk jelajah luar ruang. Tetap periksa kondisi lapangan secara berkala.";
        }
        return "Prakiraan relatif stabil. Bawa air minum dan pantau pembaruan cuaca sebelum berpindah lokasi.";
    }
}
