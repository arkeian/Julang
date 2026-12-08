package com.example.julang.rework.map;

import com.example.julang.rework.core.contracts.DesignTokenContract;
import com.example.julang.rework.design.JulangTokens;

import java.util.Objects;

/**
 * Resolved MapLibre style specification, overlay token colors, and mandatory attribution ([MAP006], [MAP007]).
 */
public final class MapStyleSpec {

    public final DesignTokenContract.ThemeVariant themeVariant;
    public final String styleUrl;
    public final String fallbackLabel;
    public final boolean darkMap;
    public final boolean highContrast;
    public final boolean simplifiedClutter;
    public final JulangTokens tokens;
    public final int routeLineColor;
    public final int routeCasingColor;
    public final int markerAccentColor;
    public final String mandatoryAttribution;
    public final boolean attributionRemovable;

    public MapStyleSpec(
            DesignTokenContract.ThemeVariant themeVariant,
            String styleUrl,
            String fallbackLabel,
            boolean darkMap,
            boolean highContrast,
            boolean simplifiedClutter,
            JulangTokens tokens,
            int routeLineColor,
            int routeCasingColor,
            int markerAccentColor,
            String mandatoryAttribution,
            boolean attributionRemovable) {
        this.themeVariant = Objects.requireNonNull(themeVariant, "themeVariant");
        this.styleUrl = Objects.requireNonNull(styleUrl, "styleUrl");
        this.fallbackLabel = Objects.requireNonNull(fallbackLabel, "fallbackLabel");
        this.darkMap = darkMap;
        this.highContrast = highContrast;
        this.simplifiedClutter = simplifiedClutter;
        this.tokens = Objects.requireNonNull(tokens, "tokens");
        this.routeLineColor = routeLineColor;
        this.routeCasingColor = routeCasingColor;
        this.markerAccentColor = markerAccentColor;
        this.mandatoryAttribution = Objects.requireNonNull(mandatoryAttribution, "mandatoryAttribution");
        this.attributionRemovable = attributionRemovable;
    }
}
