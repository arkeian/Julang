package com.example.julang.rework.notifications;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;

/**
 * Local notification preference store backed by private SharedPreferences.
 */
public final class NotificationPreferences {

    private static final String PREFS_NAME = "rw_notification_prefs";
    private static final String KEY_WEATHER_ALERTS = "notify_weather_alerts";
    private static final String KEY_COMMUNITY_REPLIES = "notify_community_replies";
    private static final String KEY_GENERAL_TIPS = "notify_general_tips";

    private final SharedPreferences prefs;

    public NotificationPreferences(@NonNull Context context) {
        this.prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public boolean isWeatherAlertsEnabled() {
        return prefs.getBoolean(KEY_WEATHER_ALERTS, true);
    }

    public void setWeatherAlertsEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_WEATHER_ALERTS, enabled).apply();
    }

    public boolean isCommunityRepliesEnabled() {
        return prefs.getBoolean(KEY_COMMUNITY_REPLIES, true);
    }

    public void setCommunityRepliesEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_COMMUNITY_REPLIES, enabled).apply();
    }

    public boolean isGeneralTipsEnabled() {
        return prefs.getBoolean(KEY_GENERAL_TIPS, true);
    }

    public void setGeneralTipsEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_GENERAL_TIPS, enabled).apply();
    }
}
