package com.example.julang.rework.map;

import com.example.julang.rework.core.contracts.AppResult;
import com.example.julang.rework.core.contracts.AssetRef;
import com.example.julang.rework.core.contracts.PlaceRef;

import java.util.List;

/**
 * Coordinates 2D/tilted vector map mode vs W08 prerendered landmark experiences ([MAP002], [MAP022]).
 * Never assumes a continuous real-time 3D world when W08 packs are absent.
 */
public final class LandmarkModeCoordinator {

    public enum ViewMode {
        MAP_2D_TILT,
        PRERENDERED_LANDMARK
    }

    public interface AssetPackLookup {
        AssetRef findForPlace(String placeId);
    }

    public static final class ModeResolution {
        public final ViewMode activeMode;
        public final AssetRef landmarkAsset;
        public final String summaryIndonesian;

        public ModeResolution(ViewMode activeMode, AssetRef landmarkAsset, String summaryIndonesian) {
            this.activeMode = activeMode;
            this.landmarkAsset = landmarkAsset;
            this.summaryIndonesian = summaryIndonesian;
        }
    }

    private final AssetPackLookup lookup;

    public LandmarkModeCoordinator(AssetPackLookup lookup) {
        this.lookup = lookup;
    }

    public static LandmarkModeCoordinator fromAssetList(List<AssetRef> assets) {
        return new LandmarkModeCoordinator(placeId -> {
            if (assets == null || placeId == null) {
                return null;
            }
            for (AssetRef asset : assets) {
                if (placeId.equals(asset.getPlaceId())
                        && asset.getSceneType() != AssetRef.SceneType.MODEL_PACK) {
                    return asset;
                }
            }
            return null;
        });
    }

    public AppResult<ModeResolution> selectMode(ViewMode requestedMode, PlaceRef place) {
        if (requestedMode == null || requestedMode == ViewMode.MAP_2D_TILT) {
            return AppResult.success(new ModeResolution(
                    ViewMode.MAP_2D_TILT,
                    null,
                    "Tampilan peta 2D / miring OpenFreeMap aktif."));
        }
        if (place == null) {
            return AppResult.empty(
                    "Pilih destinasi terlebih dahulu untuk memeriksa ketersediaan adegan 3D prarender.");
        }
        AssetRef asset = lookup == null ? null : lookup.findForPlace(place.getPlaceId());
        if (asset == null) {
            return AppResult.empty(
                    "Adegan landmark 3D prarender belum tersedia untuk " + place.getDisplayName()
                            + ". Peta tetap menggunakan mode 2D/miring.");
        }
        return AppResult.success(new ModeResolution(
                ViewMode.PRERENDERED_LANDMARK,
                asset,
                "Adegan landmark 3D prarender tersedia (" + asset.getSceneType().name() + ", versi "
                        + asset.getVersion() + ")."));
    }
}
