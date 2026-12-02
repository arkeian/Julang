package com.example.julang.data;

import android.content.Context;
import android.content.SharedPreferences;

import com.example.julang.BuildConfig;

/** Preferensi pengguna dan konfigurasi lokal. */
public final class AppPrefs {

    private static final String KEY_DISPLAY_NAME = "display_name";
    private static final String KEY_GEMINI_OVERRIDE_SET = "gemini_override_set";
    private static final String KEY_GEMINI_OVERRIDE = "gemini_override";
    private static final String KEY_GEMINI_MODEL_OVERRIDE = "gemini_model_override";
    private static final String KEY_LOCATION_ASKED = "location_asked";
    private static final String KEY_ONBOARDED = "onboarded";
    private static final String KEY_ROUTE_MODE = "route_mode";
    private static final String KEY_LAST_PLACE = "last_place";

    private AppPrefs() {
    }

    public static SharedPreferences get(Context context) {
        return context.getSharedPreferences(AppConfig.PREFS, Context.MODE_PRIVATE);
    }

    public static String getDisplayName(Context context) {
        String name = get(context).getString(KEY_DISPLAY_NAME, "");
        if (name == null || name.trim().isEmpty()) {
            return "Pengunjung";
        }
        return name.trim();
    }

    public static void setDisplayName(Context context, String name) {
        get(context).edit().putString(KEY_DISPLAY_NAME,
                name == null ? "" : name.trim()).apply();
    }

    public static boolean hasDisplayName(Context context) {
        String name = get(context).getString(KEY_DISPLAY_NAME, "");
        return name != null && !name.trim().isEmpty();
    }

    public static String getGeminiKey(Context context) {
        SharedPreferences p = get(context);
        if (p.getBoolean(KEY_GEMINI_OVERRIDE_SET, false)) {
            return p.getString(KEY_GEMINI_OVERRIDE, "");
        }
        return BuildConfig.GEMINI_API_KEY == null ? "" : BuildConfig.GEMINI_API_KEY.trim();
    }

    public static void setGeminiKey(Context context, String key) {
        String clean = key == null ? "" : key.trim();
        get(context).edit()
                .putBoolean(KEY_GEMINI_OVERRIDE_SET, true)
                .putString(KEY_GEMINI_OVERRIDE, clean)
                .apply();
    }

    public static void clearGeminiKeyOverride(Context context) {
        get(context).edit()
                .putBoolean(KEY_GEMINI_OVERRIDE_SET, false)
                .remove(KEY_GEMINI_OVERRIDE)
                .apply();
    }

    public static String getGeminiModel(Context context) {
        String model = get(context).getString(KEY_GEMINI_MODEL_OVERRIDE, "");
        if (model == null || model.trim().isEmpty()) {
            model = BuildConfig.GEMINI_MODEL;
        }
        if (model == null || model.trim().isEmpty()) {
            model = AppConfig.DEFAULT_GEMINI_MODEL;
        }
        return model.trim();
    }

    public static void setGeminiModel(Context context, String model) {
        get(context).edit().putString(KEY_GEMINI_MODEL_OVERRIDE,
                model == null ? "" : model.trim()).apply();
    }

    public static boolean hasGeminiKey(Context context) {
        return !getGeminiKey(context).isEmpty();
    }

    public static boolean wasLocationAsked(Context context) {
        return get(context).getBoolean(KEY_LOCATION_ASKED, false);
    }

    public static void setLocationAsked(Context context, boolean asked) {
        get(context).edit().putBoolean(KEY_LOCATION_ASKED, asked).apply();
    }

    public static boolean isOnboarded(Context context) {
        return get(context).getBoolean(KEY_ONBOARDED, false);
    }

    public static void setOnboarded(Context context, boolean onboarded) {
        get(context).edit().putBoolean(KEY_ONBOARDED, onboarded).apply();
    }

    public static String getRouteMode(Context context) {
        return get(context).getString(KEY_ROUTE_MODE, "Motor");
    }

    public static void setRouteMode(Context context, String mode) {
        get(context).edit().putString(KEY_ROUTE_MODE, mode).apply();
    }

    public static String getLastPlaceId(Context context) {
        return get(context).getString(KEY_LAST_PLACE, "");
    }

    public static void setLastPlaceId(Context context, String id) {
        get(context).edit().putString(KEY_LAST_PLACE, id).apply();
    }
}
