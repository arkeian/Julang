package com.example.julang.rework.core.contracts;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Downloadable prerendered 3D landmark scene or AI model pack contract.
 */
public final class AssetRef {

    public enum SceneType {
        PANORAMA_360,
        LINKED_VIEWPOINTS,
        BAKED_MESH,
        MODEL_PACK
    }

    private final String assetId;
    private final String placeId;
    private final SceneType sceneType;
    private final String version;
    private final String uriOrLocalPath;
    private final long byteLength;
    private final String sha256;
    private final String license;
    private final List<String> capabilities;
    private final long updatedAtEpochMs;

    public AssetRef(
            String assetId,
            String placeId,
            SceneType sceneType,
            String version,
            String uriOrLocalPath,
            long byteLength,
            String sha256,
            String license,
            List<String> capabilities,
            long updatedAtEpochMs) {
        this.assetId = ContractIds.requireValidId("assetId", assetId);
        this.placeId = ContractIds.requireValidId("placeId", placeId);
        this.sceneType = Objects.requireNonNull(sceneType, "sceneType");
        this.version = ContractIds.requireNonBlank("version", version);
        this.uriOrLocalPath = ContractIds.requireSafeUri("uriOrLocalPath", uriOrLocalPath);
        if (byteLength <= 0) {
            throw new IllegalArgumentException("byteLength must be > 0");
        }
        this.byteLength = byteLength;
        this.sha256 = ContractIds.requireValidSha256("sha256", sha256);
        this.license = ContractIds.requireNonBlank("license", license);
        this.capabilities = capabilities == null
                ? Collections.emptyList()
                : Collections.unmodifiableList(new ArrayList<>(capabilities));
        this.updatedAtEpochMs = updatedAtEpochMs;
    }

    public String getAssetId() { return assetId; }
    public String getPlaceId() { return placeId; }
    public SceneType getSceneType() { return sceneType; }
    public String getVersion() { return version; }
    public String getUriOrLocalPath() { return uriOrLocalPath; }
    public long getByteLength() { return byteLength; }
    public String getSha256() { return sha256; }
    public String getLicense() { return license; }
    public List<String> getCapabilities() { return capabilities; }
    public long getUpdatedAtEpochMs() { return updatedAtEpochMs; }
}
