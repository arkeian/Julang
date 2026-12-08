package com.example.julang.rework.weather;

import com.example.julang.rework.core.contracts.AppResult;
import com.example.julang.rework.core.contracts.DataProvenance;
import com.example.julang.rework.core.contracts.WeatherSnapshot;

import java.io.IOException;
import java.util.Objects;
import java.util.function.LongSupplier;

/**
 * Coordinates coordinate privacy minimization, Open-Meteo fetch, optional BMKG warning seam,
 * deterministic cache freshness, and stale/offline degradation ([WTH001]–[WTH010], [WTH013]).
 */
public final class WeatherServiceCoordinator {

    public interface WeatherTransport {
        String fetchOpenMeteo(String url) throws IOException;

        default String fetchBmkgWarning(double roundedLat, double roundedLng, String areaLabel)
                throws IOException {
            return null;
        }
    }

    private final WeatherTransport transport;
    private final WeatherCacheStore cacheStore;
    private final LongSupplier clockMs;
    private final long maxFreshAgeMs;

    public WeatherServiceCoordinator(
            WeatherTransport transport,
            WeatherCacheStore cacheStore,
            LongSupplier clockMs) {
        this(transport, cacheStore, clockMs, WeatherSnapshot.DEFAULT_MAX_FRESH_MS);
    }

    public WeatherServiceCoordinator(
            WeatherTransport transport,
            WeatherCacheStore cacheStore,
            LongSupplier clockMs,
            long maxFreshAgeMs) {
        this.transport = Objects.requireNonNull(transport, "transport");
        this.cacheStore = Objects.requireNonNull(cacheStore, "cacheStore");
        this.clockMs = Objects.requireNonNull(clockMs, "clockMs");
        this.maxFreshAgeMs = maxFreshAgeMs > 0 ? maxFreshAgeMs : WeatherSnapshot.DEFAULT_MAX_FRESH_MS;
    }

    public AppResult<WeatherBundle> fetchWeather(
            double rawLat,
            double rawLng,
            String areaLabel,
            boolean forceRefresh) {
        final CoordinatePrivacyMinimizer.MinimizedCoordinate minCoord;
        try {
            minCoord = CoordinatePrivacyMinimizer.minimize(rawLat, rawLng);
        } catch (IllegalArgumentException e) {
            return AppResult.error("Koordinat lokasi tidak valid untuk memuat cuaca.",
                    e.getMessage(), false);
        }

        long nowMs = clockMs.getAsLong();
        WeatherCacheStore.CachedRecord cached = cacheStore.load(minCoord);
        if (!forceRefresh && cached != null) {
            AppResult<WeatherBundle> parsedCache = parseCached(cached, areaLabel, DataProvenance.PROVIDER_CACHED);
            if (parsedCache.getState() == AppResult.State.SUCCESS
                    && !parsedCache.getData().observation.isStaleAt(nowMs)) {
                return parsedCache;
            }
        }

        String url = OpenMeteoParser.buildRequestUrl(minCoord);
        try {
            String body = transport.fetchOpenMeteo(url);
            AppResult<WeatherBundle> liveResult = OpenMeteoParser.parse(
                    body, areaLabel, nowMs, maxFreshAgeMs, DataProvenance.PROVIDER_LIVE);
            if (liveResult.getState() != AppResult.State.SUCCESS) {
                return fallbackToCacheOrError(cached, areaLabel, nowMs, liveResult);
            }

            String bmkgRaw = safeFetchBmkg(minCoord, areaLabel);
            WeatherBundle bundle = attachBmkgWarning(liveResult.getData(), bmkgRaw, DataProvenance.PROVIDER_LIVE);
            cacheStore.save(minCoord, body, bmkgRaw, areaLabel, nowMs);
            return AppResult.success(bundle);
        } catch (IOException networkError) {
            return fallbackToCacheOrOffline(cached, areaLabel, nowMs);
        }
    }

    private String safeFetchBmkg(CoordinatePrivacyMinimizer.MinimizedCoordinate coord, String areaLabel) {
        try {
            return transport.fetchBmkgWarning(coord.latitude, coord.longitude, areaLabel);
        } catch (IOException ignored) {
            return null;
        }
    }

    private AppResult<WeatherBundle> fallbackToCacheOrOffline(
            WeatherCacheStore.CachedRecord cached,
            String areaLabel,
            long nowMs) {
        if (cached != null) {
            AppResult<WeatherBundle> parsed = parseCached(cached, areaLabel, DataProvenance.PROVIDER_CACHED);
            if (parsed.getState() == AppResult.State.SUCCESS) {
                WeatherBundle bundle = parsed.getData();
                if (bundle.observation.isStaleAt(nowMs)) {
                    return AppResult.stale(bundle,
                            "Menampilkan prakiraan tersimpan yang sudah kedaluwarsa ("
                                    + WeatherSummaryFormatter.formatAgeIndonesian(
                                    nowMs - bundle.observation.getObservedOrIssuedAtEpochMs())
                                    + "). Sambungkan internet untuk memperbarui.");
                }
                return AppResult.offline(bundle,
                        "Perangkat sedang luring; menampilkan data cuaca tersimpan.");
            }
        }
        return AppResult.offline(null,
                "Tidak dapat menjangkau layanan cuaca dan belum ada data tersimpan.");
    }

    private AppResult<WeatherBundle> fallbackToCacheOrError(
            WeatherCacheStore.CachedRecord cached,
            String areaLabel,
            long nowMs,
            AppResult<WeatherBundle> liveFailure) {
        if (cached != null) {
            AppResult<WeatherBundle> parsed = parseCached(cached, areaLabel, DataProvenance.PROVIDER_CACHED);
            if (parsed.getState() == AppResult.State.SUCCESS) {
                WeatherBundle bundle = parsed.getData();
                if (bundle.observation.isStaleAt(nowMs)) {
                    return AppResult.stale(bundle,
                            "Pembaruan cuaca gagal; menampilkan data tersimpan yang sudah kedaluwarsa.");
                }
                return AppResult.offline(bundle,
                        "Pembaruan cuaca gagal; menampilkan data tersimpan.");
            }
        }
        if (liveFailure.getState() == AppResult.State.EMPTY) {
            return AppResult.empty(liveFailure.getUserRecoveryMessage());
        }
        return AppResult.error(
                liveFailure.getUserRecoveryMessage() != null
                        ? liveFailure.getUserRecoveryMessage()
                        : "Data cuaca tidak tersedia.",
                liveFailure.getDebugDetail(),
                liveFailure.isRetryable());
    }

    private AppResult<WeatherBundle> parseCached(
            WeatherCacheStore.CachedRecord cached,
            String areaLabel,
            DataProvenance provenance) {
        String effectiveLabel = (areaLabel != null && !areaLabel.trim().isEmpty())
                ? areaLabel : cached.areaLabel;
        AppResult<WeatherBundle> parsed = OpenMeteoParser.parse(
                cached.openMeteoJson, effectiveLabel, cached.fetchedAtEpochMs, maxFreshAgeMs, provenance);
        if (parsed.getState() != AppResult.State.SUCCESS) {
            return parsed;
        }
        WeatherBundle enriched = attachBmkgWarning(parsed.getData(), cached.bmkgWarningJson, provenance);
        return AppResult.success(enriched);
    }

    private WeatherBundle attachBmkgWarning(
            WeatherBundle bundle,
            String bmkgRaw,
            DataProvenance provenance) {
        if (bmkgRaw == null || bmkgRaw.trim().isEmpty()) {
            return bundle;
        }
        AppResult<BmkgWarningParser.WarningPayload> warning = BmkgWarningParser.parse(bmkgRaw);
        if (warning.getState() == AppResult.State.SUCCESS && warning.hasData()) {
            BmkgWarningParser.WarningPayload p = warning.getData();
            return bundle.withWarningAndProvenance(p.snapshot, p.headline, p.description, provenance);
        }
        return bundle;
    }
}
