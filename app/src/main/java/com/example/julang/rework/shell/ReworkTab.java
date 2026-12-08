package com.example.julang.rework.shell;

/**
 * Target five primary destinations for Julang rework ([D014]).
 */
public enum ReworkTab {
    MAP("map", "Peta", 0),
    DISCOVER("discover", "Jelajah", 1),
    AI("ai", "AI", 2),
    COMMUNITY("community", "Diskusi", 3),
    SETTINGS("settings", "Pengaturan", 4);

    public final String routeSegment;
    public final String labelIndonesian;
    public final int tabIndex;

    ReworkTab(String routeSegment, String labelIndonesian, int tabIndex) {
        this.routeSegment = routeSegment;
        this.labelIndonesian = labelIndonesian;
        this.tabIndex = tabIndex;
    }

    public static ReworkTab fromRouteSegment(String segment) {
        if (segment == null) {
            return null;
        }
        for (ReworkTab tab : values()) {
            if (tab.routeSegment.equals(segment)) {
                return tab;
            }
        }
        return null;
    }
}
