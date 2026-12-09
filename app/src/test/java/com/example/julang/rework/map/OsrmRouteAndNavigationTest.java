package com.example.julang.rework.map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.julang.rework.core.contracts.AppResult;
import com.example.julang.rework.core.contracts.PreferencesContract;
import com.example.julang.rework.core.contracts.RouteRef;
import com.example.julang.rework.core.fixtures.SyntheticFixtures;

import org.junit.Test;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class OsrmRouteAndNavigationTest {

    private static String readFixture(String name) throws Exception {
        File dir = new File(".").getCanonicalFile();
        while (dir != null) {
            File candidate = new File(dir, "fixtures/map/" + name);
            if (candidate.isFile()) {
                return Files.readString(candidate.toPath(), StandardCharsets.UTF_8);
            }
            dir = dir.getParentFile();
        }
        throw new IllegalStateException("Fixture not found: " + name);
    }

    @Test
    public void parsesCarFootNoRouteAndMalformedFixturesHonoringProfiles() throws Exception {
        String carJson = readFixture("osrm_car_jogja_prambanan.json");
        AppResult<OsrmRouteParser.RouteBundle> carRes = OsrmRouteParser.parse(
                carJson, RouteRef.Profile.CAR, false, false, SyntheticFixtures.FIXED_TIMESTAMP_MS);
        assertEquals(AppResult.State.SUCCESS, carRes.getState());
        assertEquals(17250.4, carRes.getData().primaryRoute.getDistanceMeters(), 0.1);
        assertEquals(1, carRes.getData().alternatives.size());
        assertEquals(3, carRes.getData().primaryRoute.getManeuvers().size());
        assertFalse(carRes.getData().primaryRoute.isFallback());
        assertTrue(carRes.getData().primaryRoute.getUncertaintyNote().contains("profil car"));

        String footJson = readFixture("osrm_foot_prambanan.json");
        AppResult<OsrmRouteParser.RouteBundle> footRes = OsrmRouteParser.parse(
                footJson, RouteRef.Profile.FOOT, false, false, SyntheticFixtures.FIXED_TIMESTAMP_MS);
        assertEquals(AppResult.State.SUCCESS, footRes.getState());
        assertEquals(RouteRef.Profile.FOOT, footRes.getData().primaryRoute.getProfile());
        assertTrue(footRes.getData().primaryRoute.getUncertaintyNote().contains("jalan kaki"));

        AppResult<OsrmRouteParser.RouteBundle> noRoute = OsrmRouteParser.parse(
                readFixture("osrm_no_route.json"),
                RouteRef.Profile.CAR, false, false, SyntheticFixtures.FIXED_TIMESTAMP_MS);
        assertEquals(AppResult.State.EMPTY, noRoute.getState());

        AppResult<OsrmRouteParser.RouteBundle> malformed = OsrmRouteParser.parse(
                readFixture("osrm_malformed.json"),
                RouteRef.Profile.CAR, false, false, SyntheticFixtures.FIXED_TIMESTAMP_MS);
        assertEquals(AppResult.State.ERROR, malformed.getState());
    }

    @Test
    public void motorProfileFallsBackHonestlyWhenExcludeTollRejected() throws Exception {
        String carJson = readFixture("osrm_car_jogja_prambanan.json");
        List<String> requestedUrls = new ArrayList<>();
        RoutePlannerService planner = new RoutePlannerService(url -> {
            requestedUrls.add(url);
            if (url.contains("exclude=toll")) {
                throw new IOException("HTTP 400 exclude=toll unsupported");
            }
            return carJson;
        }, () -> SyntheticFixtures.FIXED_TIMESTAMP_MS);

        List<RouteRef.LatLngPoint> pts = Arrays.asList(
                new RouteRef.LatLngPoint(-7.7956, 110.3695),
                new RouteRef.LatLngPoint(-7.7520, 110.4915));
        AppResult<OsrmRouteParser.RouteBundle> result =
                planner.planRoute(RouteRef.Profile.MOTOR_CAR_APPROX, pts);

        assertEquals(AppResult.State.SUCCESS, result.getState());
        assertEquals(2, requestedUrls.size());
        assertTrue(requestedUrls.get(0).contains("exclude=toll"));
        assertFalse(requestedUrls.get(1).contains("exclude=toll"));
        assertTrue(result.getData().primaryRoute.isFallback());
        assertTrue(result.getData().primaryRoute.getUncertaintyNote().contains("fallback"));

        // Never invent road speed limits ([MAP014])
        assertTrue(RoutePlannerService.formatSpeedLimitDisclosure(null).contains("tidak tersedia"));
        assertTrue(RoutePlannerService.formatSpeedLimitDisclosure(60).contains("60 km/jam"));
    }

    @Test
    public void buildsUrlForMoreThanTwoRouteLocations() {
        List<RouteRef.LatLngPoint> points = Arrays.asList(
                new RouteRef.LatLngPoint(-7.7956, 110.3695),
                new RouteRef.LatLngPoint(-7.7520, 110.4915),
                new RouteRef.LatLngPoint(-7.6079, 110.2038),
                new RouteRef.LatLngPoint(-7.8053, 110.3642));

        String url = RoutePlannerService.buildRequestUrl(
                RouteRef.Profile.CAR, points, false);
        assertTrue(url.contains("110.369500,-7.795600"));
        assertTrue(url.contains("110.491500,-7.752000;110.203800,-7.607900;"
                + "110.364200,-7.805300"));
        assertFalse(url.contains("alternatives="));
    }

    @Test
    public void navigationControllerEnforcesMascotSuppressionOffRouteAndAudioGating() throws Exception {
        String carJson = readFixture("osrm_car_jogja_prambanan.json");
        RouteRef route = OsrmRouteParser.parse(
                carJson, RouteRef.Profile.CAR, false, false, SyntheticFixtures.FIXED_TIMESTAMP_MS)
                .getData().primaryRoute;

        PreferencesContract.PreferencesSnapshot mutePrefs = new PreferencesContract.PreferencesSnapshot(
                1, PreferencesContract.ThemeMode.SYSTEM, PreferencesContract.OverrideState.SYSTEM_DEFAULT,
                false, 100, PreferencesContract.OverrideState.SYSTEM_DEFAULT,
                false, false, PreferencesContract.Handedness.RIGHT,
                false, PreferencesContract.OverrideState.SYSTEM_DEFAULT,
                true, true, true, false, false,
                PreferencesContract.RouteAudioMode.MUTE,
                false, PreferencesContract.Density.COMFORTABLE, true, false);

        NavigationSessionController nav = new NavigationSessionController();
        assertEquals(NavigationSessionController.State.IDLE, nav.getState());
        assertFalse(nav.shouldSuppressDecorativeMascot());

        NavigationSessionController.NavigationTick preview = nav.startPreview(route);
        assertEquals(NavigationSessionController.State.PREVIEW, preview.state);
        assertFalse(nav.shouldSuppressDecorativeMascot());

        NavigationSessionController.NavigationTick started = nav.startNavigation(route, mutePrefs);
        assertEquals(NavigationSessionController.State.ACTIVE, started.state);
        assertTrue(nav.shouldSuppressDecorativeMascot());
        assertEquals(NavigationSessionController.AudioCueLevel.NONE, started.audioCueLevel);
        assertNull(started.spokenPrompt);
        assertFalse(started.hapticPulse);

        // Move to maneuver 1 (Jl. Laksda Adisucipto) with FULL_GUIDANCE + haptics enabled
        PreferencesContract.PreferencesSnapshot fullAudio = PreferencesContract.PreferencesSnapshot.defaults();
        NavigationSessionController.NavigationTick atTurn =
                nav.onPositionUpdate(-7.7830, 110.4250, fullAudio);
        assertEquals(NavigationSessionController.State.ACTIVE, atTurn.state);
        assertEquals(1, atTurn.maneuverIndex);
        assertTrue(atTurn.hapticPulse);
        assertNotNull(atTurn.spokenPrompt);

        // Go far off route (> 50m)
        NavigationSessionController.NavigationTick offRoute =
                nav.onPositionUpdate(-7.7000, 110.4250, fullAudio);
        assertEquals(NavigationSessionController.State.OFF_ROUTE, offRoute.state);
        assertTrue(offRoute.rerouteRecommended);
        assertTrue(nav.shouldSuppressDecorativeMascot());

        // Arrive at destination
        NavigationSessionController.NavigationTick arrived =
                nav.onPositionUpdate(-7.7520, 110.4915, fullAudio);
        assertEquals(NavigationSessionController.State.ARRIVED, arrived.state);
        assertFalse(nav.shouldSuppressDecorativeMascot());

        // Cancel transition
        nav.startNavigation(route, fullAudio);
        NavigationSessionController.NavigationTick canceled = nav.cancelNavigation();
        assertEquals(NavigationSessionController.State.CANCELED, canceled.state);
        assertFalse(nav.shouldSuppressDecorativeMascot());
    }
}
