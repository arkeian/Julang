package com.example.julang.rework.map;

import com.example.julang.rework.core.contracts.DesignTokenContract;
import com.example.julang.rework.core.contracts.PreferencesContract;
import com.example.julang.rework.design.JulangThemeResolver;
import com.example.julang.rework.design.JulangTokens;

/**
 * Pure-Java map style resolver mapping PreferencesSnapshot to OpenFreeMap style URLs,
 * JulangTokens overlay colors, clutter simplification, and non-removable OSM attribution ([MAP006], [MAP007]).
 */
public final class MapStyleResolver {

    public static final String OPENFREEMAP_STYLE_LIGHT = "https://tiles.openfreemap.org/styles/liberty";
    public static final String OPENFREEMAP_STYLE_DARK = "https://tiles.openfreemap.org/styles/dark";
    public static final String MANDATORY_ATTRIBUTION = "© OpenStreetMap contributors · OpenFreeMap";

    private MapStyleResolver() {
    }

    public static MapStyleSpec resolve(
            PreferencesContract.PreferencesSnapshot prefs,
            boolean systemDark) {
        DesignTokenContract.ThemeVariant variant = JulangThemeResolver.resolveVariant(systemDark, prefs);
        JulangTokens tokens = JulangTokens.forVariant(variant);
        boolean isDark = variant == DesignTokenContract.ThemeVariant.DARK
                || variant == DesignTokenContract.ThemeVariant.HIGH_CONTRAST_DARK;
        boolean highContrast = variant == DesignTokenContract.ThemeVariant.HIGH_CONTRAST_LIGHT
                || variant == DesignTokenContract.ThemeVariant.HIGH_CONTRAST_DARK;
        boolean simplified = prefs != null && prefs.simplifiedMapStyle;

        String styleUrl = isDark ? OPENFREEMAP_STYLE_DARK : OPENFREEMAP_STYLE_LIGHT;
        String label = isDark
                ? (highContrast ? "Peta Gelap Kontras Tinggi" : "Peta Gelap")
                : (highContrast ? "Peta Terang Kontras Tinggi" : "Peta Terang");
        if (simplified) {
            label = label + " · Sederhana";
        }

        return new MapStyleSpec(
                variant,
                styleUrl,
                label,
                isDark,
                highContrast,
                simplified,
                tokens,
                tokens.primary,
                tokens.surface,
                tokens.primary,
                MANDATORY_ATTRIBUTION,
                false);
    }

    /**
     * Verifies required OSM + OpenFreeMap attribution text is intact and unobstructed ([MAP006]).
     */
    public static boolean isAttributionCompliant(String displayedText, boolean obscuredByControls) {
        if (obscuredByControls || displayedText == null) {
            return false;
        }
        return displayedText.contains("OpenStreetMap") && displayedText.contains("OpenFreeMap");
    }
}
