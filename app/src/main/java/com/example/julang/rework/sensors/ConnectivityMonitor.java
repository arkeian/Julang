package com.example.julang.rework.sensors;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/** Lifecycle-safe network connectivity monitor using ConnectivityManager.NetworkCallback. */
public final class ConnectivityMonitor {

    public interface Listener {
        void onConnectivityChanged(boolean online, boolean metered);
    }

    private final ConnectivityManager cm;
    private final Handler main = new Handler(Looper.getMainLooper());
    @Nullable private ConnectivityManager.NetworkCallback callback;
    @Nullable private Listener listener;

    public ConnectivityMonitor(@NonNull Context context) {
        this.cm = (ConnectivityManager) context.getApplicationContext().getSystemService(Context.CONNECTIVITY_SERVICE);
    }

    private @Nullable NetworkCapabilities activeCaps() {
        if (cm == null) return null;
        Network active = cm.getActiveNetwork();
        return active == null ? null : cm.getNetworkCapabilities(active);
    }

    public boolean isOnline() {
        NetworkCapabilities caps = activeCaps();
        return caps != null
                && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
    }

    public boolean isMetered() {
        NetworkCapabilities caps = activeCaps();
        return caps != null && !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED);
    }

    public void start(@NonNull Listener l) {
        this.listener = l;
        notifyNow();
        if (cm == null || callback != null) return;
        callback = new ConnectivityManager.NetworkCallback() {
            private void postUpdate() {
                main.post(() -> { if (callback == this) notifyNow(); });
            }
            @Override public void onAvailable(@NonNull Network n) { postUpdate(); }
            @Override public void onLost(@NonNull Network n) { postUpdate(); }
            @Override public void onCapabilitiesChanged(@NonNull Network n, @NonNull NetworkCapabilities c) { postUpdate(); }
        };
        try { cm.registerDefaultNetworkCallback(callback); }
        catch (Exception ignored) { callback = null; }
    }

    public void stop() {
        if (cm != null && callback != null) {
            try { cm.unregisterNetworkCallback(callback); } catch (Exception ignored) {}
        }
        callback = null;
        listener = null;
        main.removeCallbacksAndMessages(null);
    }

    private void notifyNow() {
        if (listener != null) listener.onConnectivityChanged(isOnline(), isMetered());
    }
}
