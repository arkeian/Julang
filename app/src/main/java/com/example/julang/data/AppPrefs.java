package com.example.julang.data;

import android.content.Context;
import android.content.SharedPreferences;

import com.example.julang.BuildConfig;

/** Legacy shared preferences subset still read by map, AI, and MainActivity. */
public final class AppPrefs {
    private static final String KEY_GEMINI_OVERRIDE_SET = "gemini_override_set";
    private static final String KEY_GEMINI_OVERRIDE = "gemini_override";
    private static final String KEY_LOCATION_ASKED = "location_asked";
    private static final String KEY_LAST_PLACE = "last_place";

    private AppPrefs() {}

    public static SharedPreferences get(Context context) {
        return context.getSharedPreferences(AppConfig.PREFS, Context.MODE_PRIVATE);
    }

    public static String getGeminiKey(Context context) {
        SharedPreferences p = get(context);
        if (p.getBoolean(KEY_GEMINI_OVERRIDE_SET, false)) {
            return p.getString(KEY_GEMINI_OVERRIDE, "");
        }
        return BuildConfig.GEMINI_API_KEY == null ? "" : BuildConfig.GEMINI_API_KEY.trim();
    }

    public static boolean wasLocationAsked(Context context) {
        return get(context).getBoolean(KEY_LOCATION_ASKED, false);
    }

    public static void setLocationAsked(Context context, boolean asked) {
        get(context).edit().putBoolean(KEY_LOCATION_ASKED, asked).apply();
    }

    public static String getLastPlaceId(Context context) {
        return get(context).getString(KEY_LAST_PLACE, "");
    }

    public static void setLastPlaceId(Context context, String id) {
        get(context).edit().putString(KEY_LAST_PLACE, id).apply();
    }
}
