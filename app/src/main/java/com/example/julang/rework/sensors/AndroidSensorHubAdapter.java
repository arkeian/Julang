package com.example.julang.rework.sensors;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Location;
import android.os.Build;

import androidx.core.content.ContextCompat;

import com.example.julang.sensor.LocationTracker;
import com.example.julang.sensor.SensorHub;
import com.example.julang.sensor.SensorSnapshot;

/**
 * Android adapter connecting baseline SensorHub into W04's foreground-only SensorDiagnosticsController.
 */
public final class AndroidSensorHubAdapter implements SensorDiagnosticsController.SensorBackend {

    private final Context appContext;
    private final SensorHub sensorHub;
    private boolean listening;

    public AndroidSensorHubAdapter(Context context, SensorHub sensorHub) {
        this.appContext = context.getApplicationContext();
        this.sensorHub = sensorHub;
    }

    @Override
    public void startForegroundListening() {
        listening = true;
        sensorHub.start();
    }

    @Override
    public void stopAllListening() {
        listening = false;
        sensorHub.stop();
    }

    @Override
    public boolean isListening() {
        return listening;
    }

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
                r.accuracyMeters = loc.hasAccuracy() ? loc.getAccuracy() : 0f;
                r.fixTimestampEpochMs = loc.getTime() > 0 ? loc.getTime() : snap.updatedAt;
                r.hasGpsAltitude = loc.hasAltitude();
                r.gpsAltitudeMeters = loc.hasAltitude() ? (float) loc.getAltitude() : 0f;
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    r.mockOrDemo = loc.isMock();
                } else {
                    @SuppressWarnings("deprecation")
                    boolean mock = loc.isFromMockProvider();
                    r.mockOrDemo = mock;
                }
            }
            r.compassAvailable = snap.hasCompass;
            r.azimuthDegrees = snap.azimuth;
            r.compassAccuracyLevel = snap.compassAccuracy;
            r.barometerAvailable = snap.hasBarometer;
            r.pressureHpa = snap.pressureHpa;
            r.baroAltitudeMeters = snap.baroAltitude;
            r.locationError = snap.locationError == null ? "" : snap.locationError;
        }
        return r;
    }
}
