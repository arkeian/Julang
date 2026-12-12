package com.example.julang.rework.map;

import com.example.julang.rework.core.contracts.PlaceRef;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.ToIntFunction;

/** Selects prominent representatives in screen-sized groups; the accessible list keeps every place. */
public final class MapMarkerSelector {
    public static final class Marker {
        public final PlaceRef place;
        public int nearbyCount;
        private final double x, y;
        private Marker(PlaceRef place, double x, double y) { this.place = place; this.x = x; this.y = y; }
    }
    private MapMarkerSelector() { }
    public static List<Marker> select(List<PlaceRef> places, double zoom, String selectedId,
                                      ToIntFunction<PlaceRef> prominence) {
        List<PlaceRef> ranked = new ArrayList<>();
        for (PlaceRef p : places) if (p != null && p.hasCoordinates()) ranked.add(p);
        ranked.sort(Comparator.<PlaceRef>comparingInt(p -> p.getPlaceId().equals(selectedId) ? Integer.MAX_VALUE : prominence.applyAsInt(p))
                .reversed().thenComparing(PlaceRef::getPlaceId));
        double world = 512 * Math.pow(2, Math.max(0, Math.min(24, zoom)));
        List<Marker> result = new ArrayList<>();
        for (PlaceRef p : ranked) {
            double x = (p.getLongitude() + 180) / 360 * world;
            double lat = Math.max(-85.05112878, Math.min(85.05112878, p.getLatitude()));
            double sin = Math.sin(Math.toRadians(lat));
            double y = (0.5 - Math.log((1 + sin) / (1 - sin)) / (4 * Math.PI)) * world;
            Marker nearest = null;
            double best = 58 * 58;
            for (Marker marker : result) {
                double dx = Math.abs(x - marker.x);
                dx = Math.min(dx, world - dx);
                double dy = y - marker.y;
                double distance = dx * dx + dy * dy;
                if (distance < best) { best = distance; nearest = marker; }
            }
            if (nearest == null) result.add(new Marker(p, x, y));
            else nearest.nearbyCount++;
        }
        return result;
    }
}
