package com.example.julang.data;

import android.content.Context;
import android.location.Location;

import com.example.julang.util.GeoUtils;

/** Orkestrasi AI: Gemini kalau tersedia, fallback ML Kit on-device. */
public class AiCultureService {

    public interface Callback {
        void onResult(AiResult result);

        void onError(String message);
    }

    private final Context context;
    private final CultureRepository repository;

    public AiCultureService(Context context, CultureRepository repository) {
        this.context = context.getApplicationContext();
        this.repository = repository;
    }

    public void analyze(android.graphics.Bitmap bitmap, CulturePlace selected,
                        Location location, WeatherData weather, Callback callback) {
        CulturePlace nearest = selected;
        if (nearest == null && location != null) {
            nearest = repository.nearestOne(location);
        }
        final CulturePlace nearestPlace = nearest;
        String key = AppPrefs.getGeminiKey(context);
        if (!key.isEmpty()) {
            GeminiCultureAnalyzer gemini = new GeminiCultureAnalyzer(
                    context, key, AppPrefs.getGeminiModel(context), repository);
            gemini.analyze(bitmap, nearestPlace, location, weather,
                    new GeminiCultureAnalyzer.Callback() {
                        @Override
                        public void onSuccess(AiResult result) {
                            callback.onResult(result);
                        }

                        @Override
                        public void onError(String message) {
                            fallback(bitmap, nearestPlace, location, weather,
                                    "Gemini tidak dipakai: " + message, callback);
                        }
                    });
        } else {
            fallback(bitmap, nearestPlace, location, weather,
                    "Gemini API key belum diatur; memakai analisis on-device.", callback);
        }
    }

    private void fallback(android.graphics.Bitmap bitmap, CulturePlace nearest,
                          Location location, WeatherData weather, String reason,
                          Callback callback) {
        MlKitCultureAnalyzer mlKit = new MlKitCultureAnalyzer(context, repository);
        mlKit.analyze(bitmap, nearest, location, weather, reason,
                new MlKitCultureAnalyzer.Callback() {
                    @Override
                    public void onSuccess(AiResult result) {
                        callback.onResult(result);
                    }

                    @Override
                    public void onError(String message) {
                        callback.onError(message);
                    }
                });
    }

    public String modeLabel() {
        if (!AppPrefs.getGeminiKey(context).isEmpty()) {
            return "Gemini · " + AppPrefs.getGeminiModel(context);
        }
        return "ML Kit on-device";
    }

    public String nearestLabel(CulturePlace nearest, Location location) {
        if (nearest == null) {
            return "Belum ada destinasi terdekat";
        }
        if (location == null) {
            return nearest.name;
        }
        return nearest.name + " · " + GeoUtils.fmtJarak(nearest.distanceMeters(location));
    }
}
