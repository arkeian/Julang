package com.example.julang.rework.settings;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.hardware.Sensor;
import android.hardware.SensorManager;
import android.net.Uri;
import android.provider.Settings;

import androidx.core.content.ContextCompat;

import com.example.julang.rework.core.contracts.AppResult;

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

        String locLabel = fine ? "Lokasi presisi aktif"
                : (coarse ? "Lokasi perkiraan aktif" : "Izin lokasi belum aktif");
        String camLabel = cam ? "Kamera aktif" : "Izin kamera belum aktif";
        return locLabel + " • " + camLabel;
    }

    public static String sensorHardwareReport(Context context) {
        SensorManager sm = (SensorManager) context.getSystemService(Context.SENSOR_SERVICE);
        PackageManager pm = context.getPackageManager();
        boolean hasCam = pm.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY);
        boolean hasGps = pm.hasSystemFeature(PackageManager.FEATURE_LOCATION_GPS);
        boolean hasAccel = sm != null && sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null;
        boolean hasMag = sm != null && sm.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD) != null;
        boolean hasBaro = sm != null && sm.getDefaultSensor(Sensor.TYPE_PRESSURE) != null;

        return "GPS: " + yesNo(hasGps)
                + "\nKamera: " + yesNo(hasCam)
                + "\nKompas (Akselerometer + Magnetometer): " + yesNo(hasAccel && hasMag)
                + "\nBarometer: " + yesNo(hasBaro);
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

    private static String yesNo(boolean v) {
        return v ? "Tersedia" : "Tidak tersedia";
    }
}
