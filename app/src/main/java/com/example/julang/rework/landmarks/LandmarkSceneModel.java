package com.example.julang.rework.landmarks;

import com.google.gson.Gson;
import com.google.gson.annotations.SerializedName;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;

/**
 * Typed scene manifest linking PlaceRef and AssetRef for prerendered landmark viewpoints ([3D008], [3D012]).
 */
public final class LandmarkSceneModel {
    private static final Gson GSON = new Gson();

    public static final class Hotspot {
        @SerializedName("id")
        public String id;
        @SerializedName("title")
        public String title;
        @SerializedName("x")
        public float xRatio;
        @SerializedName("y")
        public float yRatio;
        @SerializedName("note")
        public String note;
    }

    public static final class Viewpoint {
        @SerializedName("viewpointId")
        public String viewpointId;
        @SerializedName("title")
        public String title;
        @SerializedName("azimuthDeg")
        public float azimuthDeg;
        @SerializedName("fileName")
        public String fileName;
        @SerializedName("width")
        public int width;
        @SerializedName("height")
        public int height;
        @SerializedName("sha256")
        public String sha256;
        @SerializedName("bytes")
        public long bytes;
        @SerializedName("hotspots")
        public List<Hotspot> hotspots;

        public List<Hotspot> safeHotspots() {
            return hotspots == null ? Collections.emptyList() : hotspots;
        }
    }

    @SerializedName("schemaVersion")
    public int schemaVersion;
    @SerializedName("assetId")
    public String assetId;
    @SerializedName("placeId")
    public String placeId;
    @SerializedName("title")
    public String title;
    @SerializedName("subtitle")
    public String subtitle;
    @SerializedName("classification")
    public String classification;
    @SerializedName("coordinateSystem")
    public String coordinateSystem;
    @SerializedName("provenance")
    public String provenance;
    @SerializedName("viewpoints")
    public List<Viewpoint> viewpoints;

    public List<Viewpoint> safeViewpoints() {
        return viewpoints == null ? Collections.emptyList() : viewpoints;
    }

    public boolean isIllustrativeReconstruction() {
        return "ILLUSTRATIVE_3D_RECONSTRUCTION".equals(classification);
    }

    public static LandmarkSceneModel fromStream(InputStream is) {
        LandmarkSceneModel model = GSON.fromJson(new InputStreamReader(is, StandardCharsets.UTF_8), LandmarkSceneModel.class);
        if (model == null) throw new IllegalArgumentException("Missing scene");
        model.validate();
        return model;
    }

    public void validate() {
        if (schemaVersion != 1 || !validId(assetId) || !validId(placeId)
                || title == null || title.trim().isEmpty() || classification == null
                || safeViewpoints().isEmpty() || safeViewpoints().size() > 32) {
            throw new IllegalArgumentException("Invalid scene metadata");
        }
        HashSet<String> ids = new HashSet<>();
        for (Viewpoint v : safeViewpoints()) {
            if (v == null || !validId(v.viewpointId) || !ids.add(v.viewpointId)
                    || v.fileName == null || !v.fileName.matches("[A-Za-z0-9_-]+\\.(png|jpg|jpeg)")
                    || v.width <= 0 || v.height <= 0 || v.width > 4096 || v.height > 4096
                    || v.bytes <= 0 || v.bytes > 16L * 1024L * 1024L
                    || v.sha256 == null || !v.sha256.matches("[A-Fa-f0-9]{64}")
                    || !Float.isFinite(v.azimuthDeg) || v.title == null || v.title.trim().isEmpty()
                    || v.safeHotspots().size() > 64) {
                throw new IllegalArgumentException("Invalid viewpoint");
            }
            HashSet<String> hotspotIds = new HashSet<>();
            for (Hotspot h : v.safeHotspots()) {
                if (h == null || !validId(h.id) || !hotspotIds.add(h.id)
                        || !Float.isFinite(h.xRatio) || h.xRatio < 0 || h.xRatio > 1
                        || !Float.isFinite(h.yRatio) || h.yRatio < 0 || h.yRatio > 1
                        || h.title == null || h.title.trim().isEmpty() || h.note == null) {
                    throw new IllegalArgumentException("Invalid hotspot");
                }
            }
        }
    }

    private static boolean validId(String id) {
        return id != null && id.matches("[A-Za-z0-9_-]{1,80}");
    }
}
