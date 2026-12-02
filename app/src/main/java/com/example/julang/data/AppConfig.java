package com.example.julang.data;

import org.maplibre.android.geometry.LatLng;

/**
 * Konstanta global Julang: endpoint layanan gratis, gaya peta, dan preferensi.
 */
public final class AppConfig {

    private AppConfig() {
    }

    public static final String PREFS = "julang_prefs";
    public static final String WEATHER_CACHE = "julang_weather_cache";
    public static final String CHAT_DB = "julang_chat.db";

    public static final String UA = "Julang/1.0 (Kelompok 12; aplikasi edukasi budaya)";

    // Peta vektor gratis tanpa API key.
    public static final String MAP_STYLE_LIGHT = "https://tiles.openfreemap.org/styles/liberty";
    public static final String MAP_STYLE_DARK = "https://tiles.openfreemap.org/styles/dark";

    // Routing gratis (OSRM FOSSGIS, dipakai situs openstreetmap.org).
    public static final String OSRM_CAR =
            "https://routing.openstreetmap.de/routed-car/route/v1/driving/";
    public static final String OSRM_FOOT =
            "https://routing.openstreetmap.de/routed-foot/route/v1/foot/";

    // Cuaca gratis tanpa API key.
    public static final String OPEN_METEO =
            "https://api.open-meteo.com/v1/forecast";

    // Gemini Interactions API (opsional).
    public static final String GEMINI_INTERACTIONS =
            "https://generativelanguage.googleapis.com/v1beta/interactions";
    public static final String GEMINI_API_REVISION = "2026-05-20";
    public static final String DEFAULT_GEMINI_MODEL = "gemini-3.5-flash-lite";

    // Tampilan awal peta: Indonesia.
    public static final LatLng INDONESIA = new LatLng(-2.5489, 118.0149);
    public static final float INDONESIA_ZOOM = 4.35f;

    // Titik awal dekat kampus ITS untuk demo jika GPS belum tersedia.
    public static final LatLng SURABAYA = new LatLng(-7.28197, 112.79532);

    public static final String FIREBASE_ROOMS = "rooms";
}
