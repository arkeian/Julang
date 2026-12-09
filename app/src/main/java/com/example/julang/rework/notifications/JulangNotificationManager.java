package com.example.julang.rework.notifications;

import android.Manifest;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import com.example.julang.MainActivity;
import com.example.julang.R;
import com.example.julang.rework.core.contracts.AppResult;

/**
 * Manages Android 8+ NotificationChannels, Android 13+ POST_NOTIFICATIONS runtime state,
 * and local cultural/weather reminder notifications for Julang.
 */
public final class JulangNotificationManager {

    public static final String CHANNEL_WEATHER = "julang_weather_alerts";
    public static final String CHANNEL_COMMUNITY = "julang_community_replies";
    public static final String CHANNEL_GENERAL = "julang_general";

    private static final int TEST_NOTIFICATION_ID = 4101;
    private static final int WEATHER_NOTIFICATION_ID = 4102;

    private final Context appContext;
    private final NotificationPreferences preferences;

    public JulangNotificationManager(@NonNull Context context) {
        this.appContext = context.getApplicationContext();
        this.preferences = new NotificationPreferences(this.appContext);
    }

    public NotificationPreferences preferences() {
        return preferences;
    }

    public void ensureChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return;
        }
        NotificationManager nm = appContext.getSystemService(NotificationManager.class);
        if (nm == null) {
            return;
        }
        NotificationChannel weather = new NotificationChannel(
                CHANNEL_WEATHER,
                appContext.getString(R.string.rw_notif_channel_weather_title),
                NotificationManager.IMPORTANCE_HIGH);
        weather.setDescription(appContext.getString(R.string.rw_notif_channel_weather_desc));

        NotificationChannel community = new NotificationChannel(
                CHANNEL_COMMUNITY,
                appContext.getString(R.string.rw_notif_channel_community_title),
                NotificationManager.IMPORTANCE_DEFAULT);
        community.setDescription(appContext.getString(R.string.rw_notif_channel_community_desc));

        NotificationChannel general = new NotificationChannel(
                CHANNEL_GENERAL,
                appContext.getString(R.string.rw_notif_channel_general_title),
                NotificationManager.IMPORTANCE_LOW);
        general.setDescription(appContext.getString(R.string.rw_notif_channel_general_desc));

        nm.createNotificationChannel(weather);
        nm.createNotificationChannel(community);
        nm.createNotificationChannel(general);
    }

    public boolean hasPostPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return NotificationManagerCompat.from(appContext).areNotificationsEnabled();
        }
        return ContextCompat.checkSelfPermission(appContext, Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED
                && NotificationManagerCompat.from(appContext).areNotificationsEnabled();
    }

    public String getStatusSummary() {
        if (!hasPostPermission()) {
            return appContext.getString(R.string.rw_notif_status_permission_needed);
        }
        int activeChannels = 0;
        if (preferences.isWeatherAlertsEnabled()) activeChannels++;
        if (preferences.isCommunityRepliesEnabled()) activeChannels++;
        if (preferences.isGeneralTipsEnabled()) activeChannels++;
        return appContext.getString(R.string.rw_notif_status_active_count, activeChannels);
    }

    public AppResult<String> sendTestNotification() {
        ensureChannels();
        if (!hasPostPermission()) {
            return AppResult.permissionRequired(
                    appContext.getString(R.string.rw_notif_permission_required_msg));
        }
        postNotification(
                CHANNEL_GENERAL,
                TEST_NOTIFICATION_ID,
                appContext.getString(R.string.rw_notif_test_title),
                appContext.getString(R.string.rw_notif_test_body),
                "julang://map");
        return AppResult.success(appContext.getString(R.string.rw_notif_test_sent));
    }

    public AppResult<String> sendWeatherAlert(@NonNull String title, @NonNull String body) {
        if (!preferences.isWeatherAlertsEnabled()) {
            return AppResult.empty(appContext.getString(R.string.rw_notif_channel_disabled));
        }
        ensureChannels();
        if (!hasPostPermission()) {
            return AppResult.permissionRequired(
                    appContext.getString(R.string.rw_notif_permission_required_msg));
        }
        postNotification(CHANNEL_WEATHER, WEATHER_NOTIFICATION_ID, title, body, "julang://discover");
        return AppResult.success(title);
    }

    private void postNotification(
            @NonNull String channelId,
            int notificationId,
            @NonNull String title,
            @NonNull String body,
            @Nullable String deepLinkUri) {
        Intent launch = new Intent(appContext, MainActivity.class);
        launch.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        if (deepLinkUri != null) {
            launch.setData(Uri.parse(deepLinkUri));
        }
        PendingIntent contentIntent = PendingIntent.getActivity(
                appContext,
                notificationId,
                launch,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        NotificationCompat.Builder builder = new NotificationCompat.Builder(appContext, channelId)
                .setSmallIcon(R.drawable.rw_design_ic_notifications)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(body))
                .setAutoCancel(true)
                .setContentIntent(contentIntent);

        try {
            NotificationManagerCompat.from(appContext).notify(notificationId, builder.build());
        } catch (SecurityException ignored) {
            // Permission revoked concurrently
        }
    }
}
