package com.example.julang.rework.sensors;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.julang.rework.core.fixtures.SyntheticFixtures;

import org.junit.Test;

import java.util.concurrent.atomic.AtomicLong;

public class SensorDiagnosticsControllerTest {

    private static final class FakeBackend implements SensorDiagnosticsController.SensorBackend {
        boolean listening;
        int startCount;
        int stopCount;

        @Override public void startForegroundListening() {
            listening = true;
            startCount++;
        }

        @Override public void stopAllListening() {
            listening = false;
            stopCount++;
        }

        @Override public boolean isListening() {
            return listening;
        }
    }

    @Test
    public void lifecycleStartAndStopEnforceForegroundOnlyAndStopSubscriptions() {
        FakeBackend backend = new FakeBackend();
        AtomicLong clock = new AtomicLong(SyntheticFixtures.FIXED_TIMESTAMP_MS);
        SensorDiagnosticsController controller = new SensorDiagnosticsController(backend, clock::get);

        assertFalse(controller.isActive());
        controller.onStart();
        assertTrue(controller.isActive());
        assertEquals(1, backend.startCount);

        controller.onStop();
        assertFalse(controller.isActive());
        assertFalse(backend.listening);
        assertEquals(1, backend.stopCount);
    }

    @Test
    public void evaluatesGpsStatesPermissionAccuracyMockAndStaleness() {
        FakeBackend backend = new FakeBackend();
        AtomicLong clock = new AtomicLong(SyntheticFixtures.FIXED_TIMESTAMP_MS);
        SensorDiagnosticsController controller = new SensorDiagnosticsController(backend, clock::get);

        // Denied permission
        SensorState.RawSensorReading r = new SensorState.RawSensorReading();
        SensorState.DiagnosticSnapshot denied = controller.evaluate(r);
        assertEquals(SensorState.GpsState.DENIED, denied.gpsState);
        assertFalse(denied.backgroundTrackingActive);

        // GPS disabled
        r.hasFinePermission = true;
        r.gpsProviderEnabled = false;
        assertEquals(SensorState.GpsState.GPS_DISABLED, controller.evaluate(r).gpsState);

        // Approximate permission with poor accuracy + mock
        r.hasFinePermission = false;
        r.hasCoarsePermission = true;
        r.gpsProviderEnabled = true;
        r.hasFix = true;
        r.latitude = -7.7520;
        r.longitude = 110.4915;
        r.accuracyMeters = 250.0f;
        r.fixTimestampEpochMs = clock.get();
        r.mockOrDemo = true;
        SensorState.DiagnosticSnapshot approx = controller.evaluate(r);
        assertEquals(SensorState.GpsState.GRANTED_APPROXIMATE, approx.gpsState);
        assertTrue(approx.poorAccuracy);
        assertTrue(approx.mockOrDemo);
        assertTrue(approx.gpsLabelIndonesian.contains("Simulasi/Demo"));

        // Stale fix (> 120s)
        r.hasFinePermission = true;
        clock.addAndGet(SensorDiagnosticsController.STALE_FIX_AGE_MS + 10_000L);
        assertEquals(SensorState.GpsState.STALE, controller.evaluate(r).gpsState);

        // Hardware unavailable
        r.gpsHardwareAvailable = false;
        assertEquals(SensorState.GpsState.UNAVAILABLE, controller.evaluate(r).gpsState);
    }

    @Test
    public void evaluatesCompassCalibrationAndBarometerVsGpsAltitudeFallback() {
        FakeBackend backend = new FakeBackend();
        SensorDiagnosticsController controller =
                new SensorDiagnosticsController(backend, () -> SyntheticFixtures.FIXED_TIMESTAMP_MS);

        SensorState.RawSensorReading r = new SensorState.RawSensorReading();
        r.hasFinePermission = true;
        r.gpsProviderEnabled = true;
        r.hasFix = true;
        r.latitude = -7.7520;
        r.longitude = 110.4915;
        r.fixTimestampEpochMs = SyntheticFixtures.FIXED_TIMESTAMP_MS;
        r.accuracyMeters = 10f;
        r.compassAvailable = true;
        r.azimuthDegrees = 90.0f;
        r.compassAccuracyLevel = 1;
        r.barometerAvailable = true;
        r.pressureHpa = 1005.2f;
        r.baroAltitudeMeters = 160.0f;
        r.hasGpsAltitude = true;
        r.gpsAltitudeMeters = 152.0f;

        SensorState.DiagnosticSnapshot baroSnap = controller.evaluate(r);
        assertEquals(SensorState.CompassCalibration.LOW_NEEDS_CALIBRATION, baroSnap.compassCalibration);
        assertEquals("T", baroSnap.compassCardinal);
        assertTrue(baroSnap.compassLabelIndonesian.contains("angka 8"));
        assertEquals(SensorState.AltitudeSource.BAROMETER, baroSnap.altitudeSource);
        assertEquals(160.0f, baroSnap.altitudeMeters, 0.01f);

        // Barometer absent -> fallback to GPS altitude
        r.barometerAvailable = false;
        r.compassAccuracyLevel = 3;
        SensorState.DiagnosticSnapshot gpsAltSnap = controller.evaluate(r);
        assertEquals(SensorState.CompassCalibration.HIGH, gpsAltSnap.compassCalibration);
        assertEquals(SensorState.AltitudeSource.GPS_ELLIPSOID, gpsAltSnap.altitudeSource);
        assertEquals(152.0f, gpsAltSnap.altitudeMeters, 0.01f);

        // Neither available -> UNAVAILABLE
        r.hasGpsAltitude = false;
        r.compassAvailable = false;
        SensorState.DiagnosticSnapshot noneSnap = controller.evaluate(r);
        assertEquals(SensorState.AltitudeSource.UNAVAILABLE, noneSnap.altitudeSource);
        assertEquals(SensorState.CompassCalibration.UNAVAILABLE, noneSnap.compassCalibration);
        assertNull(noneSnap.altitudeMeters);
    }
    private static SensorState.RawSensorReading freshReading() {
        SensorState.RawSensorReading r = new SensorState.RawSensorReading();
        r.hasFinePermission = true;
        r.gpsProviderEnabled = true;
        r.hasFix = true;
        r.latitude = -7.7520;
        r.longitude = 110.4915;
        r.accuracyMeters = 10f;
        r.fixTimestampEpochMs = SyntheticFixtures.FIXED_TIMESTAMP_MS;
        r.hasGpsAltitude = true;
        r.gpsAltitudeMeters = 152f;
        return r;
    }

    private static SensorDiagnosticsController controller() {
        return new SensorDiagnosticsController(new FakeBackend(), () -> SyntheticFixtures.FIXED_TIMESTAMP_MS);
    }

    private static void assertNoLocationOrGpsAltitude(SensorState.DiagnosticSnapshot snapshot) {
        assertNull(snapshot.latitude);
        assertNull(snapshot.longitude);
        assertNull(snapshot.accuracyMeters);
        assertNull(snapshot.altitudeMeters);
        assertFalse(snapshot.poorAccuracy);
        assertEquals(SensorState.AltitudeSource.UNAVAILABLE, snapshot.altitudeSource);
    }

    @Test
    public void deniedDisabledUnavailableAndStaleFixesDoNotPublishCoordinatesOrGpsAltitude() {
        SensorDiagnosticsController controller = controller();
        SensorState.RawSensorReading r = freshReading();
        r.hasFinePermission = false;
        assertNoLocationOrGpsAltitude(controller.evaluate(r));
        r.hasFinePermission = true;
        r.gpsProviderEnabled = false;
        assertEquals(SensorState.GpsState.GPS_DISABLED, controller.evaluate(r).gpsState);
        assertNoLocationOrGpsAltitude(controller.evaluate(r));
        r.gpsProviderEnabled = true;
        r.gpsHardwareAvailable = false;
        assertNoLocationOrGpsAltitude(controller.evaluate(r));
        r.gpsHardwareAvailable = true;
        r.fixTimestampEpochMs -= SensorDiagnosticsController.STALE_FIX_AGE_MS + 1L;
        assertNoLocationOrGpsAltitude(controller.evaluate(r));
    }

    @Test
    public void invalidTimestampCannotBecomeFreshByReadingTheSnapshot() {
        SensorDiagnosticsController controller = controller();
        SensorState.RawSensorReading r = freshReading();
        for (long timestamp : new long[]{0L, -1L, SyntheticFixtures.FIXED_TIMESTAMP_MS + 1L}) {
            r.fixTimestampEpochMs = timestamp;
            assertEquals(SensorState.GpsState.STALE, controller.evaluate(r).gpsState);
            assertNoLocationOrGpsAltitude(controller.evaluate(r));
        }
    }

    @Test
    public void monotonicAgeControlsFreshnessEvenWhenWallClockChanges() {
        SensorDiagnosticsController controller = controller();
        SensorState.RawSensorReading r = freshReading();
        r.fixTimestampEpochMs = SyntheticFixtures.FIXED_TIMESTAMP_MS + 3_600_000L;
        r.fixAgeMs = 1_000L;
        assertEquals(-7.7520, controller.evaluate(r).latitude, 0.00001);
        r.fixAgeMs = SensorDiagnosticsController.STALE_FIX_AGE_MS;
        assertTrue(controller.evaluate(r).latitude != null);
        for (long age : new long[]{-1L, SensorDiagnosticsController.STALE_FIX_AGE_MS + 1L, Long.MAX_VALUE}) {
            r.fixAgeMs = age;
            assertNoLocationOrGpsAltitude(controller.evaluate(r));
        }
    }

    @Test
    public void malformedPositionAndAccuracyDoNotReachTheMap() {
        SensorDiagnosticsController controller = controller();
        SensorState.RawSensorReading r = freshReading();
        for (float accuracy : new float[]{Float.NaN, Float.POSITIVE_INFINITY, -1f}) {
            r.accuracyMeters = accuracy;
            assertNoLocationOrGpsAltitude(controller.evaluate(r));
        }
        r.accuracyMeters = 10f;
        r.latitude = Double.NaN;
        assertNoLocationOrGpsAltitude(controller.evaluate(r));
    }

    @Test
    public void missingOrMalformedHeadingDoesNotInventNorth() {
        SensorState.RawSensorReading r = freshReading();
        for (float azimuth : new float[]{Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY}) {
            r.compassAvailable = true;
            r.azimuthDegrees = azimuth;
            SensorState.DiagnosticSnapshot snapshot = controller().evaluate(r);
            assertEquals(SensorState.CompassCalibration.UNAVAILABLE, snapshot.compassCalibration);
            assertTrue(Float.isNaN(snapshot.azimuthDegrees));
            assertEquals("—", snapshot.compassCardinal);
            assertFalse(snapshot.compassLabelIndonesian.contains("NaN"));
        }
        r.compassAvailable = false;
        r.azimuthDegrees = 0f;
        assertEquals("—", controller().evaluate(r).compassCardinal);
    }

    @Test
    public void barometerWorksWithoutLocationButRejectsNonfinitePressureAndAltitude() {
        SensorState.RawSensorReading r = new SensorState.RawSensorReading();
        r.barometerAvailable = true;
        r.pressureHpa = 1013.25f;
        r.baroAltitudeMeters = -12f;
        SensorState.DiagnosticSnapshot snapshot = controller().evaluate(r);
        assertEquals(SensorState.GpsState.DENIED, snapshot.gpsState);
        assertEquals(SensorState.AltitudeSource.BAROMETER, snapshot.altitudeSource);
        assertEquals(-12f, snapshot.altitudeMeters, 0f);
        for (float pressure : new float[]{Float.NaN, Float.POSITIVE_INFINITY, -1f, 0f}) {
            r.pressureHpa = pressure;
            assertNull(controller().evaluate(r).altitudeMeters);
        }
        r.pressureHpa = 1013.25f;
        r.baroAltitudeMeters = Float.NaN;
        assertNull(controller().evaluate(r).altitudeMeters);
        r.barometerAvailable = false;
        r = freshReading();
        r.gpsAltitudeMeters = Float.POSITIVE_INFINITY;
        assertNull(controller().evaluate(r).altitudeMeters);
    }
    @Test
    public void navigationAcceptsPreciseFixWithoutCompassOrBarometerAndIncludesAccuracyBoundary() {
        SensorState.RawSensorReading r = freshReading();
        r.compassAvailable = false;
        r.barometerAvailable = false;
        r.hasGpsAltitude = false;
        for (float accuracy : new float[]{0f, 10f, 100f}) {
            r.accuracyMeters = accuracy;
            assertTrue(controller().evaluate(r).canStartNavigation());
        }
        r.accuracyMeters = Math.nextUp(100f);
        SensorState.DiagnosticSnapshot inaccurate = controller().evaluate(r);
        assertFalse(inaccurate.canStartNavigation());
        assertTrue(inaccurate.latitude != null);
    }

    @Test
    public void navigationRejectsApproximateFixButPreservesMapCoordinates() {
        SensorState.RawSensorReading r = freshReading();
        r.hasFinePermission = false;
        r.hasCoarsePermission = true;
        SensorState.DiagnosticSnapshot approximate = controller().evaluate(r);
        assertFalse(approximate.canStartNavigation());
        assertTrue(approximate.latitude != null);
        assertTrue(approximate.longitude != null);
    }

    @Test
    public void navigationRejectsMissingInvalidStaleDeniedDisabledAndMockFixes() {
        SensorDiagnosticsController controller = controller();
        SensorState.RawSensorReading r = freshReading();
        r.hasFix = false;
        assertFalse(controller.evaluate(r).canStartNavigation());
        r = freshReading();
        r.hasFinePermission = false;
        assertFalse(controller.evaluate(r).canStartNavigation());
        r = freshReading();
        r.gpsProviderEnabled = false;
        assertFalse(controller.evaluate(r).canStartNavigation());
        r = freshReading();
        r.gpsHardwareAvailable = false;
        assertFalse(controller.evaluate(r).canStartNavigation());
        r = freshReading();
        r.fixTimestampEpochMs -= SensorDiagnosticsController.STALE_FIX_AGE_MS + 1;
        assertFalse(controller.evaluate(r).canStartNavigation());
        r = freshReading();
        r.latitude = Double.NaN;
        assertFalse(controller.evaluate(r).canStartNavigation());
        r = freshReading();
        r.mockOrDemo = true;
        assertFalse(controller.evaluate(r).canStartNavigation());
        r = freshReading();
        for (float accuracy : new float[]{Float.NaN, Float.POSITIVE_INFINITY, -1f}) {
            r.accuracyMeters = accuracy;
            assertFalse(controller.evaluate(r).canStartNavigation());
        }
        r = new SensorState.RawSensorReading();
        assertTrue(Float.isNaN(r.accuracyMeters));
    }
}
