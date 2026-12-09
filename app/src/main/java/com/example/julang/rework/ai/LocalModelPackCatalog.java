package com.example.julang.rework.ai;

import com.example.julang.rework.core.contracts.AssetRef;
import com.example.julang.rework.downloads.AssetPackManifest;
import com.google.gson.Gson;
import com.google.gson.annotations.SerializedName;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Loads versioned optional local LLM AssetRefs + W08 download manifests from
 * {@code rework/ai/model_packs_v1.json} without duplicating the W08 downloader ([AI012], [W07-W08]).
 */
public final class LocalModelPackCatalog {
    private static final Gson GSON = new Gson();

    public static final class ModelEntry {
        @SerializedName("packId") public String packId;
        @SerializedName("assetId") public String assetId;
        @SerializedName("title") public String title;
        @SerializedName("runtime") public String runtime;
        @SerializedName("quantization") public String quantization;
        @SerializedName("minRamMb") public int minRamMb;
        @SerializedName("version") public String version;
        @SerializedName("minAppVersionCode") public int minAppVersionCode;
        @SerializedName("sha256") public String sha256;
        @SerializedName("byteSize") public long byteSize;
        @SerializedName("license") public String license;
        @SerializedName("downloadPath") public String downloadPath;
        @SerializedName("fileName") public String fileName;
        @SerializedName("updatedAtEpochMs") public long updatedAtEpochMs;
        @SerializedName("capabilities") public List<String> capabilities;

        public AssetRef toAssetRef() {
            String safeUri = "asset://rework/ai/" + (fileName == null ? packId + ".zip" : fileName);
            return new AssetRef(
                    assetId,
                    "global_assistant",
                    AssetRef.SceneType.MODEL_PACK,
                    version,
                    safeUri,
                    byteSize,
                    sha256,
                    license,
                    capabilities,
                    updatedAtEpochMs
            );
        }

        public AssetPackManifest toW08Manifest() {
            AssetPackManifest m = new AssetPackManifest();
            m.packId = packId;
            m.assetId = assetId;
            m.placeId = "global_assistant";
            m.title = title;
            m.summary = runtime + " · " + quantization;
            m.version = version;
            m.minAppVersionCode = Math.max(1, minAppVersionCode);
            m.sha256 = sha256;
            m.byteSize = byteSize;
            m.license = license;
            m.attribution = "Julang On-Device Runtime Evaluation";
            m.updatedAtIso = "2026-12-09T00:00:00Z";
            m.classification = "ILLUSTRATIVE_3D_RECONSTRUCTION";
            m.downloadPath = downloadPath;
            m.fileName = fileName;
            return m;
        }
    }

    public static final class Catalog {
        @SerializedName("schemaVersion") public int schemaVersion;
        @SerializedName("models") public List<ModelEntry> models;

        public List<ModelEntry> safeModels() {
            return models == null ? Collections.emptyList() : Collections.unmodifiableList(new ArrayList<>(models));
        }
    }

    private LocalModelPackCatalog() {}

    public static Catalog fromStream(InputStream is) {
        Catalog c = GSON.fromJson(new InputStreamReader(is, StandardCharsets.UTF_8), Catalog.class);
        return c == null ? new Catalog() : c;
    }
}
