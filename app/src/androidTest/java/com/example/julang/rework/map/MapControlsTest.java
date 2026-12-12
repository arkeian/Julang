package com.example.julang.rework.map;

import android.content.Context;
import android.os.SystemClock;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.TextView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.example.julang.MainActivity;
import com.example.julang.R;
import com.example.julang.data.AppPrefs;
import com.example.julang.rework.core.contracts.PlaceRef;
import com.example.julang.rework.core.contracts.RouteRef;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.net.URI;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.Assert.*;

/** Native controls with synthetic routes and weather; no live routing/provider claims. */
@RunWith(AndroidJUnit4.class)
public final class MapControlsTest {
    public static class ControlsFixture extends MapJourneyTest.FixtureMap {
        final AtomicInteger attempts = new AtomicInteger();
        final List<String> urls = Collections.synchronizedList(new ArrayList<>());
        volatile boolean failFirst;
        @Override protected RoutePlannerService createRoutePlanner() {
            return new RoutePlannerService(url -> {
                urls.add(url);
                if (attempts.incrementAndGet() == 1 && failFirst) throw new IOException("Synthetic route outage");
                return routeResponse(url);
            }, System::currentTimeMillis);
        }
    }

    @Before public void prepareGuestShell() {
        Context context = context();
        context.getSharedPreferences("rw_shell_prefs", 0).edit()
                .putBoolean("language_chosen", true).putBoolean("onboarding_done", true).commit();
        AppPrefs.setLocationAsked(context, true);
    }
    private static Context context() { return InstrumentationRegistry.getInstrumentation().getTargetContext(); }
    private static void main(Runnable action) { InstrumentationRegistry.getInstrumentation().runOnMainSync(action); }
    private static Object field(ReworkMapFragment map, String name) {
        try { Field f = ReworkMapFragment.class.getDeclaredField(name); f.setAccessible(true); return f.get(map); }
        catch (ReflectiveOperationException e) { throw new AssertionError(e); }
    }
    private static void set(ReworkMapFragment map, String name, Object value) {
        try { Field f = ReworkMapFragment.class.getDeclaredField(name); f.setAccessible(true); f.set(map, value); }
        catch (ReflectiveOperationException e) { throw new AssertionError(e); }
    }
    private static void invoke(ReworkMapFragment map, String name, Class<?>[] types, Object... args) {
        try { Method method = ReworkMapFragment.class.getDeclaredMethod(name, types); method.setAccessible(true); method.invoke(map, args); }
        catch (ReflectiveOperationException e) { throw new AssertionError(e); }
    }
    @SuppressWarnings("unchecked") private static List<PlaceRef> stops(ReworkMapFragment map) {
        return (List<PlaceRef>) field(map, "routeStops");
    }
    private static ControlsFixture attach(ActivityScenario<MainActivity> scenario, boolean failFirst) {
        ControlsFixture map = new ControlsFixture();
        map.failFirst = failFirst;
        scenario.onActivity(activity -> {
            activity.getSupportFragmentManager().beginTransaction().replace(R.id.fragment_container, map).commitNow();
            set(map, "latestSensorDiag", null);
        });
        return map;
    }
    private static List<PlaceRef> places(ControlsFixture map) {
        List<PlaceRef> result = new ArrayList<>();
        main(() -> result.addAll(((PlaceCatalogSource) field(map, "placeCatalog")).listAll()));
        return result;
    }
    private static void plan(ControlsFixture map, PlaceRef origin, List<PlaceRef> itinerary) {
        main(() -> {
            set(map, "manualOrigin", origin);
            invoke(map, "planRouteToStops", new Class<?>[]{List.class, boolean.class}, itinerary, false);
        });
    }
    private static void awaitFinished(ControlsFixture map, boolean success) {
        long deadline = SystemClock.elapsedRealtime() + 8_000;
        boolean[] pending = {true};
        do {
            main(() -> pending[0] = (Boolean) field(map, "routeInFlight"));
            if (!pending[0]) break;
            SystemClock.sleep(40);
        } while (SystemClock.elapsedRealtime() < deadline);
        assertFalse("Synthetic route request did not finish", pending[0]);
        main(() -> { if (success) assertNotNull(field(map, "currentRoute")); else assertNull(field(map, "currentRoute")); });
    }
    private static void clickText(String expected) {
        long deadline = SystemClock.elapsedRealtime() + 5_000;
        do {
            AccessibilityNodeInfo root = InstrumentationRegistry.getInstrumentation().getUiAutomation().getRootInActiveWindow();
            if (root != null) {
                for (AccessibilityNodeInfo match : root.findAccessibilityNodeInfosByText(expected)) {
                    if (!expected.contentEquals(match.getText() == null ? "" : match.getText()) || !match.isVisibleToUser()) continue;
                    AccessibilityNodeInfo clickable = match;
                    while (clickable != null && !clickable.isClickable()) clickable = clickable.getParent();
                    if (clickable != null && clickable.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return;
                }
            }
            SystemClock.sleep(40);
        } while (SystemClock.elapsedRealtime() < deadline);
        fail("Native control not found/clickable: " + expected);
    }
    private static void editStop(ControlsFixture map, int index, PlaceRef stop, int action) {
        main(() -> map.requireView().findViewById(R.id.rw_map_edit_stops).performClick());
        clickText((index + 1) + ". " + stop.getDisplayName());
        clickText(context().getString(action));
    }
    private static String coordinate(PlaceRef place) {
        return String.format(java.util.Locale.US, "%.6f,%.6f", place.getLongitude(), place.getLatitude());
    }
    private static void assertItinerary(ControlsFixture map, PlaceRef... expected) {
        main(() -> {
            assertEquals(expected.length, stops(map).size());
            for (int i = 0; i < expected.length; i++) assertEquals(expected[i].getPlaceId(), stops(map).get(i).getPlaceId());
        });
    }

    @Test public void stopControlsReorderRemoveAndCancelWhenLastStopIsRemoved() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            ControlsFixture map = attach(scenario, false);
            List<PlaceRef> places = places(map);
            PlaceRef origin = places.get(0), first = places.get(1), last = places.get(2);
            plan(map, origin, Arrays.asList(first, last));
            awaitFinished(map, true);
            editStop(map, 0, first, R.string.rw_map_move_later);
            awaitFinished(map, true);
            assertItinerary(map, last, first);
            assertTrue(map.urls.get(map.urls.size() - 1).contains(coordinate(origin) + ";" + coordinate(last) + ";" + coordinate(first)));
            editStop(map, 1, first, R.string.rw_map_move_earlier);
            awaitFinished(map, true);
            assertItinerary(map, first, last);
            editStop(map, 0, first, R.string.rw_map_remove_stop);
            awaitFinished(map, true);
            assertItinerary(map, last);
            editStop(map, 0, last, R.string.rw_map_remove_stop);
            main(() -> {
                assertNull(field(map, "currentRoute"));
                assertTrue(stops(map).isEmpty());
                assertEquals(NavigationSessionController.State.IDLE, ((NavigationSessionController) field(map, "navController")).getState());
                assertEquals(View.GONE, map.requireView().findViewById(R.id.rw_map_route_tools).getVisibility());
            });
        }
    }

    @Test public void choosingAlternativeRetainsManualOriginAndStopOrder() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            ControlsFixture map = attach(scenario, false);
            List<PlaceRef> places = places(map);
            PlaceRef origin = places.get(0), first = places.get(1), last = places.get(2);
            plan(map, origin, Arrays.asList(first, last));
            awaitFinished(map, true);
            RouteRef[] alternative = new RouteRef[1];
            main(() -> {
                List<?> alternatives = (List<?>) field(map, "routeAlternatives");
                assertFalse(alternatives.isEmpty());
                alternative[0] = (RouteRef) alternatives.get(0);
                map.requireView().findViewById(R.id.rw_map_alternatives).performClick();
            });
            clickText(MapGeoMath.formatDistanceIndonesian(alternative[0].getDistanceMeters()) + " · "
                    + MapGeoMath.formatDurationIndonesian(alternative[0].getEtaSeconds()));
            main(() -> {
                assertSame(alternative[0], field(map, "currentRoute"));
                assertSame(origin, field(map, "manualOrigin"));
                RouteRef.LatLngPoint planned = (RouteRef.LatLngPoint) field(map, "plannedOrigin");
                assertEquals(origin.getLatitude(), planned.latitude, 0.000001);
                assertEquals(origin.getLongitude(), planned.longitude, 0.000001);
                String summary = ((TextView) field(map, "routeSummaryTv")).getText().toString();
                assertTrue(summary.contains(origin.getDisplayName()));
                assertTrue(summary.contains(context().getString(R.string.rw_map_route_stop_count, 2)));
                assertEquals(NavigationSessionController.State.PREVIEW, ((NavigationSessionController) field(map, "navController")).getState());
            });
            assertItinerary(map, first, last);
            assertEquals(1, map.attempts.get());
        }
    }

    @Test public void initialRouteFailureRetriesSameRequestedStopsWithoutLosingOrigin() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            ControlsFixture map = attach(scenario, true);
            List<PlaceRef> places = places(map);
            PlaceRef origin = places.get(0), first = places.get(1), last = places.get(2);
            plan(map, origin, Arrays.asList(first, last));
            awaitFinished(map, false);
            main(() -> assertTrue(stops(map).isEmpty()));
            String failedUrl = map.urls.get(0);
            clickText(context().getString(R.string.rw_design_action_retry));
            awaitFinished(map, true);
            assertItinerary(map, first, last);
            assertEquals(2, map.attempts.get());
            assertEquals(failedUrl, map.urls.get(1));
            main(() -> assertSame(origin, field(map, "manualOrigin")));
        }
    }

    @Test public void choosingSameDestinationAgainDoesNotAppendDuplicateStop() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            ControlsFixture map = attach(scenario, false);
            List<PlaceRef> places = places(map);
            PlaceRef origin = places.get(0), destination = places.get(1);
            plan(map, origin, Collections.singletonList(destination));
            awaitFinished(map, true);
            main(() -> invoke(map, "requestRouteTo", new Class<?>[]{PlaceRef.class}, destination));
            awaitFinished(map, true);
            assertItinerary(map, destination);
            String url = map.urls.get(map.urls.size() - 1);
            assertTrue(url.contains(coordinate(origin) + ";" + coordinate(destination) + "?"));
        }
    }

    private static String routeResponse(String url) {
        String path = URI.create(url).getPath();
        String[] coordinates = path.substring(path.lastIndexOf('/') + 1).split(";");
        JsonArray points = new JsonArray();
        for (String coordinate : coordinates) {
            String[] pair = coordinate.split(",");
            JsonArray point = new JsonArray(); point.add(Double.parseDouble(pair[0])); point.add(Double.parseDouble(pair[1])); points.add(point);
        }
        JsonArray routes = new JsonArray();
        for (int alternative = 0; alternative < 2; alternative++) {
            JsonObject route = new JsonObject();
            route.addProperty("distance", 1000 + alternative * 400); route.addProperty("duration", 200 + alternative * 100);
            JsonObject geometry = new JsonObject(); geometry.addProperty("type", "LineString"); geometry.add("coordinates", points.deepCopy()); route.add("geometry", geometry);
            JsonArray legs = new JsonArray();
            for (int i = 0; i < points.size() - 1; i++) {
                JsonArray steps = new JsonArray();
                for (int end = 0; end < 2; end++) {
                    JsonObject step = new JsonObject(); step.addProperty("distance", end == 0 ? 500 : 0); step.addProperty("name", "Synthetic road");
                    JsonObject maneuver = new JsonObject(); maneuver.addProperty("type", end == 0 ? "depart" : "arrive");
                    maneuver.add("location", points.get(i + end).deepCopy()); step.add("maneuver", maneuver); steps.add(step);
                }
                JsonObject leg = new JsonObject(); leg.add("steps", steps); legs.add(leg);
            }
            route.add("legs", legs); routes.add(route);
        }
        JsonObject response = new JsonObject(); response.addProperty("code", "Ok"); response.add("routes", routes);
        return response.toString();
    }
}
