package com.example.julang.rework.map;

import com.example.julang.rework.core.contracts.*;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class MapMarkerSelectorTest {
    private PlaceRef place(String id, double lon) {
        return new PlaceRef(id, "catalog", id, -7.5, lon, id, "Candi", "Java",
                DataProvenance.PROVIDER_CACHED, null, null, null);
    }
    @Test public void prominentPlaceRepresentsNearbyItemsAndZoomRevealsAll() {
        List<PlaceRef> places = Arrays.asList(place("aa",110), place("bb",110.01), place("cc",110.02));
        List<MapMarkerSelector.Marker> far = MapMarkerSelector.select(places, 5, null, p -> p.getPlaceId().equals("bb") ? 10 : 1);
        assertEquals(1, far.size());
        assertEquals("bb", far.get(0).place.getPlaceId());
        assertEquals(2, far.get(0).nearbyCount);
        assertEquals(3, MapMarkerSelector.select(places, 15, null, p -> 1).size());
        assertEquals(3, places.size());
    }
    @Test public void selectionStaysVisibleAndInputOrderDoesNotAffectRanking() {
        List<PlaceRef> places = Arrays.asList(place("bb",110.01),place("aa",110));
        assertEquals("aa", MapMarkerSelector.select(places,5,null,p -> 1).get(0).place.getPlaceId());
        assertEquals("bb", MapMarkerSelector.select(places,5,"bb",p -> 1).get(0).place.getPlaceId());
    }
    @Test public void groupingWrapsAtDateline() {
        assertEquals(1, MapMarkerSelector.select(Arrays.asList(place("aa",179.99),place("bb",-179.99)),5,null,p -> 0).size());
    }
}
