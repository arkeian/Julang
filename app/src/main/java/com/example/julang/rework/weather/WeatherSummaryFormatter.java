package com.example.julang.rework.weather;

import com.example.julang.rework.core.contracts.WeatherSnapshot;

import java.util.Locale;

/**
 * Accessible Bahasa Indonesia weather summaries, staleness age notes, color-independent warning badges,
 * and non-guaranteed forecast disclaimers ([WTH002], [WTH006], [WTH007], [WTH011], [WTH012]).
 */
public final class WeatherSummaryFormatter {

    private WeatherSummaryFormatter() {
    }

    public static String formatAgeIndonesian(long ageMs) {
        if (ageMs < 0) {
            return "baru saja";
        }
        long minutes = ageMs / 60_000L;
        if (minutes < 1) {
            return "baru saja";
        }
        if (minutes < 60) {
            return minutes + " menit lalu";
        }
        long hours = minutes / 60L;
        return hours + " jam lalu";
    }

    public static String formatStalenessStatus(WeatherSnapshot snapshot, long nowEpochMs) {
        if (snapshot == null) {
            return "[PERINGATAN] Data cuaca belum tersedia.";
        }
        String age = formatAgeIndonesian(nowEpochMs - snapshot.getObservedOrIssuedAtEpochMs());
        if (snapshot.isStaleAt(nowEpochMs)) {
            return "[KEDALUWARSA · " + age + "] Data bukan kondisi terkini; muat ulang saat daring.";
        }
        return "[TERKINI · " + age + "] Zona waktu: " + snapshot.getIanaTimezone();
    }

    public static String formatConditionBadge(WmoWeatherCatalog.Entry entry) {
        return "[" + entry.severity.badgePrefix + "] " + entry.label;
    }

    public static String formatObservationSummary(WeatherBundle bundle, long nowEpochMs) {
        WeatherSnapshot obs = bundle.observation;
        WmoWeatherCatalog.Entry entry = WmoWeatherCatalog.lookup(obs.getWeatherCode());
        String temp = obs.getTemperatureCelsius() == null
                ? "--" : String.format(Locale.US, "%.0f°C", obs.getTemperatureCelsius());
        String age = formatAgeIndonesian(nowEpochMs - obs.getObservedOrIssuedAtEpochMs());
        String kindLabel = obs.getKind() == WeatherSnapshot.Kind.OBSERVATION
                ? "Pengamatan terkini (model Open-Meteo)"
                : "Prakiraan";
        return kindLabel + " di " + obs.getAreaLabel() + ": "
                + formatConditionBadge(entry) + ", suhu " + temp
                + ", kelembapan " + bundle.humidityPercent + "%, angin "
                + String.format(Locale.US, "%.0f km/j", bundle.windSpeedKmh)
                + ". Diperbarui " + age + " (" + obs.getIanaTimezone() + ").";
    }

    public static String formatTravelGuidance(WeatherBundle bundle) {
        int code = bundle.observation.getWeatherCode() != null
                ? bundle.observation.getWeatherCode() : -1;
        int rainChance = bundle.hourlyForecasts.isEmpty() || bundle.hourlyForecasts.get(0).getRainProbabilityPercent() == null
                ? 0 : bundle.hourlyForecasts.get(0).getRainProbabilityPercent();
        String base = WmoWeatherCatalog.travelCaution(code, rainChance);
        String disclaimer = " Prakiraan bersifat indikatif, bukan jaminan cuaca; rujuk peringatan resmi BMKG bila tersedia.";
        if (bundle.officialWarning != null && bundle.warningHeadline != null) {
            return "[PERINGATAN RESMI BMKG] " + bundle.warningHeadline + " — " + base + disclaimer;
        }
        return base + disclaimer;
    }
}
