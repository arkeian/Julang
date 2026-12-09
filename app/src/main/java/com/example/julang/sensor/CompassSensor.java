package com.example.julang.sensor;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Handler;
import android.os.Looper;

/**
 * Kompas digital dari accelerometer + magnetometer.
 * Azimuth 0° = Utara, 90° = Timur.
 */
public class CompassSensor implements SensorEventListener {

    public interface Listener {
        void onCompass(float azimuth, int accuracy, float[] accelerometer, float[] magnetometer);
    }

    private final SensorManager sensorManager;
    private final Sensor rotationVector;
    private final Sensor accelerometer;
    private final Sensor magnetometer;
    private final Handler main = new Handler(Looper.getMainLooper());

    private final float[] gravity = new float[3];
    private final float[] magnetic = new float[3];
    private final float[] rotation = new float[9];
    private final float[] orientation = new float[3];
    private boolean hasGravity;
    private boolean hasMagnetic;
    private boolean usingRotationVector;
    private boolean started;

    private int accuracy = SensorManager.SENSOR_STATUS_UNRELIABLE;
    private float azimuth;
    private Listener listener;

    public CompassSensor(Context context) {
        sensorManager = (SensorManager) context.getSystemService(Context.SENSOR_SERVICE);
        rotationVector = sensorManager == null ? null
                : sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
        accelerometer = sensorManager == null ? null
                : sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        magnetometer = sensorManager == null ? null
                : sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD);
    }

    public boolean isAvailable() {
        return rotationVector != null || (accelerometer != null && magnetometer != null);
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    public void start() {
        if (started || sensorManager == null || !isAvailable()) {
            return;
        }
        started = true;
        if (rotationVector != null) {
            usingRotationVector = sensorManager.registerListener(
                    this, rotationVector, SensorManager.SENSOR_DELAY_UI, main);
        }
        if (!usingRotationVector && accelerometer != null && magnetometer != null) {
            sensorManager.registerListener(this, accelerometer, SensorManager.SENSOR_DELAY_UI,
                    main);
            sensorManager.registerListener(this, magnetometer, SensorManager.SENSOR_DELAY_UI,
                    main);
        }
    }

    public void stop() {
        started = false;
        usingRotationVector = false;
        if (sensorManager != null) {
            sensorManager.unregisterListener(this);
        }
        hasGravity = false;
        hasMagnetic = false;
    }

    public float getAzimuth() {
        return azimuth;
    }

    public int getAccuracy() {
        return accuracy;
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        if (event.sensor.getType() == Sensor.TYPE_ROTATION_VECTOR) {
            SensorManager.getRotationMatrixFromVector(rotation, event.values);
            SensorManager.getOrientation(rotation, orientation);
            float raw = (float) ((Math.toDegrees(orientation[0]) + 360) % 360);
            azimuth = smoothAngle(azimuth, raw, 0.24f);
            if (listener != null) {
                listener.onCompass(azimuth, accuracy,
                        new float[]{gravity[0], gravity[1], gravity[2]},
                        new float[]{magnetic[0], magnetic[1], magnetic[2]});
            }
            return;
        }
        if (event.sensor.getType() == Sensor.TYPE_ACCELEROMETER) {
            lowPass(event.values, gravity, hasGravity);
            hasGravity = true;
        } else if (event.sensor.getType() == Sensor.TYPE_MAGNETIC_FIELD) {
            lowPass(event.values, magnetic, hasMagnetic);
            hasMagnetic = true;
        } else {
            return;
        }
        if (!hasGravity || !hasMagnetic) {
            return;
        }
        if (!SensorManager.getRotationMatrix(rotation, null, gravity, magnetic)) {
            return;
        }
        SensorManager.getOrientation(rotation, orientation);
        float raw = (float) ((Math.toDegrees(orientation[0]) + 360) % 360);
        azimuth = smoothAngle(azimuth, raw, 0.24f);
        if (listener != null) {
            listener.onCompass(azimuth, accuracy,
                    new float[]{gravity[0], gravity[1], gravity[2]},
                    new float[]{magnetic[0], magnetic[1], magnetic[2]});
        }
    }

    private void lowPass(float[] input, float[] output, boolean initialized) {
        if (!initialized) {
            System.arraycopy(input, 0, output, 0, 3);
            return;
        }
        final float alpha = 0.15f;
        for (int i = 0; i < 3; i++) {
            output[i] = output[i] + alpha * (input[i] - output[i]);
        }
    }

    private float smoothAngle(float from, float to, float factor) {
        float diff = to - from;
        while (diff > 180) {
            diff -= 360;
        }
        while (diff < -180) {
            diff += 360;
        }
        return ((from + diff * factor) % 360 + 360) % 360;
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int newAccuracy) {
        int type = sensor.getType();
        if (type == Sensor.TYPE_ROTATION_VECTOR
                || type == Sensor.TYPE_ACCELEROMETER
                || type == Sensor.TYPE_MAGNETIC_FIELD) {
            accuracy = newAccuracy;
        }
    }
}
