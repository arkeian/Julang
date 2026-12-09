package com.example.julang.util;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.view.View;
import android.view.inputmethod.InputMethodManager;

import androidx.appcompat.app.AppCompatActivity;

import java.util.Locale;

/** Utilitas kecil untuk UI dan intent. */
public final class UiUtils {

    private UiUtils() {
    }

    public static int dp(Context context, float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    public static boolean isNight(Context context) {
        int mode = context.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK;
        return mode == Configuration.UI_MODE_NIGHT_YES;
    }

    public static boolean isOnline(Context context) {
        try {
            ConnectivityManager cm = (ConnectivityManager)
                    context.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) {
                return false;
            }
            NetworkCapabilities caps = cm.getNetworkCapabilities(cm.getActiveNetwork());
            return caps != null && (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                    || caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
                    || caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET));
        } catch (Exception e) {
            return false;
        }
    }

    public static String initials(String name) {
        if (name == null || name.trim().isEmpty()) {
            return "J";
        }
        String[] parts = name.trim().split("\\s+");
        if (parts.length == 1) {
            return parts[0].substring(0, 1).toUpperCase(Locale.ROOT);
        }
        return (parts[0].substring(0, 1) + parts[parts.length - 1].substring(0, 1))
                .toUpperCase(Locale.ROOT);
    }

    public static String temp(double value) {
        return String.format(new Locale("id", "ID"), "%.0f°", value);
    }

    public static String oneDecimal(double value) {
        return String.format(new Locale("id", "ID"), "%.1f", value);
    }

    public static void toast(Context context, String message) {
        if (context instanceof android.app.Activity && message != null) {
            com.example.julang.rework.design.JulangFeedback.showShort((android.app.Activity) context, message);
        }
    }

    public static void toast(Context context, int stringRes) {
        if (context instanceof android.app.Activity) {
            com.example.julang.rework.design.JulangFeedback.showShort(
                    (android.app.Activity) context, context.getString(stringRes));
        }
    }

    public static void longToast(Context context, String message) {
        if (context instanceof android.app.Activity && message != null) {
            com.example.julang.rework.design.JulangFeedback.showLong((android.app.Activity) context, message);
        }
    }

    public static void longToast(Context context, int stringRes) {
        if (context instanceof android.app.Activity) {
            com.example.julang.rework.design.JulangFeedback.showShort(
                    (android.app.Activity) context, context.getString(stringRes));
        }
    }

    public static void hideKeyboard(AppCompatActivity activity) {
        View focused = activity.getCurrentFocus();
        if (focused == null) {
            return;
        }
        InputMethodManager imm = (InputMethodManager)
                activity.getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.hideSoftInputFromWindow(focused.getWindowToken(), 0);
        }
    }

    public static void openExternalMap(Context context, double lat, double lng, String label) {
        String query = Uri.encode(label == null ? "" : label);
        Intent geo = new Intent(Intent.ACTION_VIEW,
                Uri.parse(String.format(Locale.US, "geo:%f,%f?q=%f,%f(%s)",
                        lat, lng, lat, lng, query)));
        try {
            context.startActivity(geo);
            return;
        } catch (ActivityNotFoundException ignored) {
        }
        Intent web = new Intent(Intent.ACTION_VIEW,
                Uri.parse(String.format(Locale.US,
                        "https://www.google.com/maps/search/?api=1&query=%f,%f", lat, lng)));
        try {
            context.startActivity(web);
        } catch (ActivityNotFoundException e) {
            toast(context, "Tidak ada aplikasi peta yang bisa membuka rute.");
        }
    }
}
