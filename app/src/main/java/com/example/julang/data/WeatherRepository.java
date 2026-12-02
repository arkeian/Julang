package com.example.julang.data;

import android.content.Context;
import android.content.SharedPreferences;
import android.location.Location;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import org.json.JSONObject;

import java.util.Locale;

/**
 * Repositori cuaca Open-Meteo (tanpa API key) dengan cache lokal.
 * Callback dikirim di main thread.
 */
public class WeatherRepository {

    private static final String TAG = "WeatherRepository";
    private static final long CACHE_FRESH_MS = 30 * 60 * 1000L;

    private final Context context;
    private final SharedPreferences cache;
    private final Handler main = new Handler(Looper.getMainLooper());

    public interface Callback {
        void onSuccess(WeatherData data);

        void onError(String message, WeatherData cached);
    }

    public WeatherRepository(Context context) {
        this.context = context.getApplicationContext();
        this.cache = context.getSharedPreferences(AppConfig.WEATHER_CACHE, Context.MODE_PRIVATE);
    }

    public void fetch(double lat, double lng, String label, Callback cb) {
        String key = cacheKey(lat, lng);
        String cachedJson = cache.getString(key, "");
        long cachedAt = cache.getLong(key + "_at", 0);
        if (!cachedJson.isEmpty() && System.currentTimeMillis() - cachedAt < CACHE_FRESH_MS) {
            try {
                WeatherData data = WeatherData.parse(
                        new JSONObject(cachedJson), label, cachedAt, true);
                main.post(() -> cb.onSuccess(data));
                return;
            } catch (Exception ignored) {
            }
        }

        String url = buildUrl(lat, lng);
        HttpFetcher.get(url, new HttpFetcher.Callback() {
            @Override
            public void onSuccess(String body) {
                try {
                    WeatherData data = WeatherData.parse(
                            new JSONObject(body), label, System.currentTimeMillis(), false);
                    cache.edit().putString(key, body)
                            .putLong(key + "_at", data.fetchedAt).apply();
                    main.post(() -> cb.onSuccess(data));
                } catch (Exception e) {
                    Log.e(TAG, "Gagal parse cuaca", e);
                    fallback(cachedJson, cachedAt, label, "Data cuaca tidak dapat dibaca", cb);
                }
            }

            @Override
            public void onError(String message) {
                Log.w(TAG, "Cuaca gagal: " + message);
                fallback(cachedJson, cachedAt, label, message, cb);
            }
        });
    }

    public void fetch(Location location, String label, Callback cb) {
        if (location == null) {
            main.post(() -> cb.onError("Lokasi belum tersedia", null));
            return;
        }
        fetch(location.getLatitude(), location.getLongitude(), label, cb);
    }

    public void fetch(CulturePlace place, Callback cb) {
        if (place == null) {
            main.post(() -> cb.onError("Destinasi belum dipilih", null));
            return;
        }
        fetch(place.lat, place.lng, place.name, cb);
    }

    private void fallback(String cachedJson, long cachedAt, String label,
                          String error, Callback cb) {
        if (!cachedJson.isEmpty()) {
            try {
                WeatherData data = WeatherData.parse(
                        new JSONObject(cachedJson), label, cachedAt, true);
                main.post(() -> cb.onSuccess(data));
                return;
            } catch (Exception ignored) {
            }
        }
        main.post(() -> cb.onError(error, null));
    }

    private String buildUrl(double lat, double lng) {
        String coords = String.format(Locale.US, "latitude=%.4f&longitude=%.4f", lat, lng);
        String params = "&current=temperature_2m,relative_humidity_2m,apparent_temperature,"
                + "is_day,precipitation,weather_code,wind_speed_10m,surface_pressure"
                + "&hourly=temperature_2m,weather_code,precipitation_probability"
                + "&daily=weather_code,temperature_2m_max,temperature_2m_min,"
                + "precipitation_probability_max,sunrise,sunset"
                + "&timezone=auto&forecast_days=7";
        return AppConfig.OPEN_METEO + "?" + coords + params;
    }

    private String cacheKey(double lat, double lng) {
        return String.format(Locale.US, "weather_%.3f_%.3f", lat, lng);
    }

    public static String placeLabel(CulturePlace place, Location location) {
        if (place != null) {
            return place.name;
        }
        if (location != null) {
            return String.format(Locale.US, "%.4f, %.4f",
                    location.getLatitude(), location.getLongitude());
        }
        return "Lokasi tidak diketahui";
    }
}

