package com.example.julang.sensor;

import android.content.Context;
import android.location.Location;
import android.os.Handler;
import android.os.Looper;

import java.util.ArrayList;
import java.util.List;

/**
 * Menggabungkan kamera (diurus CameraX), peta, GPS, kompas, dan barometer.
 * Sensor berjalan saat aplikasi terlihat untuk menghemat baterai.
 */
public class SensorHub {

    public interface Listener {
        void onSensorChanged(SensorSnapshot snapshot);
    }

    private final Context context;
    private final CompassSensor compass;
    private final BarometerSensor barometer;
    private final LocationTracker locationTracker;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final List<Listener> listeners = new ArrayList<>();
    private final SensorSnapshot snapshot = new SensorSnapshot();

    private boolean started;
    private boolean permissionGranted;
    private boolean notifyScheduled;

    public SensorHub(Context context) {
        this.context = context.getApplicationContext();
        compass = new CompassSensor(this.context);
        barometer = new BarometerSensor(this.context);
        locationTracker = new LocationTracker(this.context);

        compass.setListener((azimuth, accuracy, accel, mag) -> {
            snapshot.azimuth = azimuth;
            snapshot.compassAccuracy = accuracy;
            snapshot.hasCompass = true;
            snapshot.accelerometer = accel;
            snapshot.magnetometer = mag;
            scheduleNotify();
        });
        barometer.setListener((pressure, altitude) -> {
            snapshot.pressureHpa = pressure;
            snapshot.baroAltitude = altitude;
            snapshot.hasBarometer = true;
            scheduleNotify();
        });
        locationTracker.setListener(new LocationTracker.Listener() {
            @Override
            public void onLocation(Location location) {
                snapshot.location = location;
                snapshot.locationError = "";
                snapshot.gpsEnabled = LocationTracker.isGpsEnabled(context);
                scheduleNotify();
            }

            @Override
            public void onLocationError(String message) {
                snapshot.locationError = message;
                snapshot.gpsEnabled = LocationTracker.isGpsEnabled(context);
                scheduleNotify();
            }
        });
        snapshot.hasCompass = compass.isAvailable();
        snapshot.hasBarometer = barometer.isAvailable();
        snapshot.locationPermission = LocationTracker.hasPermission(context);
        snapshot.gpsEnabled = LocationTracker.isGpsEnabled(context);
    }

    public SensorSnapshot getSnapshot() {
        return snapshot.copy();
    }

    public void start() {
        if (started) {
            return;
        }
        started = true;
        compass.start();
        barometer.start();
        permissionGranted = LocationTracker.hasPermission(context);
        snapshot.locationPermission = permissionGranted;
        if (permissionGranted) {
            locationTracker.start();
        }
        scheduleNotify();
    }

    public void stop() {
        started = false;
        compass.stop();
        barometer.stop();
        locationTracker.stop();
    }

    public void setLocationPermission(boolean granted) {
        permissionGranted = granted;
        snapshot.locationPermission = granted;
        if (granted) {
            locationTracker.start();
        } else {
            locationTracker.stop();
        }
        scheduleNotify();
    }

    public boolean hasLocationPermission() {
        return permissionGranted || LocationTracker.hasPermission(context);
    }

    public boolean isGpsEnabled() {
        return LocationTracker.isGpsEnabled(context);
    }

    public boolean hasCompass() {
        return compass.isAvailable();
    }

    public boolean hasBarometer() {
        return barometer.isAvailable();
    }

    public void calibrateBarometer(float seaLevelPressureHpa) {
        barometer.setSeaLevelPressureHpa(seaLevelPressureHpa);
    }

    public void addListener(Listener listener) {
        if (!listeners.contains(listener)) {
            listeners.add(listener);
        }
        listener.onSensorChanged(snapshot.copy());
    }

    public void removeListener(Listener listener) {
        listeners.remove(listener);
    }

    private void scheduleNotify() {
        if (notifyScheduled) {
            return;
        }
        notifyScheduled = true;
        snapshot.updatedAt = System.currentTimeMillis();
        main.postDelayed(() -> {
            notifyScheduled = false;
            snapshot.updatedAt = System.currentTimeMillis();
            SensorSnapshot copy = snapshot.copy();
            for (Listener l : new ArrayList<>(listeners)) {
                l.onSensorChanged(copy);
            }
        }, 80);
    }
}
