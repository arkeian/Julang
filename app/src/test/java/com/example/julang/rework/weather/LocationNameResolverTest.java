package com.example.julang.rework.weather;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class LocationNameResolverTest {
    @Test
    public void prefersCityOverDistrict() {
        assertEquals("Surabaya", LocationNameResolver.pick("Kota Surabaya", "Kecamatan Sukolilo", "Jawa Timur"));
        assertEquals("Sleman", LocationNameResolver.pick("Kabupaten Sleman", null, "DI Yogyakarta"));
        assertEquals("Surabaya", LocationNameResolver.pick("Surabaya City", null, null));
    }

    @Test
    public void fallsBackToProvinceThenNull() {
        assertEquals("Bali", LocationNameResolver.pick(null, null, "Bali"));
        assertNull(LocationNameResolver.pick(null, " ", null));
    }
}
