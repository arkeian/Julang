package com.example.julang.rework.weather;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import com.example.julang.rework.core.contracts.AppResult;
import com.example.julang.rework.core.contracts.DataProvenance;
import com.example.julang.rework.core.contracts.WeatherSnapshot;
import com.example.julang.rework.core.fixtures.SyntheticFixtures;

import org.junit.Test;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

public class WeatherServiceAndParserTest {

    private static String readFixture(String name) throws Exception {
        File dir = new File(".").getCanonicalFile();
        while (dir != null) {
            File candidate = new File(dir, "fixtures/weather/" + name);
            if (candidate.isFile()) {
                return Files.readString(candidate.toPath(), StandardCharsets.UTF_8);
            }
            dir = dir.getParentFile();
        }
        throw new IllegalStateException("Fixture not found: " + name);
    }

    @Test
    public void wmoCatalogHandlesStandardAndUnknownCodesWithoutEmojiDependencies() {
        assertEquals("Cerah", WmoWeatherCatalog.lookup(0).label);
        assertFalse(WmoWeatherCatalog.lookup(0).wet);
        assertEquals("Hujan lebat", WmoWeatherCatalog.lookup(65).label);
        assertEquals(WmoWeatherCatalog.Severity.SEVERE, WmoWeatherCatalog.lookup(95).severity);

        WmoWeatherCatalog.Entry unknown = WmoWeatherCatalog.lookup(777);
        assertFalse(unknown.known);
        assertEquals("Cuaca tidak diketahui", unknown.label);
        assertEquals("rw_design_ic_info_help", unknown.iconKey);
    }

    @Test
    public void coordinatePrivacyMinimizerRoundsToTwoDecimalsAndRejectsInvalid() {
        CoordinatePrivacyMinimizer.MinimizedCoordinate c =
                CoordinatePrivacyMinimizer.minimize(-7.752012, 110.491589);
        assertEquals(-7.75, c.latitude, 0.0001);
        assertEquals(110.49, c.longitude, 0.0001);
        assertEquals("wth_-7.75_110.49", c.cacheKey);

        try {
            CoordinatePrivacyMinimizer.minimize(95.0, 110.0);
            fail("Expected IllegalArgumentException for lat > 90");
        } catch (IllegalArgumentException expected) {
            // expected
        }
    }

    @Test
    public void openMeteoParserDistinguishesObservationForecastTimezoneAndUnknownCodes() throws Exception {
        AppResult<WeatherBundle> sunny = OpenMeteoParser.parse(
                readFixture("open_meteo_sunny_jogja.json"),
                "Candi Prambanan",
                SyntheticFixtures.FIXED_TIMESTAMP_MS,
                WeatherSnapshot.DEFAULT_MAX_FRESH_MS,
                DataProvenance.PROVIDER_LIVE);
        assertEquals(AppResult.State.SUCCESS, sunny.getState());
        WeatherBundle sb = sunny.getData();
        assertEquals(WeatherSnapshot.Kind.OBSERVATION, sb.observation.getKind());
        assertEquals("Asia/Jakarta", sb.ianaTimezone);
        assertEquals(3, sb.hourlyForecasts.size());
        assertEquals(WeatherSnapshot.Kind.FORECAST, sb.hourlyForecasts.get(0).getKind());
        assertEquals(2, sb.dailyForecasts.size());

        AppResult<WeatherBundle> unknownTz = OpenMeteoParser.parse(
                readFixture("open_meteo_unknown_code_timezone.json"),
                "Ubud",
                SyntheticFixtures.FIXED_TIMESTAMP_MS,
                WeatherSnapshot.DEFAULT_MAX_FRESH_MS,
                DataProvenance.PROVIDER_LIVE);
        assertEquals(AppResult.State.SUCCESS, unknownTz.getState());
        assertEquals("Asia/Makassar", unknownTz.getData().ianaTimezone);
        assertEquals(777, unknownTz.getData().observation.getWeatherCode().intValue());

        AppResult<WeatherBundle> malformed = OpenMeteoParser.parse(
                readFixture("open_meteo_malformed.json"),
                "Test",
                SyntheticFixtures.FIXED_TIMESTAMP_MS,
                WeatherSnapshot.DEFAULT_MAX_FRESH_MS,
                DataProvenance.PROVIDER_LIVE);
        assertEquals(AppResult.State.ERROR, malformed.getState());
    }

    @Test
    public void bmkgWarningParserValidatesHttpsUrlsAndEmptyState() throws Exception {
        AppResult<BmkgWarningParser.WarningPayload> active =
                BmkgWarningParser.parse(readFixture("bmkg_warning_jatim.json"));
        assertEquals(AppResult.State.SUCCESS, active.getState());
        assertEquals(WeatherSnapshot.Kind.WARNING, active.getData().snapshot.getKind());
        assertEquals(WmoWeatherCatalog.Severity.SEVERE, active.getData().severity);
        assertTrue(active.getData().snapshot.getWarningSourceUrl().startsWith("https://"));

        AppResult<BmkgWarningParser.WarningPayload> empty =
                BmkgWarningParser.parse(readFixture("bmkg_empty_warning.json"));
        assertEquals(AppResult.State.EMPTY, empty.getState());

        String insecureUrlJson = readFixture("bmkg_warning_jatim.json")
                .replace("https://www.bmkg.go.id/cuaca/peringatan-dini-cuaca.bmkg", "http://insecure.invalid/warn");
        AppResult<BmkgWarningParser.WarningPayload> rejected = BmkgWarningParser.parse(insecureUrlJson);
        assertEquals(AppResult.State.ERROR, rejected.getState());
    }

    @Test
    public void coordinatorHandlesFreshStaleOfflineCacheAndFormatterDisclaimers() throws Exception {
        String stormJson = readFixture("open_meteo_rainy_storm_surabaya.json");
        String bmkgJson = readFixture("bmkg_warning_jatim.json");
        AtomicLong clock = new AtomicLong(SyntheticFixtures.FIXED_TIMESTAMP_MS);
        AtomicInteger calls = new AtomicInteger(0);
        String[] lastUrl = {""};
        boolean[] failNetwork = {false};

        WeatherCacheStore cache = new WeatherCacheStore(new WeatherCacheStore.InMemoryBackend());
        WeatherServiceCoordinator coordinator = new WeatherServiceCoordinator(
                new WeatherServiceCoordinator.WeatherTransport() {
                    @Override
                    public String fetchOpenMeteo(String url) throws IOException {
                        calls.incrementAndGet();
                        lastUrl[0] = url;
                        if (failNetwork[0]) {
                            throw new IOException("Offline");
                        }
                        return stormJson;
                    }

                    @Override
                    public String fetchBmkgWarning(double roundedLat, double roundedLng, String areaLabel) {
                        return bmkgJson;
                    }
                },
                cache,
                clock::get);

        // Initial live fetch
        AppResult<WeatherBundle> live = coordinator.fetchWeather(-7.28197, 112.79532, "Surabaya", false);
        assertEquals(AppResult.State.SUCCESS, live.getState());
        assertEquals(1, calls.get());
        assertTrue(lastUrl[0].contains("latitude=-7.28&longitude=112.80"));
        assertNotNull(live.getData().officialWarning);

        // Fresh cache hit within 30 minutes
        clock.addAndGet(5 * 60_000L);
        AppResult<WeatherBundle> cachedFresh = coordinator.fetchWeather(-7.28197, 112.79532, "Surabaya", false);
        assertEquals(AppResult.State.SUCCESS, cachedFresh.getState());
        assertEquals(1, calls.get());
        assertEquals(DataProvenance.PROVIDER_CACHED, cachedFresh.getData().provenance);

        // Offline while cache still fresh -> OFFLINE with cached data on forceRefresh
        failNetwork[0] = true;
        AppResult<WeatherBundle> offlineFresh = coordinator.fetchWeather(-7.28197, 112.79532, "Surabaya", true);
        assertEquals(AppResult.State.OFFLINE, offlineFresh.getState());
        assertTrue(offlineFresh.hasData());

        // Advance past 30m -> STALE with cached data
        clock.addAndGet(40 * 60_000L);
        AppResult<WeatherBundle> stale = coordinator.fetchWeather(-7.28197, 112.79532, "Surabaya", false);
        assertEquals(AppResult.State.STALE, stale.getState());
        assertTrue(stale.hasData());
        assertTrue(WeatherSummaryFormatter.formatStalenessStatus(
                stale.getData().observation, clock.get()).contains("KEDALUWARSA"));

        // Offline with no cache -> OFFLINE with null data
        AppResult<WeatherBundle> noCacheOffline = coordinator.fetchWeather(-6.20, 106.80, "Jakarta", false);
        assertEquals(AppResult.State.OFFLINE, noCacheOffline.getState());
        assertNull(noCacheOffline.getData());

        // Non-guarantee disclaimer and color-independent badge
        String guidance = WeatherSummaryFormatter.formatTravelGuidance(live.getData());
        assertTrue(guidance.contains("bukan jaminan"));
        assertTrue(guidance.contains("PERINGATAN RESMI BMKG"));

        WeatherSettingsAdapter settingsAdapter = new WeatherSettingsAdapter();
        assertTrue(settingsAdapter.isActionable());
        assertEquals(AppResult.State.SUCCESS, settingsAdapter.invoke().getState());
    }
}
