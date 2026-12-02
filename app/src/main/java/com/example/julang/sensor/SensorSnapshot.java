package com.example.julang.sensor;

import android.location.Location;

/** Salinan nilai sensor pada satu waktu, dipakai UI. */
public class SensorSnapshot {

    public Location location;
    public float azimuth;
    public int compassAccuracy;
    public boolean hasCompass;
    public float pressureHpa;
    public float baroAltitude;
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
        s.pressureHpa = pressureHpa;
        s.baroAltitude = baroAltitude;
        s.hasBarometer = hasBarometer;
        s.accelerometer = new float[]{accelerometer[0], accelerometer[1], accelerometer[2]};
        s.magnetometer = new float[]{magnetometer[0], magnetometer[1], magnetometer[2]};
        s.locationPermission = locationPermission;
        s.gpsEnabled = gpsEnabled;
        s.locationError = locationError;
        s.updatedAt = updatedAt;
        return s;
    }

    public boolean hasGpsFix() {
        return location != null;
    }

    public float gpsAltitude() {
        return location != null && location.hasAltitude()
                ? (float) location.getAltitude() : Float.NaN;
    }

    public float altitudeMeters() {
        if (hasBarometer) {
            return baroAltitude;
        }
        return gpsAltitude();
    }

    public boolean altitudeAvailable() {
        return hasBarometer || (location != null && location.hasAltitude());
    }

    public String altitudeSource() {
        if (hasBarometer) {
            return "Barometer";
        }
        if (location != null && location.hasAltitude()) {
            return "GPS";
        }
        return "Menunggu data";
    }

    public String compassDirection() {
        float a = ((azimuth % 360) + 360) % 360;
        String[] dirs = {"U", "TL", "T", "TG", "S", "BD", "B", "BL"};
        int idx = Math.round(a / 45f) % 8;
        return dirs[idx];
    }

    public String compassAccuracyLabel() {
        switch (compassAccuracy) {
            case android.hardware.SensorManager.SENSOR_STATUS_ACCURACY_HIGH:
                return "Akurasi tinggi";
            case android.hardware.SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM:
                return "Akurasi sedang";
            case android.hardware.SensorManager.SENSOR_STATUS_ACCURACY_LOW:
                return "Akurasi rendah · kalibrasi";
            default:
                return "Belum terkalibrasi";
        }
    }
}
