package com.example.julang.rework.landmarks;

import com.google.gson.Gson;
import com.google.gson.annotations.SerializedName;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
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
        return GSON.fromJson(new InputStreamReader(is, StandardCharsets.UTF_8), LandmarkSceneModel.class);
    }
}
