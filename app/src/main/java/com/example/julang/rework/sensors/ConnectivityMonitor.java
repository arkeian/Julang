package com.example.julang.rework.sensors;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Lifecycle-safe network connectivity monitor using ConnectivityManager.NetworkCallback
 * to surface live online/metered transitions without polling.
 */
public final class ConnectivityMonitor {

    public interface Listener {
        void onConnectivityChanged(boolean online, boolean metered);
    }

    private final ConnectivityManager cm;
    private final Handler main = new Handler(Looper.getMainLooper());
    @Nullable private ConnectivityManager.NetworkCallback callback;
    @Nullable private Listener listener;

    public ConnectivityMonitor(@NonNull Context context) {
        this.cm = (ConnectivityManager) context.getApplicationContext()
                .getSystemService(Context.CONNECTIVITY_SERVICE);
    }

    public boolean isOnline() {
        if (cm == null) return false;
        Network active = cm.getActiveNetwork();
        if (active == null) return false;
        NetworkCapabilities caps = cm.getNetworkCapabilities(active);
        return caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
    }

    public boolean isMetered() {
        if (cm == null) return false;
        Network active = cm.getActiveNetwork();
        if (active == null) return false;
        NetworkCapabilities caps = cm.getNetworkCapabilities(active);
        return caps != null && !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED);
    }

    public void start(@NonNull Listener l) {
        this.listener = l;
        notifyNow();
        if (cm == null || callback != null) return;
        callback = new ConnectivityManager.NetworkCallback() {
            @Override
            public void onAvailable(@NonNull Network network) {
                main.post(() -> notifyNow());
            }

            @Override
            public void onLost(@NonNull Network network) {
                main.post(() -> notifyNow());
            }

            @Override
            public void onCapabilitiesChanged(@NonNull Network network, @NonNull NetworkCapabilities caps) {
                main.post(() -> notifyNow());
            }
        };
        try {
            cm.registerDefaultNetworkCallback(callback);
        } catch (Exception ignored) {
            callback = null;
        }
    }

    public void stop() {
        if (cm != null && callback != null) {
            try {
                cm.unregisterNetworkCallback(callback);
            } catch (Exception ignored) {
            }
        }
        callback = null;
        listener = null;
    }

    private void notifyNow() {
        if (listener != null) {
            listener.onConnectivityChanged(isOnline(), isMetered());
        }
    }
}
