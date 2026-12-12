package com.example.julang.rework.sensors;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Build;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

/** Foreground-only hardware step counter active strictly during walking navigation. */
public final class StepActivityTracker implements SensorEventListener {

    public interface Listener {
        void onSessionStepsUpdated(int stepsSinceStart);
    }

    private final Context appContext;
    @Nullable private final SensorManager sensorManager;
    @Nullable private final Sensor stepSensor;
    @Nullable private Listener listener;
    private float baselineSteps = -1f;
    private boolean active;

    public StepActivityTracker(@NonNull Context context) {
        this.appContext = context.getApplicationContext();
        this.sensorManager = (SensorManager) appContext.getSystemService(Context.SENSOR_SERVICE);
        this.stepSensor = sensorManager == null ? null : sensorManager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER);
    }

    public boolean isHardwareAvailable() { return stepSensor != null; }

    public boolean hasPermission() {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.Q
                || ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACTIVITY_RECOGNITION)
                == PackageManager.PERMISSION_GRANTED;
    }

    public void start(@NonNull Listener listener) {
        this.listener = listener;
        if (active || sensorManager == null || stepSensor == null || !hasPermission()) return;
        baselineSteps = -1f;
        try {
            active = sensorManager.registerListener(this, stepSensor, SensorManager.SENSOR_DELAY_NORMAL);
        } catch (SecurityException | IllegalStateException e) {
            active = false;
            this.listener = null;
        }
    }

    public void stop() {
        active = false;
        baselineSteps = -1f;
        listener = null;
        if (sensorManager != null) sensorManager.unregisterListener(this);
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        if (!active || event.sensor.getType() != Sensor.TYPE_STEP_COUNTER || event.values.length == 0) return;
        if (!hasPermission()) { stop(); return; }
        float total = event.values[0];
        if (!Float.isFinite(total) || total < 0f) return;
        if (baselineSteps < 0f || total < baselineSteps) baselineSteps = total;
        if (listener != null) listener.onSessionStepsUpdated(Math.max(0, Math.round(total - baselineSteps)));
    }

    @Override public void onAccuracyChanged(Sensor sensor, int accuracy) {}
}
