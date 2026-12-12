package com.example.julang.rework.places;

import com.example.julang.rework.core.contracts.*;
import com.example.julang.rework.shell.*;
import org.junit.Test;
import java.nio.file.*;
import java.util.*;
import static org.junit.Assert.*;

public class CanonicalPlaceRepositoryTest {
    private CanonicalPlaceRepository catalog() throws Exception {
        Path p = Paths.get("app/src/main/assets/culture_places.json");
        if (!Files.exists(p)) p = Paths.get("src/main/assets/culture_places.json");
        return CanonicalPlaceRepository.fromLegacyJson(Files.readString(p));
    }
    @Test public void preservesAllIdsAndExcludesUnsupportedFacts() throws Exception {
        CanonicalPlaceRepository r = catalog();
        assertEquals(32, r.listAll().size());
        for (PlaceRef p : r.listAll()) {
            assertSame(p, r.findById(p.getPlaceId()));
            assertSame(p, r.findByProvider("julang_catalog", p.getSourceProviderId()));
            assertNull(p.getVerifiedAtEpochMs());
            assertNotNull(p.getIanaTimezone());
            assertNotNull(r.detail(p.getPlaceId()).openingHours);
            assertEquals(DataProvenance.PROVIDER_CACHED, p.getProvenance());
            assertFalse(r.detail(p.getPlaceId()).sourceUrls.isEmpty());
            assertFalse(r.detail(p.getPlaceId()).mediaReuseApproved);
            for (ReworkTab tab : ReworkTab.values()) {
                assertEquals(p.getPlaceId(), ReworkDeepLink.parse(
                    ReworkDeepLink.toPlace(tab, p.getPlaceId()).toUriString()).getPlaceId());
            }
        }
        assertEquals("Asia/Makassar", r.findById("museum_lambung_mangkurat").getIanaTimezone());
        assertEquals("Asia/Jayapura", r.findById("museum_loka_budaya").getIanaTimezone());
        assertThrows(UnsupportedOperationException.class, () -> r.detail("borobudur").sourceUrls.clear());
    }
    @Test public void searchesAndCombinesCategoryWithoutInventingEntries() throws Exception {
        CanonicalPlaceRepository r = catalog();
        assertEquals(1, r.search("BOROBUDUR", "Candi").size());
        assertTrue(r.search("Borobudur", "Kuliner").isEmpty());
        assertTrue(r.search("", "Acara").isEmpty());
        assertNull(r.findById("unknown_place"));
        assertThrows(UnsupportedOperationException.class, () -> r.listAll().clear());
    }
    @Test public void rejectsBadIdsAndDuplicateProviderMapping() {
        String p = "{\"id\":\"valid_id\",\"name\":\"Tempat\"}";
        assertThrows(IllegalArgumentException.class, () -> CanonicalPlaceRepository.fromLegacyJson("["+p+","+p+"]"));
        assertThrows(IllegalArgumentException.class, () -> CanonicalPlaceRepository.fromLegacyJson("[{\"id\":\"../bad\",\"name\":\"X\"}]"));
        assertThrows(IllegalArgumentException.class, () -> CanonicalPlaceRepository.fromLegacyJson("{}"));
        assertEquals(0, CanonicalPlaceRepository.fromLegacyJson("[]").listAll().size());
    }
    @Test public void missingCoordinatesAreUnknownAndNamesNeverMerge() {
        CanonicalPlaceRepository r = CanonicalPlaceRepository.fromLegacyJson(
            "[{\"id\":\"place_a\",\"name\":\"Sama\",\"lat\":0,\"lng\":0},"+
            "{\"id\":\"place_b\",\"name\":\"Sama\",\"lat\":999,\"lng\":100}]");
        assertEquals(2, r.listAll().size());
        for (PlaceRef p : r.listAll()) assertFalse(p.hasCoordinates());
    }
    @Test public void consumerExamplesUseExistingCanonicalIds() throws Exception {
        Path path=Paths.get("fixtures/places/consumer_refs.json");
        if(!Files.exists(path))path=Paths.get("../fixtures/places/consumer_refs.json");
        com.google.gson.JsonArray rows=com.google.gson.JsonParser.parseString(Files.readString(path)).getAsJsonObject().getAsJsonArray("references");
        for(com.google.gson.JsonElement el:rows){
            String id=el.getAsJsonObject().get("placeId").getAsString();assertNotNull(catalog().findById(id));
            assertEquals(id,ReworkDeepLink.parse(el.getAsJsonObject().get("uri").getAsString()).getPlaceId());
        }
    }
}
