package com.example.julang.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class GeoUtilsTest {

    @Test
    public void distanceBorobudurPrambanan() {
        double meters = GeoUtils.distance(-7.6079, 110.2038, -7.7520, 110.4915);
        assertTrue("jarak harus lebih dari 30 km", meters > 30000);
        assertTrue("jarak harus kurang dari 40 km", meters < 40000);
    }

    @Test
    public void bearingIsNormalized() {
        float bearing = GeoUtils.bearing(-7.28197, 112.79532, -7.2240, 112.7420);
        assertTrue(bearing >= 0f && bearing < 360f);
    }

    @Test
    public void angleDeltaTakesShortestPath() {
        assertEquals(-10f, GeoUtils.angleDelta(355f, 345f), 0.01f);
        assertEquals(10f, GeoUtils.angleDelta(5f, 15f), 0.01f);
    }
}
