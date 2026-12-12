package com.example.julang.rework.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.example.julang.rework.core.contracts.ContractIds;
import com.example.julang.rework.core.contracts.DataProvenance;
import com.example.julang.rework.core.contracts.PlaceRef;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.Test;

import java.io.File;
import java.io.FileReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;

/**
 * Verifies the expanded catalog retains existing identities and explicit metadata gaps.
 */
public class ExistingCatalogIntegrityTest {

    @Test
    public void existingCulturePlacesCatalogMapsToValidCanonicalPlaceRefs() throws Exception {
        File catalog = new File("src/main/assets/culture_places.json");
        if (!catalog.isFile()) {
            catalog = new File("app/src/main/assets/culture_places.json");
        }
        assertTrue("culture_places.json must exist at " + catalog.getAbsolutePath(), catalog.isFile());

        try (FileReader reader = new FileReader(catalog, StandardCharsets.UTF_8)) {
            JsonArray arr = JsonParser.parseReader(reader).getAsJsonArray();
            assertEquals(32, arr.size());

            Set<String> seenIds = new HashSet<>();
            for (JsonElement el : arr) {
                JsonObject obj = el.getAsJsonObject();
                String id = obj.get("id").getAsString();
                assertTrue("Duplicate place id: " + id, seenIds.add(id));
                assertTrue("Canonical id invalid: " + id, ContractIds.isValidId(id));

                PlaceRef ref = new PlaceRef(
                        id,
                        "julang_catalog",
                        id,
                        obj.get("lat").getAsDouble(),
                        obj.get("lng").getAsDouble(),
                        obj.get("name").getAsString(),
                        obj.get("category").getAsString(),
                        obj.get("region").getAsString(),
                        DataProvenance.PROVIDER_CACHED,
                        null,
                        null,
                        obj.get("timezone").getAsString());
                assertTrue(ref.hasCoordinates());
                assertTrue(id + " outside Indonesian latitude bounds", ref.getLatitude() >= -12 && ref.getLatitude() <= 7);
                assertTrue(id + " outside Indonesian longitude bounds", ref.getLongitude() >= 94 && ref.getLongitude() <= 142);
                java.time.ZoneId.of(obj.get("timezone").getAsString());
                assertTrue(obj.has("prominence"));
                assertTrue(obj.get("prominence").getAsInt() >= 0 && obj.get("prominence").getAsInt() <= 100);
                org.junit.Assert.assertFalse("Unsupported static rating: " + id, obj.has("rating"));
                for (String field : new String[]{"description", "shortDescription", "region", "timezone",
                        "coordinateScope", "address", "visitorNotes", "openingHours", "admission",
                        "accessibility", "contact", "photoRights", "sourceCheckedAt", "informationStatus"}) {
                    assertTrue(id + " missing " + field, obj.has(field) && !obj.get(field).getAsString().trim().isEmpty());
                }
                assertEquals("curated_reference", obj.get("informationStatus").getAsString());
                assertEquals("2026-12-12", obj.get("sourceCheckedAt").getAsString());
                assertTrue(obj.getAsJsonArray("sourceUrls").size() > 0);
                for (JsonElement source : obj.getAsJsonArray("sourceUrls")) {
                    java.net.URI uri = java.net.URI.create(source.getAsString());
                    assertEquals("https", uri.getScheme());
                    String host = uri.getHost();
                    assertTrue("Non-primary source: " + source, host.endsWith(".go.id")
                            || host.equals("whc.unesco.org") || host.equals("www.indonesia.travel")
                            || host.equals("tourism.kratonjogja.id") || host.equals("siapmi.istiqlal.or.id")
                            || host.equals("ticket.borobudurpark.com") || host.equals("www.pelni.co.id"));
                }
            }
            assertTrue(seenIds.containsAll(java.util.Arrays.asList("borobudur", "prambanan", "keraton_yogyakarta",
                    "gunung_padang", "kampung_naga", "tana_toraja", "danau_toba", "rumah_gadang", "tirta_empul",
                    "wae_rebo", "banda_neira", "muaro_jambi", "istiqlal", "kota_lama_surabaya", "ampel", "trowulan")));
        }
    }
}
