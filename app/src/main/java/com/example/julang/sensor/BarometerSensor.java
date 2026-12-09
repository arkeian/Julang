package com.example.julang.sensor;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Handler;
import android.os.Looper;

/** Sensor posisi ketinggian memakai barometer (TYPE_PRESSURE). */
public class BarometerSensor implements SensorEventListener {

    public interface Listener {
        void onPressure(float pressureHpa, float altitudeMeters);
    }

    private final SensorManager sensorManager;
    private final Sensor pressureSensor;
    private final Handler main = new Handler(Looper.getMainLooper());
    private boolean started;
    private float pressure;
    private float seaLevelPressureHpa = SensorManager.PRESSURE_STANDARD_ATMOSPHERE;
    private float altitude;
    private boolean hasValue;
    private Listener listener;

    public BarometerSensor(Context context) {
        sensorManager = (SensorManager) context.getSystemService(Context.SENSOR_SERVICE);
        pressureSensor = sensorManager == null ? null
                : sensorManager.getDefaultSensor(Sensor.TYPE_PRESSURE);
    }

    public boolean isAvailable() {
        return pressureSensor != null;
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    public void setSeaLevelPressureHpa(float seaLevelHpa) {
        if (seaLevelHpa >= 950f && seaLevelHpa <= 1060f) {
            this.seaLevelPressureHpa = seaLevelHpa;
            if (hasValue) {
                altitude = SensorManager.getAltitude(seaLevelPressureHpa, pressure);
            }
        }
    }

    public void start() {
        if (started || sensorManager == null || pressureSensor == null) {
            return;
        }
        started = true;
        sensorManager.registerListener(this, pressureSensor,
                SensorManager.SENSOR_DELAY_NORMAL, main);
    }

    public void stop() {
        started = false;
        if (sensorManager != null) {
            sensorManager.unregisterListener(this);
        }
    }

    public float getPressure() {
        return pressure;
    }

    public float getAltitude() {
        return altitude;
    }

    public boolean hasValue() {
        return hasValue;
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        if (event.sensor.getType() != Sensor.TYPE_PRESSURE) {
            return;
        }
        float raw = event.values[0];
        if (!hasValue) {
            pressure = raw;
            hasValue = true;
        } else {
            pressure = pressure + 0.2f * (raw - pressure);
        }
        altitude = SensorManager.getAltitude(seaLevelPressureHpa, pressure);
        if (listener != null) {
            listener.onPressure(pressure, altitude);
        }
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
    }
}
