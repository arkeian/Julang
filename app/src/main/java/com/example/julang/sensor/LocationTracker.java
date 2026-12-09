package com.example.julang.sensor;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Looper;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;

import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationCallback;
import com.google.android.gms.location.LocationRequest;
import com.google.android.gms.location.LocationResult;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;

/** GPS memakai FusedLocationProvider dengan pembaruan real-time. */
public class LocationTracker {

    private static final String TAG = "LocationTracker";

    public interface Listener {
        void onLocation(Location location);

        void onLocationError(String message);
    }

    private final Context context;
    private FusedLocationProviderClient client;
    private final LocationCallback callback;
    private LocationManager locationManager;
    private LocationListener platformListener;
    private Listener listener;
    private boolean started;
    private Location lastLocation;

    public LocationTracker(Context context) {
        this.context = context.getApplicationContext();
        this.locationManager = (LocationManager) this.context.getSystemService(Context.LOCATION_SERVICE);
        try {
            client = LocationServices.getFusedLocationProviderClient(this.context);
        } catch (Exception e) {
            Log.w(TAG, "Play Services lokasi tidak tersedia", e);
        }
        callback = new LocationCallback() {
            @Override
            public void onLocationResult(@NonNull LocationResult result) {
                Location loc = result.getLastLocation();
                if (loc != null) {
                    deliver(loc);
                }
            }
        };
    }

    public static boolean hasPermission(Context context) {
        return ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED
                || ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    public static boolean isGpsEnabled(Context context) {
        LocationManager lm = (LocationManager) context.getSystemService(Context.LOCATION_SERVICE);
        return lm != null && lm.isProviderEnabled(LocationManager.GPS_PROVIDER);
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    @SuppressLint("MissingPermission")
    public void start() {
        if (started || !hasPermission(context)) {
            return;
        }
        started = true;
        if (client == null) {
            startPlatformFallback();
            return;
        }
        LocationRequest request = new LocationRequest.Builder(
                Priority.PRIORITY_HIGH_ACCURACY, 2000)
                .setMinUpdateDistanceMeters(1)
                .setMinUpdateIntervalMillis(1000)
                .setMaxUpdateDelayMillis(4000)
                .setWaitForAccurateLocation(false)
                .build();
        try {
            client.getLastLocation()
                    .addOnSuccessListener(loc -> {
                        if (loc != null) {
                            deliver(loc);
                        }
                    })
                    .addOnFailureListener(e -> startPlatformFallback());
            client.requestLocationUpdates(request, callback, Looper.getMainLooper())
                    .addOnFailureListener(e -> startPlatformFallback());
        } catch (SecurityException e) {
            started = false;
            reportError("Izin lokasi belum diberikan");
        }
    }

    @SuppressLint("MissingPermission")
    private void startPlatformFallback() {
        if (locationManager == null || !hasPermission(context)) {
            reportError("Layanan lokasi tidak tersedia");
            return;
        }
        try {
            Location cached = locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER);
            if (cached == null) {
                cached = locationManager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER);
            }
            if (cached != null) {
                deliver(cached);
            }
            if (platformListener == null) {
                platformListener = new LocationListener() {
                    @Override public void onLocationChanged(@NonNull Location location) { deliver(location); }
                    @Override public void onStatusChanged(String provider, int status, Bundle extras) {}
                    @Override public void onProviderEnabled(@NonNull String provider) {}
                    @Override public void onProviderDisabled(@NonNull String provider) {}
                };
            }
            if (locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                locationManager.requestLocationUpdates(
                        LocationManager.GPS_PROVIDER, 2500L, 2f, platformListener, Looper.getMainLooper());
            } else if (locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                locationManager.requestLocationUpdates(
                        LocationManager.NETWORK_PROVIDER, 4000L, 5f, platformListener, Looper.getMainLooper());
            } else {
                reportError("GPS perangkat belum aktif");
            }
        } catch (SecurityException e) {
            reportError("Izin lokasi belum diberikan");
        }
    }

    public void stop() {
        started = false;
        if (client != null) {
            client.removeLocationUpdates(callback);
        }
        if (locationManager != null && platformListener != null) {
            try {
                locationManager.removeUpdates(platformListener);
            } catch (Exception ignored) {
            }
        }
    }

    private void deliver(Location location) {
        lastLocation = location;
        if (listener != null) {
            listener.onLocation(location);
        }
    }

    private void reportError(String message) {
        if (listener != null) {
            listener.onLocationError(message == null ? "Lokasi tidak tersedia" : message);
        }
    }

    public Location getLastLocation() {
        return lastLocation;
    }
}
