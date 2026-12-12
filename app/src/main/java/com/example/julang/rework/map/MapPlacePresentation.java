package com.example.julang.rework.map;

import com.example.julang.R;

/** Shared category symbols; green identifies a place, never data verification or an open business. */
public final class MapPlacePresentation {
    private MapPlacePresentation() { }
    public static int color(String category) { return 0xFF0B7D4B; }
    public static int icon(String category) {
        if ("Candi".equals(category)) return R.drawable.ic_temple;
        if ("Masjid".equals(category)) return R.drawable.ic_mosque;
        if ("Desa Adat".equals(category)) return R.drawable.ic_village;
        if ("Keraton".equals(category) || "Situs".equals(category)) return R.drawable.ic_monument;
        return R.drawable.rw_design_ic_nav_map_outline;
    }
}
