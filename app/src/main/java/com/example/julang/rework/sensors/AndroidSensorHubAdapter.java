package com.example.julang.rework.sensors;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Location;
import android.os.Build;
import android.os.SystemClock;

import androidx.core.content.ContextCompat;

import com.example.julang.sensor.LocationTracker;
import com.example.julang.sensor.SensorHub;
import com.example.julang.sensor.SensorSnapshot;

/** Android adapter connecting SensorHub into foreground-only SensorDiagnosticsController. */
public final class AndroidSensorHubAdapter implements SensorDiagnosticsController.SensorBackend {

    private final Context appContext;
    private final SensorHub sensorHub;
    private final boolean managesLifecycle;
    private boolean listening;

    public AndroidSensorHubAdapter(Context context, SensorHub sensorHub) {
        this(context, sensorHub, true);
    }

    public AndroidSensorHubAdapter(Context context, SensorHub sensorHub, boolean managesLifecycle) {
        this.appContext = context.getApplicationContext();
        this.sensorHub = sensorHub;
        this.managesLifecycle = managesLifecycle;
    }

    @Override public void startForegroundListening() { listening = true; if (managesLifecycle) sensorHub.start(); }
    @Override public void stopAllListening() { listening = false; if (managesLifecycle) sensorHub.stop(); }
    @Override public boolean isListening() { return listening; }

    public SensorState.RawSensorReading toRawReading(SensorSnapshot snap) {
        SensorState.RawSensorReading r = new SensorState.RawSensorReading();
        PackageManager pm = appContext.getPackageManager();
        r.gpsHardwareAvailable = pm.hasSystemFeature(PackageManager.FEATURE_LOCATION_GPS)
                || pm.hasSystemFeature(PackageManager.FEATURE_LOCATION_NETWORK);
        r.hasFinePermission = ContextCompat.checkSelfPermission(
                appContext, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
        r.hasCoarsePermission = ContextCompat.checkSelfPermission(
                appContext, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
        r.gpsProviderEnabled = LocationTracker.isGpsEnabled(appContext);

        if (snap != null) {
            Location loc = snap.location;
            if (loc != null) {
                r.hasFix = true;
                r.latitude = loc.getLatitude();
                r.longitude = loc.getLongitude();
                r.accuracyMeters = loc.hasAccuracy() ? loc.getAccuracy() : Float.NaN;
                r.fixTimestampEpochMs = loc.getTime();
                long fixNanos = loc.getElapsedRealtimeNanos();
                long nowNanos = SystemClock.elapsedRealtimeNanos();
                r.fixAgeMs = fixNanos > 0 && nowNanos >= fixNanos
                        ? (nowNanos - fixNanos) / 1_000_000L : Long.MAX_VALUE;
                r.hasGpsAltitude = loc.hasAltitude();
                r.gpsAltitudeMeters = loc.hasAltitude() ? (float) loc.getAltitude() : 0f;
                r.mockOrDemo = isMockLocation(loc);
            }
            r.compassAvailable = snap.hasCompass && snap.compassReady;
            r.azimuthDegrees = snap.azimuth;
            r.compassAccuracyLevel = snap.compassAccuracy;
            r.barometerAvailable = snap.hasBarometerReading();
            r.pressureHpa = snap.pressureHpa;
            r.baroAltitudeMeters = snap.baroAltitude;
            r.locationError = snap.locationError == null ? "" : snap.locationError;
        }
        return r;
    }

    @SuppressWarnings("deprecation")
    private static boolean isMockLocation(Location loc) {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ? loc.isMock() : loc.isFromMockProvider();
    }
}
