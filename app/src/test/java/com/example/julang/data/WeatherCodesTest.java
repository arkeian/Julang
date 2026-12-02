package com.example.julang.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class WeatherCodesTest {

    @Test
    public void rainCodesAreWet() {
        assertTrue(WeatherCodes.of(61).rainy);
        assertTrue(WeatherCodes.of(95).rainy);
        assertFalse(WeatherCodes.of(0).rainy);
    }

    @Test
    public void labelsAreIndonesian() {
        assertEquals("Cerah", WeatherCodes.of(0).label);
        assertEquals("Hujan lebat", WeatherCodes.of(65).label);
    }
}
