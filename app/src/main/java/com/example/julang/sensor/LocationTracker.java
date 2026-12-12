package com.example.julang.sensor;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;

import com.google.android.gms.location.CurrentLocationRequest;
import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationCallback;
import com.google.android.gms.location.LocationRequest;
import com.google.android.gms.location.LocationResult;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;
import com.google.android.gms.tasks.CancellationTokenSource;

import android.util.Log;

/** FusedLocationProvider tracker with multi-provider LocationManager fallback. */
public class LocationTracker {

    private static final long SIGNIFICANT_FRESHNESS_WINDOW_MS = 30_000L;
    private static final long PLATFORM_FALLBACK_DELAY_MS = 2_500L;
    static final long MAX_FIX_AGE_MS = 60_000L;

    public interface Listener {
        void onLocation(Location location);
        void onLocationError(String message);
    }

    private final Context context;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final LocationManager locationManager;
    private FusedLocationProviderClient client;
    private LocationCallback callback;
    private LocationListener platformListener;
    private CancellationTokenSource currentLocationCts;
    private Listener listener;
    private Location lastLocation;
    private int session;
    private boolean started;
    private boolean platformStarted;

    private final Runnable fallbackCheckRunnable = () -> {
        if (started && lastLocation == null) ensurePlatformFallback();
    };

    private final Runnable expiryRunnable = () -> {
        if (started && !isFreshLocation(lastLocation)) {
            lastLocation = null;
            reportError("Lokasi kedaluwarsa · menunggu pembaruan");
            requestFreshFix();
            ensurePlatformFallback();
        }
    };

    public LocationTracker(Context context) {
        this.context = context.getApplicationContext();
        this.locationManager = (LocationManager) this.context.getSystemService(Context.LOCATION_SERVICE);
        try {
            client = LocationServices.getFusedLocationProviderClient(this.context);
        } catch (Exception e) {
            Log.w("LocationTracker", "Play Services lokasi tidak tersedia");
        }
    }

    public static boolean hasPermission(Context context) {
        return hasFinePermission(context)
                || ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    public static boolean hasFinePermission(Context context) {
        return ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    public static boolean isGpsEnabled(Context context) {
        LocationManager lm = (LocationManager) context.getSystemService(Context.LOCATION_SERVICE);
        if (lm == null) return false;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try { return lm.isLocationEnabled(); } catch (Exception ignored) {}
        }
        return isProviderEnabled(lm, LocationManager.GPS_PROVIDER)
                || isProviderEnabled(lm, LocationManager.NETWORK_PROVIDER);
    }

    private static boolean isProviderEnabled(LocationManager lm, String provider) {
        try { return lm.isProviderEnabled(provider); } catch (SecurityException | IllegalArgumentException ignored) { return false; }
    }

    static boolean isFreshFix(long fixElapsedNanos, long nowElapsedNanos) {
        return fixElapsedNanos > 0 && nowElapsedNanos >= fixElapsedNanos
                && nowElapsedNanos - fixElapsedNanos <= MAX_FIX_AGE_MS * 1_000_000L;
    }

    private static boolean isFreshLocation(Location location) {
        return location != null && isFreshFix(location.getElapsedRealtimeNanos(), SystemClock.elapsedRealtimeNanos());
    }

    public static boolean isValidCoordinate(double lat, double lng) {
        return Double.isFinite(lat) && Double.isFinite(lng)
                && lat >= -90.0 && lat <= 90.0 && lng >= -180.0 && lng <= 180.0
                && !(Math.abs(lat) < 1e-6 && Math.abs(lng) < 1e-6);
    }

    public static boolean isBetterCandidate(
            long candTimeMs, float candAcc, boolean candHasAcc,
            long curTimeMs, float curAcc, boolean curHasAcc) {
        if (curTimeMs <= 0L && !curHasAcc) return true;
        long timeDelta = candTimeMs - curTimeMs;
        if (timeDelta > SIGNIFICANT_FRESHNESS_WINDOW_MS) return true;
        if (timeDelta < -SIGNIFICANT_FRESHNESS_WINDOW_MS) return false;
        if (candHasAcc && curHasAcc) {
            float accDelta = candAcc - curAcc;
            return accDelta < 0f || (timeDelta > 0L && accDelta <= 200f);
        }
        return candHasAcc || timeDelta > 0L;
    }

    public void setListener(Listener listener) { this.listener = listener; }

    @SuppressLint("MissingPermission")
    public void start() {
        if (started) return;
        if (!hasPermission(context)) {
            lastLocation = null;
            reportError("Izin lokasi belum diberikan");
            return;
        }
        if (!isGpsEnabled(context)) {
            lastLocation = null;
            reportError("Layanan lokasi perangkat belum aktif");
            return;
        }
        started = true;
        final int activeSession = ++session;
        lastLocation = null;
        callback = new LocationCallback() {
            @Override
            public void onLocationResult(@NonNull LocationResult result) {
                if (isActiveSession(activeSession)) deliverIfBetter(result.getLastLocation());
            }
        };
        seedFromPlatformLastKnown();
        if (client == null) {
            ensurePlatformFallback();
            return;
        }
        int priority = hasFinePermission(context)
                ? Priority.PRIORITY_HIGH_ACCURACY
                : Priority.PRIORITY_BALANCED_POWER_ACCURACY;
        LocationRequest request = new LocationRequest.Builder(priority, 2000)
                .setMinUpdateDistanceMeters(1)
                .setMinUpdateIntervalMillis(1000)
                .setMaxUpdateDelayMillis(4000)
                .setWaitForAccurateLocation(false)
                .build();
        try {
            client.getLastLocation()
                    .addOnSuccessListener(loc -> { if (isActiveSession(activeSession)) deliverIfBetter(loc); })
                    .addOnFailureListener(e -> { if (isActiveSession(activeSession)) ensurePlatformFallback(); });
            requestFusedCurrentLocation(priority);
            final LocationCallback regCb = callback;
            client.requestLocationUpdates(request, regCb, Looper.getMainLooper())
                    .addOnSuccessListener(unused -> { if (!isActiveSession(activeSession)) removeFusedUpdates(regCb); })
                    .addOnFailureListener(e -> { if (isActiveSession(activeSession)) ensurePlatformFallback(); });
            mainHandler.removeCallbacks(fallbackCheckRunnable);
            if (lastLocation == null) mainHandler.postDelayed(fallbackCheckRunnable, PLATFORM_FALLBACK_DELAY_MS);
        } catch (SecurityException e) {
            stop();
            reportError("Izin lokasi belum diberikan");
        } catch (IllegalStateException | IllegalArgumentException e) {
            ensurePlatformFallback();
        }
    }

    public void requestFreshFix() {
        if (!hasPermission(context) || !isGpsEnabled(context)) {
            stop();
            reportError(hasPermission(context) ? "Layanan lokasi perangkat belum aktif" : "Izin lokasi belum diberikan");
            return;
        }
        if (!started) { start(); return; }
        seedFromPlatformLastKnown();
        if (client == null) { ensurePlatformFallback(); return; }
        int priority = hasFinePermission(context)
                ? Priority.PRIORITY_HIGH_ACCURACY
                : Priority.PRIORITY_BALANCED_POWER_ACCURACY;
        requestFusedCurrentLocation(priority);
        mainHandler.removeCallbacks(fallbackCheckRunnable);
        if (lastLocation == null) mainHandler.postDelayed(fallbackCheckRunnable, PLATFORM_FALLBACK_DELAY_MS);
    }

    @SuppressLint("MissingPermission")
    private void requestFusedCurrentLocation(int priority) {
        if (client == null || !hasPermission(context)) return;
        if (currentLocationCts != null) currentLocationCts.cancel();
        currentLocationCts = new CancellationTokenSource();
        final CancellationTokenSource token = currentLocationCts;
        final int activeSession = session;
        CurrentLocationRequest req = new CurrentLocationRequest.Builder()
                .setPriority(priority).setMaxUpdateAgeMillis(MAX_FIX_AGE_MS).setDurationMillis(10_000L).build();
        try {
            client.getCurrentLocation(req, token.getToken())
                    .addOnSuccessListener(loc -> {
                        if (!isActiveSession(activeSession) || token != currentLocationCts) return;
                        if (loc != null) deliverIfBetter(loc);
                        else if (started && lastLocation == null) ensurePlatformFallback();
                    })
                    .addOnFailureListener(e -> {
                        if (isActiveSession(activeSession) && token == currentLocationCts) ensurePlatformFallback();
                    });
        } catch (SecurityException | IllegalStateException | IllegalArgumentException e) {
            ensurePlatformFallback();
        }
    }

    @SuppressLint("MissingPermission")
    private void seedFromPlatformLastKnown() {
        if (locationManager == null || !hasPermission(context)) return;
        Location best = null;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) best = pickBetter(best, safeLastKnown(LocationManager.FUSED_PROVIDER));
        if (hasFinePermission(context)) best = pickBetter(best, safeLastKnown(LocationManager.GPS_PROVIDER));
        best = pickBetter(best, safeLastKnown(LocationManager.NETWORK_PROVIDER));
        best = pickBetter(best, safeLastKnown(LocationManager.PASSIVE_PROVIDER));
        if (best != null) deliverIfBetter(best);
    }

    @SuppressLint("MissingPermission")
    private Location safeLastKnown(String provider) {
        try {
            Location loc = locationManager.getLastKnownLocation(provider);
            if (isFreshLocation(loc) && isValidCoordinate(loc.getLatitude(), loc.getLongitude())) return loc;
        } catch (SecurityException | IllegalArgumentException e) {
            Log.d("LocationTracker", "Last-known location provider unavailable");
        }
        return null;
    }

    @SuppressLint("MissingPermission")
    private void ensurePlatformFallback() {
        if (platformStarted || !started) return;
        if (!hasPermission(context)) { stop(); reportError("Izin lokasi belum diberikan"); return; }
        if (locationManager == null) { reportError("Layanan lokasi tidak tersedia"); return; }
        seedFromPlatformLastKnown();
        if (platformListener == null) {
            final int activeSession = session;
            platformListener = new LocationListener() {
                @Override public void onLocationChanged(@NonNull Location loc) {
                    if (isActiveSession(activeSession)) deliverIfBetter(loc);
                }
                @Override public void onStatusChanged(String p, int s, Bundle e) {}
                @Override public void onProviderEnabled(@NonNull String p) {}
                @Override public void onProviderDisabled(@NonNull String p) {}
            };
        }
        boolean any = false;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) any |= tryRegisterProvider(LocationManager.FUSED_PROVIDER, 2500L, 2f);
        if (hasFinePermission(context)) any |= tryRegisterProvider(LocationManager.GPS_PROVIDER, 2500L, 2f);
        any |= tryRegisterProvider(LocationManager.NETWORK_PROVIDER, 3000L, 5f);
        platformStarted = any;
        if (!any && lastLocation == null) reportError("Layanan lokasi perangkat belum aktif");
    }

    @SuppressLint("MissingPermission")
    private boolean tryRegisterProvider(String provider, long minTimeMs, float minDistanceM) {
        try {
            if (!locationManager.isProviderEnabled(provider)) return false;
            locationManager.requestLocationUpdates(provider, minTimeMs, minDistanceM, platformListener, Looper.getMainLooper());
            return true;
        } catch (SecurityException | IllegalArgumentException e) {
            Log.w("LocationTracker", "Location provider registration failed");
            return false;
        }
    }

    public void stop() {
        started = false;
        ++session;
        lastLocation = null;
        platformStarted = false;
        mainHandler.removeCallbacks(expiryRunnable);
        mainHandler.removeCallbacks(fallbackCheckRunnable);
        if (currentLocationCts != null) { currentLocationCts.cancel(); currentLocationCts = null; }
        removeFusedUpdates(callback);
        callback = null;
        if (locationManager != null && platformListener != null) {
            try { locationManager.removeUpdates(platformListener); } catch (Exception ignored) {}
        }
        platformListener = null;
    }

    private void removeFusedUpdates(LocationCallback registeredCallback) {
        if (client != null && registeredCallback != null) {
            try { client.removeLocationUpdates(registeredCallback); }
            catch (RuntimeException e) { Log.w("LocationTracker", "Location updates could not be stopped"); }
        }
    }

    private boolean isActiveSession(int activeSession) {
        return started && session == activeSession && hasPermission(context);
    }

    private Location pickBetter(Location current, Location candidate) {
        if (candidate == null || !isValidCoordinate(candidate.getLatitude(), candidate.getLongitude())) return current;
        if (current == null) return candidate;
        return isBetterCandidate(
                candidate.getElapsedRealtimeNanos() / 1_000_000L, candidate.getAccuracy(), candidate.hasAccuracy(),
                current.getElapsedRealtimeNanos() / 1_000_000L, current.getAccuracy(), current.hasAccuracy())
                ? candidate : current;
    }

    private void deliverIfBetter(Location loc) {
        if (!started || !hasPermission(context) || !isGpsEnabled(context) || !isFreshLocation(loc)
                || !isValidCoordinate(loc.getLatitude(), loc.getLongitude())
                || (loc.hasAccuracy() && (!Float.isFinite(loc.getAccuracy()) || loc.getAccuracy() < 0))) return;
        if (lastLocation != null && !isBetterCandidate(
                loc.getElapsedRealtimeNanos() / 1_000_000L, loc.getAccuracy(), loc.hasAccuracy(),
                lastLocation.getElapsedRealtimeNanos() / 1_000_000L, lastLocation.getAccuracy(), lastLocation.hasAccuracy())) return;
        mainHandler.removeCallbacks(fallbackCheckRunnable);
        lastLocation = new Location(loc);
        mainHandler.removeCallbacks(expiryRunnable);
        long ageMs = (SystemClock.elapsedRealtimeNanos() - loc.getElapsedRealtimeNanos()) / 1_000_000L;
        mainHandler.postDelayed(expiryRunnable, Math.max(1L, MAX_FIX_AGE_MS - ageMs + 1L));
        if (listener != null) listener.onLocation(new Location(loc));
    }

    private void reportError(String message) {
        if (listener != null) listener.onLocationError(message == null ? "Lokasi tidak tersedia" : message);
    }

    public Location getLastLocation() {
        return isFreshLocation(lastLocation) ? new Location(lastLocation) : null;
    }
}
