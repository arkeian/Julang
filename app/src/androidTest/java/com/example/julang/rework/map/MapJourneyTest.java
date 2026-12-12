package com.example.julang.rework.map;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import com.example.julang.MainActivity;
import com.example.julang.R;
import com.example.julang.rework.core.contracts.PlaceRef;
import com.example.julang.rework.core.contracts.RouteRef;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.lang.reflect.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.Assert.*;


/** Native UI with synthetic route transport; never claims a live provider or road journey. */
@RunWith(AndroidJUnit4.class)
public class MapJourneyTest {
    @org.junit.Before public void prepareGuestShell() {
        android.content.Context context=androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().getTargetContext();
        context.getSharedPreferences("rw_shell_prefs",0).edit().putBoolean("language_chosen",true)
                .putBoolean("onboarding_done",true).commit();
        com.example.julang.data.AppPrefs.setLocationAsked(context,true);
    }
    private static final String ROUTE = "{\"code\":\"Ok\",\"routes\":[{\"distance\":1000,\"duration\":200,\"geometry\":{\"type\":\"LineString\",\"coordinates\":[[110.2,-7.5],[110.3,-7.6]]},\"legs\":[{\"steps\":[{\"distance\":1000,\"name\":\"Synthetic road\",\"maneuver\":{\"type\":\"depart\",\"location\":[110.2,-7.5]}}]}]}]}";
    private static Object field(Object target,String name) {
        try { Field f=ReworkMapFragment.class.getDeclaredField(name);f.setAccessible(true);return f.get(target); }
        catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
    private static void set(Object target,String name,Object value) {
        try {Field f=ReworkMapFragment.class.getDeclaredField(name);f.setAccessible(true);f.set(target,value);}
        catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
    private static void invoke(Object target,String name,Class<?> parameter,Object value) {
        try {Method m=ReworkMapFragment.class.getDeclaredMethod(name,parameter);m.setAccessible(true);m.invoke(target,value);}
        catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
    public static class FixtureMap extends ReworkMapFragment {
        final AtomicInteger requests = new AtomicInteger();
        @Override protected RoutePlannerService createRoutePlanner() {
            return new RoutePlannerService(url->{requests.incrementAndGet();return ROUTE;},System::currentTimeMillis);
        }
        @Override protected com.example.julang.rework.weather.WeatherServiceCoordinator createWeatherCoordinator(
                com.example.julang.rework.weather.WeatherCacheStore cache) {
            return new com.example.julang.rework.weather.WeatherServiceCoordinator(
                    url->{throw new java.io.IOException("Synthetic offline weather");},cache,System::currentTimeMillis);
        }
    }
    private ReworkMapFragment attach(MainActivity activity, AtomicInteger requests) {
        ReworkMapFragment map=new FixtureMap();
        activity.getSupportFragmentManager().beginTransaction().replace(R.id.fragment_container,map).commitNow();
        set(map,"routePlanner",new RoutePlannerService(url->{requests.incrementAndGet();return ROUTE;},System::currentTimeMillis));
        set(map,"latestSensorDiag",null);
        return map;
    }
    private void awaitRoute(ActivityScenario<MainActivity> scenario, ReworkMapFragment map) {
        long deadline=android.os.SystemClock.elapsedRealtime()+8000;
        boolean[] pending={true};
        do {scenario.onActivity(a->pending[0]=(Boolean)field(map,"routeInFlight")); if(!pending[0])break;android.os.SystemClock.sleep(40);}
        while(android.os.SystemClock.elapsedRealtime()<deadline);
        assertFalse("Synthetic route did not finish",pending[0]);
        scenario.onActivity(a->assertNotNull(field(map,"currentRoute")));
    }
    @Test public void noGpsRequiresExplicitOriginWithoutSendingHiddenCoordinates() {
        AtomicInteger requests=new AtomicInteger();
        try(ActivityScenario<MainActivity> scenario=ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(a->{ReworkMapFragment map=attach(a,requests);
                PlaceRef destination=((PlaceCatalogSource)field(map,"placeCatalog")).listAll().get(0);
                invoke(map,"requestRouteTo",PlaceRef.class,destination);
                assertNull(field(map,"currentRoute")); assertEquals(0,requests.get());});
            android.app.Instrumentation instrumentation=androidx.test.platform.app.InstrumentationRegistry.getInstrumentation();
            boolean found=false;
            long deadline=android.os.SystemClock.elapsedRealtime()+5000;
            do {
                android.view.accessibility.AccessibilityNodeInfo root=instrumentation.getUiAutomation().getRootInActiveWindow();
                found=root!=null && !root.findAccessibilityNodeInfosByText(instrumentation.getTargetContext().getString(R.string.rw_map_choose_origin)).isEmpty();
                if(!found) android.os.SystemClock.sleep(50);
            } while(!found && android.os.SystemClock.elapsedRealtime()<deadline);
            assertTrue("Explicit route origin picker must be visible",found);
            instrumentation.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK);
        }
    }
    @Test public void browsingNeverStartsRouteAndAddedStopsSurviveSearchAndProfileChange() {
        AtomicInteger requests=new AtomicInteger(); ReworkMapFragment[] holder=new ReworkMapFragment[1];
        List<PlaceRef> choices=new ArrayList<>();
        try(ActivityScenario<MainActivity> scenario=ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(a->{ReworkMapFragment map=holder[0]=attach(a,requests);
                choices.addAll(((PlaceCatalogSource)field(map,"placeCatalog")).listAll());
                invoke(map,"onPlaceChosenFromList",CanonicalPlaceSearchEngine.SearchHit.class,
                        new CanonicalPlaceSearchEngine.SearchHit(choices.get(1),"Site",null,""));
                assertEquals(0,requests.get());
                set(map,"manualOrigin",choices.get(0));
                invoke(map,"requestRouteTo",PlaceRef.class,choices.get(1));});
            awaitRoute(scenario,holder[0]);
            scenario.onActivity(a->invoke(holder[0],"requestRouteTo",PlaceRef.class,choices.get(2)));
            awaitRoute(scenario,holder[0]);
            scenario.onActivity(a->{
                List<?> stops=(List<?>)field(holder[0],"routeStops");assertEquals(2,stops.size());
                assertSame(choices.get(1),stops.get(0));assertSame(choices.get(2),stops.get(1));
                holder[0].requireView().findViewById(R.id.rw_map_add_stop).performClick();
                ((com.google.android.material.chip.ChipGroup) holder[0].requireView().findViewById(R.id.rw_map_profile_chips)).check(R.id.rw_map_chip_foot);
            });
            awaitRoute(scenario,holder[0]);
            scenario.onActivity(a->{assertEquals(2,((List<?>)field(holder[0],"routeStops")).size());
                assertEquals(RouteRef.Profile.FOOT,((RouteRef)field(holder[0],"currentRoute")).getProfile());
                holder[0].requireView().findViewById(R.id.rw_map_directions).performClick();
                assertTrue((Boolean)field(holder[0],"showingDirections"));});
        }
    }
    @Test public void gpsLossDropsVisitedStopsAndRetainedPauseKeepsMapAndRoute() {
        AtomicInteger requests=new AtomicInteger();ReworkMapFragment[] holder=new ReworkMapFragment[1];
        try(ActivityScenario<MainActivity> scenario=ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(a->{
                ReworkMapFragment map=holder[0]=attach(a,requests);
                List<PlaceRef> places=((PlaceCatalogSource)field(map,"placeCatalog")).listAll();
                PlaceRef origin=places.get(0), first=places.get(1), last=places.get(2);
                List<RouteRef.LatLngPoint> geometry=Arrays.asList(
                        new RouteRef.LatLngPoint(origin.getLatitude(),origin.getLongitude()),
                        new RouteRef.LatLngPoint(first.getLatitude(),first.getLongitude()),
                        new RouteRef.LatLngPoint(last.getLatitude(),last.getLongitude()));
                RouteRef route=new RouteRef("synthetic_route",RouteRef.Profile.CAR,geometry,Arrays.asList(
                        new RouteRef.Maneuver("depart_0","Start","",100,geometry.get(0)),
                        new RouteRef.Maneuver("stop_leg_0","Stop","",100,geometry.get(1)),
                        new RouteRef.Maneuver("arrive_1","Arrive","",0,geometry.get(2))),1000,200,0,"Synthetic test only",false);
                set(map,"currentRoute",route);
                List<PlaceRef> stops=(List<PlaceRef>)field(map,"routeStops");stops.add(first);stops.add(last);
                NavigationSessionController controller=(NavigationSessionController)field(map,"navController");
                controller.startNavigation(route,null);
                controller.onPositionUpdate(first.getLatitude(),first.getLongitude(),null);
                assertEquals(1,controller.getCompletedStopCount());
                map.onSensorChanged(new com.example.julang.sensor.SensorSnapshot());
                assertEquals(NavigationSessionController.State.PREVIEW,controller.getState());
                assertEquals(1,stops.size());assertSame(last,stops.get(0));assertNull(field(map,"plannedOrigin"));
                int generation=(Integer)field(map,"routeRequestGeneration");
                Object nativeMap=field(map,"mapLibreMap");
                a.getSupportFragmentManager().beginTransaction().hide(map)
                        .setMaxLifecycle(map,androidx.lifecycle.Lifecycle.State.STARTED).commitNow();
                assertSame(nativeMap,field(map,"mapLibreMap"));
                assertEquals(generation,field(map,"routeRequestGeneration"));assertSame(route,field(map,"currentRoute"));
                a.getSupportFragmentManager().beginTransaction().show(map)
                        .setMaxLifecycle(map,androidx.lifecycle.Lifecycle.State.RESUMED).commitNow();
                assertSame(route,field(map,"currentRoute"));
            });
        }
    }

    @Test public void itineraryStatePreservesRemoteStopsAndTravelProfile() {
        AtomicInteger requests=new AtomicInteger();
        try(ActivityScenario<MainActivity> scenario=ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(a->{
                ReworkMapFragment map=attach(a,requests);
                PlaceRef origin=((PlaceCatalogSource)field(map,"placeCatalog")).listAll().get(0);
                PlaceRef remote=new PlaceRef("osm_node_123","osm_nominatim","node:123",-7.6,110.4,"Synthetic remote site",
                        "Situs","Test region",com.example.julang.rework.core.contracts.DataProvenance.PROVIDER_LIVE,null,null,null);
                ((List<PlaceRef>)field(map,"routeStops")).add(remote);
                set(map,"manualOrigin",origin);set(map,"selectedProfile",RouteRef.Profile.FOOT);
                android.os.Bundle saved=new android.os.Bundle();map.onSaveInstanceState(saved);
                ReworkMapFragment restored=attach(a,requests);
                invoke(restored,"restoreMapState",android.os.Bundle.class,saved);
                List<PlaceRef> stops=(List<PlaceRef>)field(restored,"restoredRouteStops");
                assertEquals(1,stops.size());assertEquals(remote.getPlaceId(),stops.get(0).getPlaceId());
                assertEquals(remote.getLatitude(),stops.get(0).getLatitude());
                assertEquals(RouteRef.Profile.FOOT,field(restored,"selectedProfile"));
                assertEquals(origin.getPlaceId(),((PlaceRef)field(restored,"manualOrigin")).getPlaceId());
                com.example.julang.rework.weather.ReworkWeatherFragment weather=com.example.julang.rework.weather.ReworkWeatherFragment.forPlace(remote);
                assertEquals(remote.getPlaceId(),weather.requireArguments().getString("place_id"));
                assertEquals(remote.getLatitude(),weather.requireArguments().getDouble("place_lat"),0.00001);
            });
        }
    }

}
