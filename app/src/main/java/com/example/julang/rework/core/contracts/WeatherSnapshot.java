package com.example.julang.rework.core.contracts;

import java.util.Objects;

/**
 * Weather snapshot distinguishing observations, forecasts, and official warnings with explicit staleness.
 */
public final class WeatherSnapshot {

    public enum Kind {
        OBSERVATION,
        FORECAST,
        WARNING
    }

    public static final long DEFAULT_MAX_FRESH_MS = 30L * 60L * 1000L;

    private final String sourceProvider;
    private final Kind kind;
    private final String areaLabel;
    private final Double latitude;
    private final Double longitude;
    private final long observedOrIssuedAtEpochMs;
    private final String ianaTimezone;
    private final Double temperatureCelsius;
    private final Integer weatherCode;
    private final Integer rainProbabilityPercent;
    private final String warningSourceUrl;
    private final long maxFreshAgeMs;

    public WeatherSnapshot(
            String sourceProvider,
            Kind kind,
            String areaLabel,
            Double latitude,
            Double longitude,
            long observedOrIssuedAtEpochMs,
            String ianaTimezone,
            Double temperatureCelsius,
            Integer weatherCode,
            Integer rainProbabilityPercent,
            String warningSourceUrl,
            long maxFreshAgeMs) {
        this.sourceProvider = ContractIds.requireNonBlank("sourceProvider", sourceProvider);
        this.kind = Objects.requireNonNull(kind, "kind");
        this.areaLabel = ContractIds.requireNonBlank("areaLabel", areaLabel);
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
        this.observedOrIssuedAtEpochMs = observedOrIssuedAtEpochMs;
        this.ianaTimezone = ContractIds.requireNonBlank("ianaTimezone", ianaTimezone);
        this.temperatureCelsius = temperatureCelsius;
        this.weatherCode = weatherCode;
        if (rainProbabilityPercent != null && (rainProbabilityPercent < 0 || rainProbabilityPercent > 100)) {
            throw new IllegalArgumentException("rainProbabilityPercent out of [0, 100]");
        }
        this.rainProbabilityPercent = rainProbabilityPercent;
        this.warningSourceUrl = warningSourceUrl == null || warningSourceUrl.trim().isEmpty()
                ? null : ContractIds.requireSafeUri("warningSourceUrl", warningSourceUrl);
        this.maxFreshAgeMs = maxFreshAgeMs > 0 ? maxFreshAgeMs : DEFAULT_MAX_FRESH_MS;
    }

    public String getSourceProvider() { return sourceProvider; }
    public Kind getKind() { return kind; }
    public String getAreaLabel() { return areaLabel; }
    public Double getLatitude() { return latitude; }
    public Double getLongitude() { return longitude; }
    public long getObservedOrIssuedAtEpochMs() { return observedOrIssuedAtEpochMs; }
    public String getIanaTimezone() { return ianaTimezone; }
    public Double getTemperatureCelsius() { return temperatureCelsius; }
    public Integer getWeatherCode() { return weatherCode; }
    public Integer getRainProbabilityPercent() { return rainProbabilityPercent; }
    public String getWarningSourceUrl() { return warningSourceUrl; }
    public long getMaxFreshAgeMs() { return maxFreshAgeMs; }

    public boolean isStaleAt(long nowEpochMs) {
        return nowEpochMs - observedOrIssuedAtEpochMs > maxFreshAgeMs;
    }
}
