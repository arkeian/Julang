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
 * Verifies the existing 16-entry cultural catalog maps cleanly onto canonical PlaceRef contracts.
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
            assertEquals(16, arr.size());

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
                        DataProvenance.VERIFIED_CATALOG,
                        null,
                        null,
                        null);
                assertTrue(ref.hasCoordinates());
            }
        }
    }
}
