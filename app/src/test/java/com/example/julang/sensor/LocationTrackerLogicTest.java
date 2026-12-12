package com.example.julang.sensor;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class LocationTrackerLogicTest {

    @Test
    public void isValidCoordinateRejectsInvalidAndNullIslandAndAcceptsValidPoints() {
        assertFalse(LocationTracker.isValidCoordinate(0.0, 0.0));
        assertFalse(LocationTracker.isValidCoordinate(Double.NaN, 112.7));
        assertFalse(LocationTracker.isValidCoordinate(-7.28, Double.POSITIVE_INFINITY));
        assertFalse(LocationTracker.isValidCoordinate(91.0, 112.7));
        assertFalse(LocationTracker.isValidCoordinate(-7.28, -181.0));

        assertTrue(LocationTracker.isValidCoordinate(-7.288825, 112.795469));
        assertTrue(LocationTracker.isValidCoordinate(-7.7520, 110.4915));
    }

    @Test
    public void isBetterCandidatePrefersFreshFixesAndBetterAccuracyWithinWindow() {
        long t0 = 1_700_000_000_000L;

        // First real fix beats uninitialized state
        assertTrue(LocationTracker.isBetterCandidate(t0, 200f, true, 0L, 0f, false));

        // Significantly newer fix (>30s) always wins even if slightly lower accuracy
        assertTrue(LocationTracker.isBetterCandidate(t0 + 45_000L, 200f, true, t0, 12f, true));

        // Much older stale fix (>30s behind) never overwrites fresh fix
        assertFalse(LocationTracker.isBetterCandidate(t0 - 45_000L, 5f, true, t0, 150f, true));

        // Within 30s window, substantially more accurate fix wins
        assertTrue(LocationTracker.isBetterCandidate(t0 + 5_000L, 18f, true, t0, 200f, true));
        assertTrue(LocationTracker.isBetterCandidate(t0 - 2_000L, 18f, true, t0, 200f, true));

        // Within 30s window, vastly less accurate fix does not replace a sharp fix
        assertFalse(LocationTracker.isBetterCandidate(t0 + 2_000L, 450f, true, t0, 15f, true));
    }
    @Test
    public void fixFreshnessRejectsUnknownFutureAndExpiredMonotonicTimes() {
        long now = 100_000_000_000L;
        assertFalse(LocationTracker.isFreshFix(0L, now));
        assertFalse(LocationTracker.isFreshFix(-1L, now));
        assertFalse(LocationTracker.isFreshFix(now + 1L, now));
        assertTrue(LocationTracker.isFreshFix(now, now));
        assertTrue(LocationTracker.isFreshFix(now - 60_000_000_000L, now));
        assertFalse(LocationTracker.isFreshFix(now - 60_000_000_001L, now));
    }

}
