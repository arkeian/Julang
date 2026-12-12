package com.example.julang.rework.sensors;

import com.example.julang.rework.map.MapGeoMath;

/** Pure-Java sensor states and immutable diagnostic snapshots. */
public final class SensorState {

    public enum GpsState { GRANTED_PRECISE, GRANTED_APPROXIMATE, DENIED, GPS_DISABLED, STALE, UNAVAILABLE }
    public enum CompassCalibration { HIGH, MEDIUM, LOW_NEEDS_CALIBRATION, UNAVAILABLE }
    public enum AltitudeSource { BAROMETER, GPS_ELLIPSOID, UNAVAILABLE }

    public static final class RawSensorReading {
        public boolean gpsHardwareAvailable = true;
        public boolean hasFinePermission;
        public boolean hasCoarsePermission;
        public boolean gpsProviderEnabled;
        public boolean hasFix;
        public double latitude;
        public double longitude;
        public float accuracyMeters = Float.NaN;
        public long fixTimestampEpochMs;
        /** Monotonic fix age from Android; null for timestamp-based fixture callers. */
        public Long fixAgeMs;
        public boolean mockOrDemo;
        public boolean compassAvailable;
        public float azimuthDegrees;
        public int compassAccuracyLevel;
        public boolean barometerAvailable;
        public float pressureHpa;
        public float baroAltitudeMeters;
        public boolean hasGpsAltitude;
        public float gpsAltitudeMeters;
        public String locationError = "";
    }

    public static final class DiagnosticSnapshot {
        public final GpsState gpsState;
        public final CompassCalibration compassCalibration;
        public final AltitudeSource altitudeSource;
        public final Double latitude;
        public final Double longitude;
        public final Float accuracyMeters;
        public final float azimuthDegrees;
        public final String compassCardinal;
        public final Float altitudeMeters;
        public final Float pressureHpa;
        public final boolean poorAccuracy;
        public final boolean mockOrDemo;
        public final boolean backgroundTrackingActive;
        public final String gpsLabelIndonesian;
        public final String compassLabelIndonesian;
        public final String altitudeLabelIndonesian;
        public final String combinedDiagnosticIndonesian;

        /** Live navigation readiness; fix freshness is resolved by the diagnostics controller. */
        public boolean canStartNavigation() {
            return gpsState == GpsState.GRANTED_PRECISE && !mockOrDemo
                    && latitude != null && longitude != null
                    && MapGeoMath.isValidCoordinate(latitude, longitude)
                    && accuracyMeters != null && Float.isFinite(accuracyMeters)
                    && accuracyMeters >= 0f
                    && accuracyMeters <= SensorDiagnosticsController.POOR_ACCURACY_THRESHOLD_METERS;
        }

        public DiagnosticSnapshot(
                GpsState gpsState, CompassCalibration compassCalibration, AltitudeSource altitudeSource,
                Double latitude, Double longitude, Float accuracyMeters,
                float azimuthDegrees, String compassCardinal, Float altitudeMeters, Float pressureHpa,
                boolean poorAccuracy, boolean mockOrDemo, boolean backgroundTrackingActive,
                String gpsLabelIndonesian, String compassLabelIndonesian,
                String altitudeLabelIndonesian, String combinedDiagnosticIndonesian) {
            this.gpsState = gpsState;
            this.compassCalibration = compassCalibration;
            this.altitudeSource = altitudeSource;
            this.latitude = latitude;
            this.longitude = longitude;
            this.accuracyMeters = accuracyMeters;
            this.azimuthDegrees = azimuthDegrees;
            this.compassCardinal = compassCardinal;
            this.altitudeMeters = altitudeMeters;
            this.pressureHpa = pressureHpa;
            this.poorAccuracy = poorAccuracy;
            this.mockOrDemo = mockOrDemo;
            this.backgroundTrackingActive = backgroundTrackingActive;
            this.gpsLabelIndonesian = gpsLabelIndonesian;
            this.compassLabelIndonesian = compassLabelIndonesian;
            this.altitudeLabelIndonesian = altitudeLabelIndonesian;
            this.combinedDiagnosticIndonesian = combinedDiagnosticIndonesian;
        }
    }

    private SensorState() {}
}
