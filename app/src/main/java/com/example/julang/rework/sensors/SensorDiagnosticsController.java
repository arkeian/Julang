package com.example.julang.rework.sensors;

import com.example.julang.rework.map.MapGeoMath;

import java.util.Locale;
import java.util.Objects;
import java.util.function.LongSupplier;

/** Lifecycle-aware, foreground-only sensor diagnostics controller. */
public final class SensorDiagnosticsController {

    public static final long STALE_FIX_AGE_MS = 120_000L;
    public static final float POOR_ACCURACY_THRESHOLD_METERS = 100.0f;

    public interface SensorBackend {
        void startForegroundListening();
        void stopAllListening();
        boolean isListening();
    }

    private final SensorBackend backend;
    private final LongSupplier clockMs;
    private boolean started;
    private SensorState.DiagnosticSnapshot latestSnapshot;

    public SensorDiagnosticsController(SensorBackend backend, LongSupplier clockMs) {
        this.backend = Objects.requireNonNull(backend, "backend");
        this.clockMs = Objects.requireNonNull(clockMs, "clockMs");
        this.latestSnapshot = evaluate(new SensorState.RawSensorReading());
    }

    public synchronized void onStart() {
        if (!started) {
            started = true;
            backend.startForegroundListening();
        }
    }

    public synchronized void onStop() {
        started = false;
        backend.stopAllListening();
    }

    public synchronized boolean isActive() { return started && backend.isListening(); }

    public synchronized SensorState.DiagnosticSnapshot getLatestSnapshot() { return latestSnapshot; }

    public synchronized SensorState.DiagnosticSnapshot evaluate(SensorState.RawSensorReading reading) {
        SensorState.RawSensorReading r = reading == null ? new SensorState.RawSensorReading() : reading;
        long nowMs = clockMs.getAsLong();

        SensorState.GpsState gpsState = resolveGpsState(r, nowMs);
        boolean locationAllowed = gpsState == SensorState.GpsState.GRANTED_PRECISE
                || gpsState == SensorState.GpsState.GRANTED_APPROXIMATE;
        boolean validCoords = locationAllowed && r.hasFix
                && MapGeoMath.isValidCoordinate(r.latitude, r.longitude)
                && Float.isFinite(r.accuracyMeters) && r.accuracyMeters >= 0f;
        boolean poorAccuracy = validCoords && r.accuracyMeters > POOR_ACCURACY_THRESHOLD_METERS;

        SensorState.CompassCalibration compassCal = resolveCompassCalibration(r);
        float normAzimuth = compassCal == SensorState.CompassCalibration.UNAVAILABLE
                ? Float.NaN : ((r.azimuthDegrees % 360f) + 360f) % 360f;
        String cardinal = compassCardinal(normAzimuth);

        SensorState.AltitudeSource altSource = resolveAltitudeSource(r, validCoords);
        Float altMeters = null;
        if (altSource == SensorState.AltitudeSource.BAROMETER) altMeters = r.baroAltitudeMeters;
        else if (altSource == SensorState.AltitudeSource.GPS_ELLIPSOID) altMeters = r.gpsAltitudeMeters;
        Float pressureHpa = altSource == SensorState.AltitudeSource.BAROMETER ? r.pressureHpa : null;

        String gpsLabel = buildGpsLabel(gpsState, r, validCoords, poorAccuracy);
        String compassLabel = buildCompassLabel(compassCal, normAzimuth, cardinal);
        String altLabel = buildAltitudeLabel(altSource, altMeters, pressureHpa);
        String combined = gpsLabel + " · " + compassLabel + " · " + altLabel
                + " · Pelacakan hanya saat layar aktif";

        latestSnapshot = new SensorState.DiagnosticSnapshot(
                gpsState, compassCal, altSource,
                validCoords ? r.latitude : null, validCoords ? r.longitude : null,
                validCoords ? r.accuracyMeters : null, normAzimuth, cardinal,
                altMeters, pressureHpa, poorAccuracy, validCoords && r.mockOrDemo, false,
                gpsLabel, compassLabel, altLabel, combined);
        return latestSnapshot;
    }

    private static SensorState.GpsState resolveGpsState(SensorState.RawSensorReading r, long nowMs) {
        if (!r.gpsHardwareAvailable) return SensorState.GpsState.UNAVAILABLE;
        if (!r.hasFinePermission && !r.hasCoarsePermission) return SensorState.GpsState.DENIED;
        if (!r.gpsProviderEnabled) return SensorState.GpsState.GPS_DISABLED;
        if (r.hasFix) {
            long ageMs = r.fixAgeMs != null ? r.fixAgeMs : nowMs - r.fixTimestampEpochMs;
            if (ageMs < 0 || ageMs > STALE_FIX_AGE_MS || (r.fixAgeMs == null && r.fixTimestampEpochMs <= 0)) {
                return SensorState.GpsState.STALE;
            }
        }
        return r.hasFinePermission ? SensorState.GpsState.GRANTED_PRECISE : SensorState.GpsState.GRANTED_APPROXIMATE;
    }

    private static SensorState.CompassCalibration resolveCompassCalibration(SensorState.RawSensorReading r) {
        if (!r.compassAvailable || !Float.isFinite(r.azimuthDegrees)) return SensorState.CompassCalibration.UNAVAILABLE;
        if (r.compassAccuracyLevel >= 3) return SensorState.CompassCalibration.HIGH;
        return r.compassAccuracyLevel == 2
                ? SensorState.CompassCalibration.MEDIUM : SensorState.CompassCalibration.LOW_NEEDS_CALIBRATION;
    }

    private static SensorState.AltitudeSource resolveAltitudeSource(SensorState.RawSensorReading r, boolean validFix) {
        if (r.barometerAvailable && Float.isFinite(r.pressureHpa) && r.pressureHpa > 0f && Float.isFinite(r.baroAltitudeMeters)) {
            return SensorState.AltitudeSource.BAROMETER;
        }
        if (validFix && r.hasGpsAltitude && Float.isFinite(r.gpsAltitudeMeters)) {
            return SensorState.AltitudeSource.GPS_ELLIPSOID;
        }
        return SensorState.AltitudeSource.UNAVAILABLE;
    }

    private static String buildGpsLabel(
            SensorState.GpsState state, SensorState.RawSensorReading r, boolean validCoords, boolean poorAccuracy) {
        String prefix;
        switch (state) {
            case UNAVAILABLE: prefix = "GPS tidak tersedia pada perangkat"; break;
            case DENIED: prefix = "Izin lokasi ditolak — tampilkan peta umum"; break;
            case GPS_DISABLED: prefix = "Layanan GPS nonaktif — aktifkan lokasi"; break;
            case STALE: prefix = "Posisi GPS kedaluwarsa"; break;
            case GRANTED_APPROXIMATE: prefix = validCoords ? "Lokasi perkiraan aktif" : "Mencari lokasi perkiraan"; break;
            default: prefix = validCoords ? "Lokasi presisi aktif" : "Mencari sinyal GPS"; break;
        }
        if (validCoords && r.mockOrDemo) prefix += " (Simulasi/Demo)";
        if (poorAccuracy) prefix += String.format(Locale.US, " · Akurasi lemah (±%.0f m)", r.accuracyMeters);
        else if (validCoords && r.accuracyMeters > 0f) prefix += String.format(Locale.US, " (±%.0f m)", r.accuracyMeters);
        return prefix;
    }

    private static String buildCompassLabel(SensorState.CompassCalibration cal, float azimuth, String cardinal) {
        switch (cal) {
            case UNAVAILABLE: return "Kompas tidak tersedia";
            case HIGH: return String.format(Locale.US, "Kompas %s (%.0f°) · Akurasi tinggi", cardinal, azimuth);
            case MEDIUM: return String.format(Locale.US, "Kompas %s (%.0f°) · Akurasi sedang", cardinal, azimuth);
            default: return String.format(Locale.US, "Kompas %s (%.0f°) · Perlu kalibrasi (gerakan angka 8)", cardinal, azimuth);
        }
    }

    private static String buildAltitudeLabel(SensorState.AltitudeSource source, Float alt, Float hpa) {
        if (source == SensorState.AltitudeSource.BAROMETER) {
            return String.format(Locale.US, "Ketinggian %.0f mdpl (Sumber: Barometer, %.1f hPa)",
                    alt != null ? alt : 0f, hpa != null ? hpa : 0f);
        }
        if (source == SensorState.AltitudeSource.GPS_ELLIPSOID) {
            return String.format(Locale.US, "Ketinggian %.0f m (Sumber: GPS Elipsoid, perkiraan)",
                    alt != null ? alt : 0f);
        }
        return "Ketinggian belum tersedia";
    }

    public static String compassCardinal(float azimuthDegrees) {
        if (!Float.isFinite(azimuthDegrees)) return "—";
        String[] dirs = {"U", "TL", "T", "TG", "S", "BD", "B", "BL"};
        return dirs[Math.round((((azimuthDegrees % 360f) + 360f) % 360f) / 45f) % 8];
    }
}
