package com.example.julang.rework.map;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * JVM tests for baked-in Nusantara 3D architectural extrusions GeoJSON generation.
 */
public class Nusantara3dLandmarksLayerTest {

    @Test
    public void supportsAllFiveIconicCulturalLandmarks() {
        assertTrue(Nusantara3dLandmarksLayer.has3dModel("borobudur"));
        assertTrue(Nusantara3dLandmarksLayer.has3dModel("prambanan"));
        assertTrue(Nusantara3dLandmarksLayer.has3dModel("keraton_yogyakarta"));
        assertTrue(Nusantara3dLandmarksLayer.has3dModel("gunung_padang"));
        assertTrue(Nusantara3dLandmarksLayer.has3dModel("istiqlal"));
        assertFalse(Nusantara3dLandmarksLayer.has3dModel("danau_toba"));
        assertFalse(Nusantara3dLandmarksLayer.has3dModel(null));
    }

    @Test
    public void generatedGeoJsonContainsValidClosedExtrudedPolygons() {
        String raw = Nusantara3dLandmarksLayer.buildGeoJsonFeatureCollection();
        JsonObject root = JsonParser.parseString(raw).getAsJsonObject();
        assertEquals("FeatureCollection", root.get("type").getAsString());

        JsonArray features = root.getAsJsonArray("features");
        assertTrue("Expected multi-tier features across 5 landmarks", features.size() >= 25);

        Set<String> foundLandmarks = new HashSet<>();
        for (JsonElement el : features) {
            JsonObject feat = el.getAsJsonObject();
            JsonObject props = feat.getAsJsonObject("properties");
            String id = props.get("landmark_id").getAsString();
            foundLandmarks.add(id);

            double base = props.get("base_height").getAsDouble();
            double height = props.get("height").getAsDouble();
            assertTrue("height must exceed base_height for " + id, height > base);
            assertTrue(props.get("color").getAsString().startsWith("#"));

            JsonArray ring = feat.getAsJsonObject("geometry")
                    .getAsJsonArray("coordinates").get(0).getAsJsonArray();
            assertTrue(ring.size() >= 5);
            JsonArray firstPt = ring.get(0).getAsJsonArray();
            JsonArray lastPt = ring.get(ring.size() - 1).getAsJsonArray();
            assertEquals(firstPt.get(0).getAsDouble(), lastPt.get(0).getAsDouble(), 1e-6);
            assertEquals(firstPt.get(1).getAsDouble(), lastPt.get(1).getAsDouble(), 1e-6);
        }

        assertEquals(5, foundLandmarks.size());
        assertTrue(foundLandmarks.contains("borobudur"));
        assertTrue(foundLandmarks.contains("prambanan"));
        assertTrue(foundLandmarks.contains("keraton_yogyakarta"));
        assertTrue(foundLandmarks.contains("gunung_padang"));
        assertTrue(foundLandmarks.contains("istiqlal"));
    }
}
