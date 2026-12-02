package com.example.julang.data;

import android.content.Context;

import com.example.julang.R;

/** Pemetaan kode cuaca WMO Open-Meteo ke bahasa Indonesia dan tema visual. */
public final class WeatherCodes {

    public static final int KIND_SUNNY = 0;
    public static final int KIND_CLOUDY = 1;
    public static final int KIND_RAIN = 2;
    public static final int KIND_STORM = 3;
    public static final int KIND_NIGHT = 4;

    public static final class Condition {
        public final String label;
        public final String emoji;
        public final int kind;
        public final boolean rainy;

        Condition(String label, String emoji, int kind, boolean rainy) {
            this.label = label;
            this.emoji = emoji;
            this.kind = kind;
            this.rainy = rainy;
        }
    }

    private WeatherCodes() {
    }

    public static Condition of(int code) {
        switch (code) {
            case 0:
                return new Condition("Cerah", "☀️", KIND_SUNNY, false);
            case 1:
                return new Condition("Sebagian besar cerah", "🌤️", KIND_SUNNY, false);
            case 2:
                return new Condition("Berawan", "⛅", KIND_CLOUDY, false);
            case 3:
                return new Condition("Mendung", "☁️", KIND_CLOUDY, false);
            case 45:
            case 48:
                return new Condition("Berkabut", "🌫️", KIND_CLOUDY, false);
            case 51:
            case 53:
            case 55:
                return new Condition("Gerimis", "🌦️", KIND_RAIN, true);
            case 56:
            case 57:
                return new Condition("Gerimis beku", "🌧️", KIND_RAIN, true);
            case 61:
                return new Condition("Hujan ringan", "🌦️", KIND_RAIN, true);
            case 63:
                return new Condition("Hujan sedang", "🌧️", KIND_RAIN, true);
            case 65:
                return new Condition("Hujan lebat", "🌧️", KIND_RAIN, true);
            case 66:
            case 67:
                return new Condition("Hujan beku", "🌧️", KIND_RAIN, true);
            case 71:
            case 73:
            case 75:
                return new Condition("Salju", "❄️", KIND_RAIN, true);
            case 77:
                return new Condition("Butir salju", "🌨️", KIND_RAIN, true);
            case 80:
            case 81:
            case 82:
                return new Condition("Hujan lokal", "🌦️", KIND_RAIN, true);
            case 85:
            case 86:
                return new Condition("Hujan salju", "🌨️", KIND_RAIN, true);
            case 95:
                return new Condition("Badai petir", "⛈️", KIND_STORM, true);
            case 96:
            case 99:
                return new Condition("Badai petir dan es", "⛈️", KIND_STORM, true);
            default:
                return new Condition("Cuaca tidak diketahui", "🌡️", KIND_CLOUDY, false);
        }
    }

    public static String label(int code) {
        return of(code).label;
    }

    public static String emoji(int code) {
        return of(code).emoji;
    }

    public static int startColor(Context context, int code, boolean night) {
        if (night) {
            return context.getColor(R.color.weather_night_start);
        }
        Condition c = of(code);
        if (c.kind == KIND_SUNNY) {
            return context.getColor(R.color.weather_sunny_start);
        }
        if (c.kind == KIND_RAIN || c.kind == KIND_STORM) {
            return context.getColor(R.color.weather_rain_start);
        }
        return context.getColor(R.color.weather_cloud_start);
    }

    public static int endColor(Context context, int code, boolean night) {
        if (night) {
            return context.getColor(R.color.weather_night_end);
        }
        Condition c = of(code);
        if (c.kind == KIND_SUNNY) {
            return context.getColor(R.color.weather_sunny_end);
        }
        if (c.kind == KIND_RAIN || c.kind == KIND_STORM) {
            return context.getColor(R.color.weather_rain_end);
        }
        return context.getColor(R.color.weather_cloud_end);
    }

    /** Saran singkat berdasarkan kode cuaca dan peluang hujan. */
    public static String recommendation(int code, int rainChance) {
        Condition c = of(code);
        if (c.kind == KIND_STORM) {
            return "Sebaiknya tunda aktivitas luar ruang. Pilih museum, keraton, atau ruang diskusi "
                    + "sambil menunggu badai mereda.";
        }
        if (c.rainy || rainChance >= 65) {
            return "Peluang hujan cukup tinggi. Bawa jas hujan dan utamakan destinasi beratap "
                    + "seperti museum, keraton, atau masjid bersejarah.";
        }
        if (c.kind == KIND_SUNNY && rainChance < 25) {
            return "Cuaca bersahabat untuk jelajah luar ruang. Waktu terbaik adalah pagi atau "
                    + "sore agar tidak terlalu terik.";
        }
        return "Cuaca cukup stabil untuk berjalan santai. Siapkan air minum dan periksa "
                + "kondisi jalur sebelum berangkat.";
    }
}
