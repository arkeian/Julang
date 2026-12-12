package com.example.julang.sensor;

import android.location.Location;

/** Salinan nilai sensor pada satu waktu, dipakai UI. */
public class SensorSnapshot {

    public Location location;
    public float azimuth;
    public int compassAccuracy;
    public boolean hasCompass;
    public boolean compassReady;
    public float pressureHpa = Float.NaN;
    public float baroAltitude = Float.NaN;
    public boolean hasBarometer;
    public float[] accelerometer = new float[3];
    public float[] magnetometer = new float[3];
    public boolean locationPermission;
    public boolean gpsEnabled;
    public String locationError = "";
    public long updatedAt;

    public SensorSnapshot copy() {
        SensorSnapshot s = new SensorSnapshot();
        s.location = location == null ? null : new Location(location);
        s.azimuth = azimuth;
        s.compassAccuracy = compassAccuracy;
        s.hasCompass = hasCompass;
        s.compassReady = compassReady;
        s.pressureHpa = pressureHpa;
        s.baroAltitude = baroAltitude;
        s.hasBarometer = hasBarometer;
        s.accelerometer = accelerometer.clone();
        s.magnetometer = magnetometer.clone();
        s.locationPermission = locationPermission;
        s.gpsEnabled = gpsEnabled;
        s.locationError = locationError;
        s.updatedAt = updatedAt;
        return s;
    }

    public boolean hasGpsFix() { return location != null; }

    public float gpsAltitude() {
        return location != null && location.hasAltitude() && Double.isFinite(location.getAltitude())
                ? (float) location.getAltitude() : Float.NaN;
    }

    public float altitudeMeters() { return hasBarometerReading() ? baroAltitude : gpsAltitude(); }

    public boolean altitudeAvailable() { return Float.isFinite(altitudeMeters()); }

    public boolean hasBarometerReading() {
        return hasBarometer && Float.isFinite(pressureHpa) && pressureHpa > 0 && Float.isFinite(baroAltitude);
    }

    public String altitudeSource() {
        if (hasBarometerReading()) return "Barometer";
        return Float.isFinite(gpsAltitude()) ? "GPS" : "Menunggu data";
    }
}
