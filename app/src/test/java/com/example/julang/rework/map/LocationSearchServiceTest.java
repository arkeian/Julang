package com.example.julang.rework.map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import com.example.julang.rework.core.contracts.AppResult;

import org.junit.Test;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

public class LocationSearchServiceTest {

    private static final String SAMPLE_RESPONSE = "[{"
            + "\"place_id\":123,"
            + "\"osm_type\":\"node\","
            + "\"osm_id\":987,"
            + "\"lat\":\"-6.1753924\","
            + "\"lon\":\"106.8271528\","
            + "\"display_name\":\"Monumen Nasional, Gambir, Jakarta Pusat, DKI Jakarta, Indonesia\","
            + "\"name\":\"Monumen Nasional\","
            + "\"class\":\"historic\","
            + "\"type\":\"monument\","
            + "\"address\":{"
            + "\"city\":\"Jakarta Pusat\","
            + "\"state\":\"DKI Jakarta\","
            + "\"country\":\"Indonesia\""
            + "}"
            + "}]";

    @Test
    public void parsesExplicitSubmitSearchResultIntoCanonicalPlace() {
        AppResult<List<CanonicalPlaceSearchEngine.SearchHit>> result =
                LocationSearchService.parseResponse(SAMPLE_RESPONSE, -6.2, 106.8);

        assertEquals(AppResult.State.SUCCESS, result.getState());
        assertNotNull(result.getData());
        assertEquals(1, result.getData().size());
        CanonicalPlaceSearchEngine.SearchHit hit = result.getData().get(0);
        assertEquals("osm_node_987", hit.place.getPlaceId());
        assertEquals("Monumen Nasional", hit.place.getDisplayName());
        assertEquals("Situs", hit.place.getCategory());
        assertTrue(hit.place.getRegion().contains("Jakarta Pusat"));
        assertTrue(hit.place.getRegion().contains("DKI Jakarta"));
        assertTrue(hit.place.hasCoordinates());
        assertNotNull(hit.distanceMeters);
    }

    @Test
    public void buildsPoliteExplicitSearchUrl() {
        String url = LocationSearchService.buildRequestUrl("Monas Jakarta");
        assertTrue(url.startsWith(LocationSearchService.NOMINATIM_SEARCH_URL));
        assertTrue(url.contains("q=Monas+Jakarta"));
        assertTrue(url.contains("accept-language=id"));
        assertTrue(url.contains("addressdetails=1"));
    }

    @Test
    public void offlineTransportKeepsSearchRecoverable() {
        LocationSearchService service = new LocationSearchService(url -> {
            throw new IOException("offline");
        }, () -> 0L, 0L);

        AppResult<List<CanonicalPlaceSearchEngine.SearchHit>> result =
                service.search("Monas", null, null);
        assertEquals(AppResult.State.OFFLINE, result.getState());
    }

    @Test
    public void cachesSuccessfulQueryToAvoidDuplicateRequests() {
        AtomicInteger calls = new AtomicInteger();
        LocationSearchService service = new LocationSearchService(url -> {
            calls.incrementAndGet();
            return SAMPLE_RESPONSE;
        }, () -> 0L, 0L);

        assertEquals(AppResult.State.SUCCESS, service.search("Monas", null, null).getState());
        assertEquals(AppResult.State.SUCCESS, service.search("Monas", null, null).getState());
        assertEquals(1, calls.get());
    }
}
