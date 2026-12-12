package com.example.julang.rework.settings;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.hardware.Sensor;
import android.hardware.SensorManager;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;

import androidx.core.content.ContextCompat;

import com.example.julang.rework.core.contracts.AppResult;
import com.example.julang.rework.sensors.ConnectivityMonitor;
import com.example.julang.sensor.LocationTracker;

/**
 * Real Android permission state, App Settings launcher, and sensor hardware diagnostics ([AX024], [AX027]).
 */
public final class SystemDiagnosticsAdapter {

    private SystemDiagnosticsAdapter() {
    }

    public static String permissionStatusSummary(Context context) {
        boolean fine = ContextCompat.checkSelfPermission(context,
                Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
        boolean coarse = ContextCompat.checkSelfPermission(context,
                Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
        boolean cam = ContextCompat.checkSelfPermission(context,
                Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED;
        boolean mic = ContextCompat.checkSelfPermission(context,
                Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;

        String locLabel = fine ? "Lokasi presisi aktif"
                : (coarse ? "Lokasi perkiraan aktif" : "Izin lokasi belum aktif");
        String camLabel = cam ? "Kamera aktif" : "Kamera perlu izin";
        String micLabel = mic ? "Mikrofon aktif" : "Mikrofon perlu izin";
        return locLabel + " • " + camLabel + " • " + micLabel;
    }

    public static String sensorHardwareReport(Context context) {
        SensorManager sm = (SensorManager) context.getSystemService(Context.SENSOR_SERVICE);
        PackageManager pm = context.getPackageManager();
        ConnectivityMonitor net = new ConnectivityMonitor(context);

        boolean hasCam = pm.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY);
        boolean hasGps = pm.hasSystemFeature(PackageManager.FEATURE_LOCATION_GPS);
        boolean hasMic = pm.hasSystemFeature(PackageManager.FEATURE_MICROPHONE);
        boolean hasRot = sm != null && sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) != null;
        boolean hasAccel = sm != null && sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null;
        boolean hasMag = sm != null && sm.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD) != null;
        boolean hasBaro = sm != null && sm.getDefaultSensor(Sensor.TYPE_PRESSURE) != null;
        boolean hasStep = sm != null && sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) != null;
        boolean hasBle = pm.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE);
        boolean hasWifi = pm.hasSystemFeature(PackageManager.FEATURE_WIFI);

        boolean finePerm = ContextCompat.checkSelfPermission(context,
                Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
        boolean coarsePerm = ContextCompat.checkSelfPermission(context,
                Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
        boolean locEnabled = LocationTracker.isGpsEnabled(context);
        boolean stepPerm = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q
                || ContextCompat.checkSelfPermission(context,
                Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED;

        String locState = !locEnabled ? " (lokasi perangkat nonaktif)"
                : (finePerm ? " (presisi aktif)"
                : (coarsePerm ? " (perkiraan aktif)" : " (izin belum aktif)"));

        return "GPS: " + yesNo(hasGps) + locState
                + "\nKompas: " + yesNo(hasRot || (hasAccel && hasMag)) + (hasRot ? " (Rotation Vector)" : "")
                + "\nBarometer: " + yesNo(hasBaro)
                + "\nKamera: " + yesNo(hasCam)
                + "\nMikrofon: " + yesNo(hasMic)
                + "\nInternet: " + (net.isOnline() ? (net.isMetered() ? "Terhubung (seluler)" : "Terhubung (Wi-Fi)") : "Luring")
                + "\nPenghitung Langkah: " + yesNo(hasStep) + (stepPerm ? "" : " (izin aktivitas belum aktif)")
                + "\nPerangkat Sekitar (Bluetooth/Wi-Fi): " + yesNo(hasBle || hasWifi);
    }

    public static AppResult<String> openSystemAppSettings(Context context) {
        try {
            Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + context.getPackageName()));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
            return AppResult.success("Membuka setelan sistem aplikasi.");
        } catch (Exception e) {
            return AppResult.error("Tidak dapat membuka setelan sistem.", e.getMessage(), false);
        }
    }

    public static AppResult<String> openLocationSettings(Context context) {
        try {
            Intent intent = new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
            return AppResult.success("Membuka setelan lokasi perangkat.");
        } catch (Exception e) {
            return AppResult.error("Tidak dapat membuka setelan lokasi.", e.getMessage(), false);
        }
    }

    private static String yesNo(boolean v) {
        return v ? "Tersedia" : "Tidak tersedia";
    }
}
