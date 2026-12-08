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
}
