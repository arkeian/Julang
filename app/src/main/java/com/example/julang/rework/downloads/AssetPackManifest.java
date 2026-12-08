package com.example.julang.rework.downloads;

import com.google.gson.Gson;
import com.google.gson.annotations.SerializedName;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;

/**
 * Versioned asset pack manifest containing SHA-256 integrity, license, and dependency fields ([3D015], [PER004]).
 */
public final class AssetPackManifest {
    private static final Gson GSON = new Gson();

    public static final class Catalog {
        @SerializedName("schemaVersion")
        public int schemaVersion;
        @SerializedName("packs")
        public List<AssetPackManifest> packs;

        public List<AssetPackManifest> safePacks() {
            return packs == null ? Collections.emptyList() : packs;
        }
    }

    @SerializedName("packId")
    public String packId;
    @SerializedName("assetId")
    public String assetId;
    @SerializedName("placeId")
    public String placeId;
    @SerializedName("title")
    public String title;
    @SerializedName("summary")
    public String summary;
    @SerializedName("version")
    public String version;
    @SerializedName("minAppVersionCode")
    public int minAppVersionCode;
    @SerializedName("sha256")
    public String sha256;
    @SerializedName("byteSize")
    public long byteSize;
    @SerializedName("license")
    public String license;
    @SerializedName("attribution")
    public String attribution;
    @SerializedName("updatedAtIso")
    public String updatedAtIso;
    @SerializedName("classification")
    public String classification;
    @SerializedName("downloadPath")
    public String downloadPath;
    @SerializedName("fileName")
    public String fileName;

    public static Catalog catalogFromStream(InputStream is) {
        Catalog c = GSON.fromJson(new InputStreamReader(is, StandardCharsets.UTF_8), Catalog.class);
        return c == null ? new Catalog() : c;
    }
}
