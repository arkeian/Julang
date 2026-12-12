package com.example.julang.sensor;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.location.Location;
import android.location.LocationManager;
import android.os.Handler;
import android.os.Looper;

import androidx.core.content.ContextCompat;

import java.util.ArrayList;
import java.util.List;

/**
 * Foreground-only sensor hub combining GPS/fused location, compass, and barometer.
 */
public class SensorHub implements SensorEventListener {

    public interface Listener {
        void onSensorChanged(SensorSnapshot snapshot);
    }

    private final Context context;
    private final SensorManager sensorManager;
    private final Sensor rotationVector;
    private final Sensor accelerometer;
    private final Sensor magnetometer;
    private final Sensor pressureSensor;
    private final LocationTracker locationTracker;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final List<Listener> listeners = new ArrayList<>();
    private final SensorSnapshot snapshot = new SensorSnapshot();

    private final float[] gravity = new float[3];
    private final float[] magnetic = new float[3];
    private final float[] rotation = new float[9];
    private final float[] orientation = new float[3];

    private boolean started;
    private boolean notifyScheduled;
    private boolean locationReceiverRegistered;
    private boolean compassRegistered;
    private boolean baroRegistered;
    private boolean hasGravity;
    private boolean hasMagnetic;
    private boolean hasHeading;
    private boolean hasPressure;
    private int compassAccuracy = SensorManager.SENSOR_STATUS_UNRELIABLE;
    private float seaLevelPressureHpa = SensorManager.PRESSURE_STANDARD_ATMOSPHERE;

    private final BroadcastReceiver locationStateReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context ctx, Intent intent) {
            if (started) refreshLocationState();
        }
    };

    private final Runnable notifyRunnable = () -> {
        notifyScheduled = false;
        snapshot.updatedAt = System.currentTimeMillis();
        for (Listener listener : new ArrayList<>(listeners)) {
            listener.onSensorChanged(snapshot.copy());
        }
    };

    public SensorHub(Context context) {
        this.context = context.getApplicationContext();
        this.sensorManager = (SensorManager) this.context.getSystemService(Context.SENSOR_SERVICE);
        this.rotationVector = getSensor(Sensor.TYPE_ROTATION_VECTOR);
        this.accelerometer = getSensor(Sensor.TYPE_ACCELEROMETER);
        this.magnetometer = getSensor(Sensor.TYPE_MAGNETIC_FIELD);
        this.pressureSensor = getSensor(Sensor.TYPE_PRESSURE);
        this.locationTracker = new LocationTracker(this.context);

        locationTracker.setListener(new LocationTracker.Listener() {
            @Override
            public void onLocation(Location location) {
                snapshot.location = location;
                snapshot.locationPermission = LocationTracker.hasPermission(SensorHub.this.context);
                snapshot.locationError = "";
                snapshot.gpsEnabled = LocationTracker.isGpsEnabled(SensorHub.this.context);
                scheduleNotify();
            }

            @Override
            public void onLocationError(String message) {
                snapshot.location = null;
                snapshot.locationPermission = LocationTracker.hasPermission(SensorHub.this.context);
                snapshot.locationError = message;
                snapshot.gpsEnabled = LocationTracker.isGpsEnabled(SensorHub.this.context);
                scheduleNotify();
            }
        });
        snapshot.hasCompass = hasCompassHardware();
        snapshot.hasBarometer = pressureSensor != null;
        snapshot.locationPermission = LocationTracker.hasPermission(this.context);
        snapshot.gpsEnabled = LocationTracker.isGpsEnabled(this.context);
    }

    private Sensor getSensor(int type) {
        return sensorManager == null ? null : sensorManager.getDefaultSensor(type);
    }

    private boolean hasCompassHardware() {
        return rotationVector != null || (accelerometer != null && magnetometer != null);
    }

    public SensorSnapshot getSnapshot() {
        return snapshot.copy();
    }

    public void start() {
        if (started) return;
        started = true;
        IntentFilter filter = new IntentFilter(LocationManager.PROVIDERS_CHANGED_ACTION);
        filter.addAction(LocationManager.MODE_CHANGED_ACTION);
        ContextCompat.registerReceiver(context, locationStateReceiver, filter,
                ContextCompat.RECEIVER_NOT_EXPORTED);
        locationReceiverRegistered = true;

        registerMotionSensors();
        snapshot.hasCompass = compassRegistered;
        snapshot.hasBarometer = baroRegistered;
        snapshot.locationPermission = LocationTracker.hasPermission(context);
        snapshot.gpsEnabled = LocationTracker.isGpsEnabled(context);
        if (snapshot.locationPermission) locationTracker.start();
        scheduleNotify();
    }

    private void registerMotionSensors() {
        compassRegistered = false;
        baroRegistered = false;
        if (sensorManager == null) return;
        if (rotationVector != null) {
            compassRegistered = sensorManager.registerListener(
                    this, rotationVector, SensorManager.SENSOR_DELAY_UI, main);
        }
        if (!compassRegistered && accelerometer != null && magnetometer != null) {
            boolean gOk = sensorManager.registerListener(this, accelerometer, SensorManager.SENSOR_DELAY_UI, main);
            boolean mOk = sensorManager.registerListener(this, magnetometer, SensorManager.SENSOR_DELAY_UI, main);
            if (gOk && mOk) {
                compassRegistered = true;
            } else {
                sensorManager.unregisterListener(this, accelerometer);
                sensorManager.unregisterListener(this, magnetometer);
            }
        }
        if (pressureSensor != null) {
            baroRegistered = sensorManager.registerListener(
                    this, pressureSensor, SensorManager.SENSOR_DELAY_NORMAL, main);
        }
    }

    public void stop() {
        started = false;
        if (locationReceiverRegistered) {
            context.unregisterReceiver(locationStateReceiver);
            locationReceiverRegistered = false;
        }
        if (sensorManager != null) sensorManager.unregisterListener(this);
        compassRegistered = false;
        baroRegistered = false;
        hasGravity = false;
        hasMagnetic = false;
        hasHeading = false;
        hasPressure = false;
        compassAccuracy = SensorManager.SENSOR_STATUS_UNRELIABLE;
        locationTracker.stop();
        snapshot.location = null;
        snapshot.compassReady = false;
        snapshot.pressureHpa = Float.NaN;
        snapshot.baroAltitude = Float.NaN;
        main.removeCallbacks(notifyRunnable);
        notifyScheduled = false;
    }

    public void setLocationPermission(boolean granted) {
        snapshot.locationPermission = granted && LocationTracker.hasPermission(context);
        snapshot.gpsEnabled = LocationTracker.isGpsEnabled(context);
        if (started && snapshot.locationPermission) {
            locationTracker.requestFreshFix();
        } else {
            locationTracker.stop();
            snapshot.location = null;
        }
        scheduleNotify();
    }

    public void refreshLocationState() {
        boolean granted = LocationTracker.hasPermission(context);
        snapshot.locationPermission = granted;
        snapshot.gpsEnabled = LocationTracker.isGpsEnabled(context);
        if (started && granted) {
            locationTracker.requestFreshFix();
        } else {
            locationTracker.stop();
            snapshot.location = null;
        }
        scheduleNotify();
    }

    public boolean hasLocationPermission() { return LocationTracker.hasPermission(context); }
    public boolean isGpsEnabled() { return LocationTracker.isGpsEnabled(context); }
    public boolean hasCompass() { return started ? compassRegistered : hasCompassHardware(); }
    public boolean hasBarometer() { return started ? baroRegistered : pressureSensor != null; }

    public void calibrateBarometer(float seaLevelHpa) {
        if (seaLevelHpa >= 950f && seaLevelHpa <= 1060f) {
            this.seaLevelPressureHpa = seaLevelHpa;
            if (hasPressure && Float.isFinite(snapshot.pressureHpa)) {
                snapshot.baroAltitude = SensorManager.getAltitude(seaLevelPressureHpa, snapshot.pressureHpa);
                if (started) scheduleNotify();
            }
        }
    }

    public void addListener(Listener listener) {
        if (listener == null) return;
        if (!listeners.contains(listener)) listeners.add(listener);
        listener.onSensorChanged(snapshot.copy());
    }

    public void removeListener(Listener listener) {
        listeners.remove(listener);
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        if (!started || event.values == null || event.values.length == 0) return;
        int type = event.sensor.getType();
        if (type == Sensor.TYPE_PRESSURE) {
            float raw = event.values[0];
            if (!Float.isFinite(raw) || raw <= 0f) return;
            snapshot.pressureHpa = hasPressure ? snapshot.pressureHpa + 0.2f * (raw - snapshot.pressureHpa) : raw;
            hasPressure = true;
            snapshot.baroAltitude = SensorManager.getAltitude(seaLevelPressureHpa, snapshot.pressureHpa);
            snapshot.hasBarometer = true;
            scheduleNotify();
            return;
        }
        if (event.values.length < 3 || !Float.isFinite(event.values[0])
                || !Float.isFinite(event.values[1]) || !Float.isFinite(event.values[2])) return;
        if (type == Sensor.TYPE_ROTATION_VECTOR) {
            SensorManager.getRotationMatrixFromVector(rotation, event.values);
            publishCompassHeading();
            return;
        }
        if (type == Sensor.TYPE_ACCELEROMETER) {
            lowPass(event.values, gravity, hasGravity);
            hasGravity = true;
        } else if (type == Sensor.TYPE_MAGNETIC_FIELD) {
            lowPass(event.values, magnetic, hasMagnetic);
            hasMagnetic = true;
        } else {
            return;
        }
        if (hasGravity && hasMagnetic && SensorManager.getRotationMatrix(rotation, null, gravity, magnetic)) {
            publishCompassHeading();
        }
    }

    private void publishCompassHeading() {
        SensorManager.getOrientation(rotation, orientation);
        float raw = (float) ((Math.toDegrees(orientation[0]) + 360) % 360);
        if (hasHeading) {
            float diff = raw - snapshot.azimuth;
            while (diff > 180f) diff -= 360f;
            while (diff < -180f) diff += 360f;
            snapshot.azimuth = ((snapshot.azimuth + diff * 0.24f) % 360f + 360f) % 360f;
        } else {
            snapshot.azimuth = raw;
            hasHeading = true;
        }
        snapshot.compassAccuracy = compassAccuracy;
        snapshot.hasCompass = true;
        snapshot.compassReady = true;
        snapshot.accelerometer = new float[]{gravity[0], gravity[1], gravity[2]};
        snapshot.magnetometer = new float[]{magnetic[0], magnetic[1], magnetic[2]};
        scheduleNotify();
    }

    private static void lowPass(float[] in, float[] out, boolean initialized) {
        if (!initialized) {
            System.arraycopy(in, 0, out, 0, 3);
            return;
        }
        for (int i = 0; i < 3; i++) out[i] += 0.15f * (in[i] - out[i]);
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int newAccuracy) {
        if (!started) return;
        int type = sensor.getType();
        if (type == Sensor.TYPE_ROTATION_VECTOR
                || type == Sensor.TYPE_ACCELEROMETER
                || type == Sensor.TYPE_MAGNETIC_FIELD) {
            compassAccuracy = newAccuracy;
        }
    }

    private void scheduleNotify() {
        if (notifyScheduled) return;
        notifyScheduled = true;
        snapshot.updatedAt = System.currentTimeMillis();
        main.postDelayed(notifyRunnable, 80);
    }
}
