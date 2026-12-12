package com.example.julang.sensor;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class SensorSnapshotTest {
    @Test
    public void hardwareCapabilityAloneDoesNotInventAltitude() {
        SensorSnapshot snapshot = new SensorSnapshot();
        snapshot.hasBarometer = true;
        assertFalse(snapshot.hasBarometerReading());
        assertFalse(snapshot.altitudeAvailable());
        assertTrue(Float.isNaN(snapshot.altitudeMeters()));
        assertEquals("Menunggu data", snapshot.altitudeSource());
    }

    @Test
    public void realBarometerSampleAcceptsZeroOrNegativeAltitude() {
        SensorSnapshot snapshot = new SensorSnapshot();
        snapshot.hasBarometer = true;
        snapshot.pressureHpa = 1013.25f;
        snapshot.baroAltitude = 0f;
        assertTrue(snapshot.hasBarometerReading());
        assertTrue(snapshot.altitudeAvailable());
        assertEquals(0f, snapshot.altitudeMeters(), 0f);
        assertEquals("Barometer", snapshot.altitudeSource());
        snapshot.baroAltitude = -12f;
        assertEquals(-12f, snapshot.altitudeMeters(), 0f);
    }

    @Test
    public void malformedBarometerSamplesAreUnavailable() {
        SensorSnapshot snapshot = new SensorSnapshot();
        snapshot.hasBarometer = true;
        snapshot.baroAltitude = 20f;
        for (float pressure : new float[]{0f, -1f, Float.NaN, Float.POSITIVE_INFINITY}) {
            snapshot.pressureHpa = pressure;
            assertFalse(snapshot.altitudeAvailable());
        }
        snapshot.pressureHpa = 1013.25f;
        snapshot.baroAltitude = Float.POSITIVE_INFINITY;
        assertFalse(snapshot.altitudeAvailable());
        snapshot.baroAltitude = 20f;
        snapshot.hasBarometer = false;
        assertFalse(snapshot.altitudeAvailable());
    }

    @Test
    public void snapshotCopyPreservesReadinessAndDoesNotShareSensorArrays() {
        SensorSnapshot original = new SensorSnapshot();
        original.hasCompass = true;
        assertFalse(original.compassReady);
        original.compassReady = true;
        original.accelerometer[0] = 1f;
        original.magnetometer[0] = 2f;
        SensorSnapshot copy = original.copy();
        assertTrue(copy.compassReady);
        copy.accelerometer[0] = 9f;
        copy.magnetometer[0] = 9f;
        assertEquals(1f, original.accelerometer[0], 0f);
        assertEquals(2f, original.magnetometer[0], 0f);
    }
}
