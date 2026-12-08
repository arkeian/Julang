package com.example.julang.rework.core.contracts;

import java.util.Objects;

/**
 * Canonical place reference shared across map, directory, reviews, forum, weather, AI, and 3D.
 */
public final class PlaceRef {

    private final String placeId;
    private final String sourceNamespace;
    private final String sourceProviderId;
    private final Double latitude;
    private final Double longitude;
    private final String displayName;
    private final String category;
    private final String region;
    private final DataProvenance provenance;
    private final Long updatedAtEpochMs;
    private final Long verifiedAtEpochMs;
    private final String ianaTimezone;

    public PlaceRef(
            String placeId,
            String sourceNamespace,
            String sourceProviderId,
            Double latitude,
            Double longitude,
            String displayName,
            String category,
            String region,
            DataProvenance provenance,
            Long updatedAtEpochMs,
            Long verifiedAtEpochMs,
            String ianaTimezone) {
        this.placeId = ContractIds.requireValidId("placeId", placeId);
        this.sourceNamespace = ContractIds.requireNonBlank("sourceNamespace", sourceNamespace);
        this.sourceProviderId = ContractIds.requireNonBlank("sourceProviderId", sourceProviderId);
        if ((latitude == null) != (longitude == null)) {
            throw new IllegalArgumentException("latitude and longitude must both be present or both null");
        }
        if (latitude != null) {
            if (Double.isNaN(latitude) || latitude < -90.0 || latitude > 90.0) {
                throw new IllegalArgumentException("latitude out of [-90, 90]");
            }
            if (Double.isNaN(longitude) || longitude < -180.0 || longitude > 180.0) {
                throw new IllegalArgumentException("longitude out of [-180, 180]");
            }
        }
        this.latitude = latitude;
        this.longitude = longitude;
        this.displayName = ContractIds.requireNonBlank("displayName", displayName);
        this.category = ContractIds.requireNonBlank("category", category);
        this.region = region == null || region.trim().isEmpty() ? null : region.trim();
        this.provenance = Objects.requireNonNull(provenance, "provenance");
        this.updatedAtEpochMs = updatedAtEpochMs;
        this.verifiedAtEpochMs = verifiedAtEpochMs;
        this.ianaTimezone = ianaTimezone == null || ianaTimezone.trim().isEmpty()
                ? null : ianaTimezone.trim();
    }

    public String getPlaceId() { return placeId; }
    public String getSourceNamespace() { return sourceNamespace; }
    public String getSourceProviderId() { return sourceProviderId; }
    public Double getLatitude() { return latitude; }
    public Double getLongitude() { return longitude; }
    public boolean hasCoordinates() { return latitude != null && longitude != null; }
    public String getDisplayName() { return displayName; }
    public String getCategory() { return category; }
    public String getRegion() { return region; }
    public DataProvenance getProvenance() { return provenance; }
    public Long getUpdatedAtEpochMs() { return updatedAtEpochMs; }
    public Long getVerifiedAtEpochMs() { return verifiedAtEpochMs; }
    public String getIanaTimezone() { return ianaTimezone; }
}
