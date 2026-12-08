package com.example.julang.rework.sensors;

/**
 * Pure-Java sensor states and immutable diagnostic snapshots ([MAP015]–[MAP018]).
 */
public final class SensorState {

    public enum GpsState {
        GRANTED_PRECISE,
        GRANTED_APPROXIMATE,
        DENIED,
        GPS_DISABLED,
        STALE,
        UNAVAILABLE
    }

    public enum CompassCalibration {
        HIGH,
        MEDIUM,
        LOW_NEEDS_CALIBRATION,
        UNAVAILABLE
    }

    public enum AltitudeSource {
        BAROMETER,
        GPS_ELLIPSOID,
        UNAVAILABLE
    }

    public static final class RawSensorReading {
        public boolean gpsHardwareAvailable = true;
        public boolean hasFinePermission;
        public boolean hasCoarsePermission;
        public boolean gpsProviderEnabled;
        public boolean hasFix;
        public double latitude;
        public double longitude;
        public float accuracyMeters;
        public long fixTimestampEpochMs;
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

        public DiagnosticSnapshot(
                GpsState gpsState,
                CompassCalibration compassCalibration,
                AltitudeSource altitudeSource,
                Double latitude,
                Double longitude,
                Float accuracyMeters,
                float azimuthDegrees,
                String compassCardinal,
                Float altitudeMeters,
                Float pressureHpa,
                boolean poorAccuracy,
                boolean mockOrDemo,
                boolean backgroundTrackingActive,
                String gpsLabelIndonesian,
                String compassLabelIndonesian,
                String altitudeLabelIndonesian,
                String combinedDiagnosticIndonesian) {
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

    private SensorState() {
    }
}
