package com.example.julang.rework.map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.julang.rework.core.contracts.AppResult;
import com.example.julang.rework.core.contracts.AssetRef;
import com.example.julang.rework.core.contracts.DataProvenance;
import com.example.julang.rework.core.contracts.DesignTokenContract;
import com.example.julang.rework.core.contracts.PlaceRef;
import com.example.julang.rework.core.contracts.PreferencesContract;
import com.example.julang.rework.core.fixtures.SyntheticFixtures;

import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class MapStyleAndSearchTest {

    private static File repoRoot() throws Exception {
        File dir = new File(".").getCanonicalFile();
        while (dir != null) {
            if (new File(dir, "app/src/main/assets/culture_places.json").isFile()) {
                return dir;
            }
            dir = dir.getParentFile();
        }
        return new File(".").getCanonicalFile();
    }

    @Test
    public void mapStyleResolverHandlesThemesContrastSimplifiedAndAttribution() {
        PreferencesContract.PreferencesSnapshot base = PreferencesContract.PreferencesSnapshot.defaults();
        MapStyleSpec light = MapStyleResolver.resolve(base, false);
        assertEquals(DesignTokenContract.ThemeVariant.LIGHT, light.themeVariant);
        assertEquals(MapStyleResolver.OPENFREEMAP_STYLE_LIGHT, light.styleUrl);
        assertFalse(light.darkMap);
        assertFalse(light.attributionRemovable);
        assertTrue(MapStyleResolver.isAttributionCompliant(light.mandatoryAttribution, false));
        assertFalse(MapStyleResolver.isAttributionCompliant(light.mandatoryAttribution, true));
        assertFalse(MapStyleResolver.isAttributionCompliant("Custom Map", false));

        PreferencesContract.PreferencesSnapshot darkSimplified = new PreferencesContract.PreferencesSnapshot(
                1,
                PreferencesContract.ThemeMode.DARK,
                PreferencesContract.OverrideState.USER_OVERRIDE,
                true, 100, PreferencesContract.OverrideState.SYSTEM_DEFAULT,
                false, false, PreferencesContract.Handedness.RIGHT,
                false, PreferencesContract.OverrideState.SYSTEM_DEFAULT,
                true, true, true, true, true,
                PreferencesContract.RouteAudioMode.ESSENTIAL_ALERTS,
                true, PreferencesContract.Density.COMFORTABLE, true, false);
        MapStyleSpec hcDark = MapStyleResolver.resolve(darkSimplified, false);
        assertEquals(DesignTokenContract.ThemeVariant.HIGH_CONTRAST_DARK, hcDark.themeVariant);
        assertEquals(MapStyleResolver.OPENFREEMAP_STYLE_DARK, hcDark.styleUrl);
        assertTrue(hcDark.darkMap);
        assertTrue(hcDark.highContrast);
        assertTrue(hcDark.simplifiedClutter);
    }

    @Test
    public void legacyAdapterMapsBaselineCatalogWithoutDuplicateDirectory() throws Exception {
        File catalogFile = new File(repoRoot(), "app/src/main/assets/culture_places.json");
        String json = Files.readString(catalogFile.toPath(), StandardCharsets.UTF_8);
        LegacyCulturePlaceAdapter adapter = LegacyCulturePlaceAdapter.fromCultureJson(json);
        List<PlaceRef> places = adapter.listAll();
        assertEquals(16, places.size());
        PlaceRef prambanan = adapter.findById("prambanan");
        assertNotNull(prambanan);
        assertTrue(prambanan.hasCoordinates());
        assertEquals("Asia/Jakarta", prambanan.getIanaTimezone());
    }

    @Test
    public void searchEngineNormalizesDisambiguatesSortsAndBoundsRecentHistory() {
        PlaceRef dupA = new PlaceRef("masjid_agung_solo", "ns", "1", -7.5755, 110.8243,
                "Masjid Agung", "Masjid", "Surakarta, Jawa Tengah",
                DataProvenance.FIXTURE, null, null, "Asia/Jakarta");
        PlaceRef dupB = new PlaceRef("masjid_agung_demak", "ns", "2", -6.8948, 110.6373,
                "Masjid Agung", "Masjid", "Demak, Jawa Tengah",
                DataProvenance.FIXTURE, null, null, "Asia/Jakarta");
        PlaceRef prambanan = SyntheticFixtures.prambananPlace();
        PlaceRef missingCoords = SyntheticFixtures.placeWithMissingCoords();

        PlaceCatalogSource source = () -> Arrays.asList(dupB, missingCoords, dupA, prambanan);
        CanonicalPlaceSearchEngine engine = new CanonicalPlaceSearchEngine(source, 3);

        // Duplicate name disambiguation + distance sorting from Solo
        AppResult<CanonicalPlaceSearchEngine.SearchOutcome> res =
                engine.search("  Masjid   AGUNG! ", "Semua", -7.5755, 110.8243);
        assertEquals(AppResult.State.SUCCESS, res.getState());
        List<CanonicalPlaceSearchEngine.SearchHit> hits = res.getData().hits;
        assertEquals(2, hits.size());
        assertEquals("masjid_agung_solo", hits.get(0).place.getPlaceId());
        assertTrue(hits.get(0).displayTitle.contains("Surakarta"));
        assertTrue(hits.get(1).displayTitle.contains("Demak"));

        // Missing-coordinate safety when listing all places sorted by user distance
        AppResult<CanonicalPlaceSearchEngine.SearchOutcome> allSorted =
                engine.search("", null, -7.7520, 110.4915);
        assertEquals(AppResult.State.SUCCESS, allSorted.getState());
        List<CanonicalPlaceSearchEngine.SearchHit> allHits = allSorted.getData().hits;
        assertEquals(4, allHits.size());
        assertEquals("prambanan", allHits.get(0).place.getPlaceId());
        assertNull(allHits.get(3).distanceMeters);
        assertEquals("Koordinat belum tersedia", allHits.get(3).distanceLabel);

        // Empty state
        AppResult<CanonicalPlaceSearchEngine.SearchOutcome> empty =
                engine.search("tidak_ada_tempat_xyz", "Candi", null, null);
        assertEquals(AppResult.State.EMPTY, empty.getState());

        // Bounded recent queries (cap = 3)
        engine.recordRecentQuery("borobudur");
        engine.recordRecentQuery("trowulan");
        engine.recordRecentQuery("prambanan");
        List<String> recent = engine.getRecentQueries();
        assertEquals(3, recent.size());
        assertEquals("prambanan", recent.get(0));
    }

    @Test
    public void mapBaseModesExposeStableKeysAndRasterTiles() {
        assertFalse(MapBaseMode.STANDARD.isRasterBase());
        assertNull(MapBaseMode.STANDARD.tileUrlTemplate);
        assertTrue(MapBaseMode.TERRAIN.isRasterBase());
        assertTrue(MapBaseMode.TERRAIN.tileUrlTemplate.contains("terrain-light"));
        assertTrue(MapBaseMode.SATELLITE_HYBRID.isRasterBase());
        assertTrue(MapBaseMode.SATELLITE_HYBRID.tileUrlTemplate.contains("World_Imagery"));
        assertTrue(MapBaseMode.SATELLITE_HYBRID.maxTileZoom() >= 18);
        assertEquals(MapBaseMode.SATELLITE_HYBRID,
                MapBaseMode.fromKey("satellite_hybrid"));
        assertEquals(MapBaseMode.STANDARD, MapBaseMode.fromKey("unknown"));
    }

    @Test
    public void landmarkModeCoordinatorReturnsEmptyFallbackWhenPackAbsent() {
        PlaceRef prambanan = SyntheticFixtures.prambananPlace();
        LandmarkModeCoordinator noPackCoordinator =
                LandmarkModeCoordinator.fromAssetList(Collections.emptyList());

        AppResult<LandmarkModeCoordinator.ModeResolution> map2d =
                noPackCoordinator.selectMode(LandmarkModeCoordinator.ViewMode.MAP_2D_TILT, prambanan);
        assertEquals(AppResult.State.SUCCESS, map2d.getState());
        assertEquals(LandmarkModeCoordinator.ViewMode.MAP_2D_TILT, map2d.getData().activeMode);

        AppResult<LandmarkModeCoordinator.ModeResolution> missing3d =
                noPackCoordinator.selectMode(LandmarkModeCoordinator.ViewMode.PRERENDERED_LANDMARK, prambanan);
        assertEquals(AppResult.State.EMPTY, missing3d.getState());
        assertTrue(missing3d.getUserRecoveryMessage().contains("2D"));

        AssetRef pack = SyntheticFixtures.sampleLandmarkPack(prambanan);
        LandmarkModeCoordinator withPack =
                LandmarkModeCoordinator.fromAssetList(Collections.singletonList(pack));
        AppResult<LandmarkModeCoordinator.ModeResolution> ready3d =
                withPack.selectMode(LandmarkModeCoordinator.ViewMode.PRERENDERED_LANDMARK, prambanan);
        assertEquals(AppResult.State.SUCCESS, ready3d.getState());
        assertEquals(LandmarkModeCoordinator.ViewMode.PRERENDERED_LANDMARK, ready3d.getData().activeMode);
        assertNotNull(ready3d.getData().landmarkAsset);
    }
}
