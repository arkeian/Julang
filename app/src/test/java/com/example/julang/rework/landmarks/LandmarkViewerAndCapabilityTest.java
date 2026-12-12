package com.example.julang.rework.landmarks;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import java.io.FileInputStream;
import java.util.HashSet;
import java.util.Set;

/**
 * JVM unit tests for W08 landmark catalog schema, illustrative classification, and device capability gating.
 */
public class LandmarkViewerAndCapabilityTest {

    private static File resolveAsset(String relativeFromModule) {
        File direct = new File(relativeFromModule);
        if (direct.isFile()) {
            return direct;
        }
        File fromRoot = new File("app", relativeFromModule);
        if (fromRoot.isFile()) {
            return fromRoot;
        }
        throw new IllegalStateException("Missing asset fixture: " + relativeFromModule);
    }

    @Test
    public void borobudurCatalogParsesFourCardinalViewsAndEightHotspots() throws Exception {
        File catalogFile = resolveAsset("src/main/assets/rework/landmarks/landmark_catalog_v1.json");
        LandmarkSceneModel model;
        try (FileInputStream fis = new FileInputStream(catalogFile)) {
            model = LandmarkSceneModel.fromStream(fis);
        }

        assertNotNull(model);
        assertEquals("asset_borobudur_3d_v1", model.assetId);
        assertEquals("borobudur", model.placeId);
        assertTrue(model.isIllustrativeReconstruction());
        assertEquals(4, model.safeViewpoints().size());

        int totalHotspots = 0;
        Set<String> viewpointIds = new HashSet<>();
        for (LandmarkSceneModel.Viewpoint vp : model.safeViewpoints()) {
            viewpointIds.add(vp.viewpointId);
            assertEquals(960, vp.width);
            assertEquals(540, vp.height);
            assertTrue(vp.bytes > 0);
            assertNotNull(vp.sha256);
            assertEquals(64, vp.sha256.length());
            totalHotspots += vp.safeHotspots().size();
            for (LandmarkSceneModel.Hotspot spot : vp.safeHotspots()) {
                assertTrue(spot.xRatio >= 0f && spot.xRatio <= 1f);
                assertTrue(spot.yRatio >= 0f && spot.yRatio <= 1f);
                assertFalse(spot.title.trim().isEmpty());
                assertFalse(spot.note.trim().isEmpty());
            }
        }
        assertEquals(4, viewpointIds.size());
        assertEquals(8, totalHotspots);
    }

    @Test
    public void rejectsTraversalDimensionsAndInvalidHotspots() throws Exception {
        LandmarkSceneModel model;
        try (FileInputStream in = new FileInputStream(resolveAsset(
                "src/main/assets/rework/landmarks/landmark_catalog_v1.json"))) {
            model = LandmarkSceneModel.fromStream(in);
        }
        LandmarkSceneModel.Viewpoint view = model.viewpoints.get(0);
        String name = view.fileName;
        view.fileName = "../private.png";
        assertInvalid(model);
        view.fileName = name;
        int width = view.width;
        view.width = 100000;
        assertInvalid(model);
        view.width = width;
        view.hotspots.get(0).xRatio = Float.NaN;
        assertInvalid(model);
    }

    private static void assertInvalid(LandmarkSceneModel model) {
        try {
            model.validate();
            org.junit.Assert.fail("Invalid scene accepted");
        } catch (IllegalArgumentException expected) {
            // Rejected at the scene trust boundary.
        }
    }

    @Test
    public void capabilityCheckerDowngradesLowHeapAndMissingPackSafely() {
        assertEquals(
                LandmarkCapabilityChecker.Tier.FALLBACK_2D,
                LandmarkCapabilityChecker.evaluate(256L * 1024L * 1024L, false, false)
        );
        assertEquals(
                LandmarkCapabilityChecker.Tier.FALLBACK_2D,
                LandmarkCapabilityChecker.evaluate(48L * 1024L * 1024L, false, true)
        );
        assertEquals(
                LandmarkCapabilityChecker.Tier.COMPACT_HALF_RES,
                LandmarkCapabilityChecker.evaluate(96L * 1024L * 1024L, false, true)
        );
        assertEquals(
                LandmarkCapabilityChecker.Tier.COMPACT_HALF_RES,
                LandmarkCapabilityChecker.evaluate(256L * 1024L * 1024L, true, true)
        );
        LandmarkCapabilityChecker.Tier standard =
                LandmarkCapabilityChecker.evaluate(256L * 1024L * 1024L, false, true);
        assertEquals(LandmarkCapabilityChecker.Tier.STANDARD_960P, standard);
        assertEquals(1, standard.inSampleSize);
        assertTrue(standard.supports3dStage);
    }
}
