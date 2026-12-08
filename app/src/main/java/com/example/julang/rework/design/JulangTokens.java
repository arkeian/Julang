package com.example.julang.rework.design;

import com.example.julang.rework.core.contracts.DesignTokenContract;

/**
 * Immutable semantic color & geometry tokens across Light, Dark, and High-Contrast variants.
 */
public final class JulangTokens {

    public final DesignTokenContract.ThemeVariant variant;
    public final int brandAnchor;
    public final int canvas;
    public final int surface;
    public final int surfaceElevated;
    public final int ink;
    public final int inkMuted;
    public final int outline;
    public final int outlineStrokeDp;
    public final int primary;
    public final int primaryLip;
    public final int onPrimary;
    public final int primaryContainer;
    public final int onPrimaryContainer;
    public final int warning;
    public final int onWarning;
    public final int error;
    public final int onError;
    public final int info;
    public final int onInfo;
    public final int focusRing;
    public final int disabledBg;
    public final int disabledInk;

    private JulangTokens(
            DesignTokenContract.ThemeVariant variant,
            int canvas,
            int surface,
            int surfaceElevated,
            int ink,
            int inkMuted,
            int outline,
            int outlineStrokeDp,
            int primary,
            int primaryLip,
            int onPrimary,
            int primaryContainer,
            int onPrimaryContainer,
            int warning,
            int onWarning,
            int error,
            int onError,
            int info,
            int onInfo,
            int focusRing,
            int disabledBg,
            int disabledInk) {
        this.variant = variant;
        this.brandAnchor = DesignTokenContract.BRAND_ANCHOR_HEX;
        this.canvas = canvas;
        this.surface = surface;
        this.surfaceElevated = surfaceElevated;
        this.ink = ink;
        this.inkMuted = inkMuted;
        this.outline = outline;
        this.outlineStrokeDp = outlineStrokeDp;
        this.primary = primary;
        this.primaryLip = primaryLip;
        this.onPrimary = onPrimary;
        this.primaryContainer = primaryContainer;
        this.onPrimaryContainer = onPrimaryContainer;
        this.warning = warning;
        this.onWarning = onWarning;
        this.error = error;
        this.onError = onError;
        this.info = info;
        this.onInfo = onInfo;
        this.focusRing = focusRing;
        this.disabledBg = disabledBg;
        this.disabledInk = disabledInk;
    }

    public static JulangTokens forVariant(DesignTokenContract.ThemeVariant variant) {
        switch (variant) {
            case DARK:
                return new JulangTokens(
                        DesignTokenContract.ThemeVariant.DARK,
                        0xFF0F1714, 0xFF17231E, 0xFF1F2F28,
                        0xFFEDF4F0, 0xFFA8BDB3, 0xFF2F453C, 1,
                        0xFF4CE09B, 0xFF22A86B, 0xFF002916,
                        0xFF0F462C, 0xFFC9FBE2,
                        0xFFF7B955, 0xFF2B1800,
                        0xFFFF9E94, 0xFF3D0502,
                        0xFF8CC2FF, 0xFF06254A,
                        0xFF8CC2FF, 0xFF23312B, 0xFF8CA197);
            case HIGH_CONTRAST_LIGHT:
                return new JulangTokens(
                        DesignTokenContract.ThemeVariant.HIGH_CONTRAST_LIGHT,
                        0xFFFFFFFF, 0xFFFFFFFF, 0xFFF2F5F3,
                        0xFF0D1512, 0xFF1E2E27, 0xFF1A2B24, 2,
                        0xFF005C33, 0xFF003D22, 0xFFFFFFFF,
                        0xFFCDEEE0, 0xFF042616,
                        0xFF734200, 0xFFFFFFFF,
                        0xFF8C160D, 0xFFFFFFFF,
                        0xFF0E44A3, 0xFFFFFFFF,
                        0xFF0A326E, 0xFFD9DFDB, 0xFF2E3833);
            case HIGH_CONTRAST_DARK:
                return new JulangTokens(
                        DesignTokenContract.ThemeVariant.HIGH_CONTRAST_DARK,
                        0xFF080D0B, 0xFF101915, 0xFF17241E,
                        0xFFFFFFFF, 0xFFDCE8E2, 0xFF9CC4B1, 2,
                        0xFF6BF2B3, 0xFF33C784, 0xFF080D0B,
                        0xFF0E472D, 0xFFE3FFF1,
                        0xFFFFD180, 0xFF080D0B,
                        0xFFFFB4AC, 0xFF080D0B,
                        0xFFA8D3FF, 0xFF080D0B,
                        0xFFFFFFFF, 0xFF1E2A24, 0xFFD0DED7);
            case LIGHT:
            default:
                return new JulangTokens(
                        DesignTokenContract.ThemeVariant.LIGHT,
                        0xFFF7F5EE, 0xFFFFFFFF, 0xFFF0EDE2,
                        0xFF13241D, 0xFF43574E, 0xFFC7D0C9, 1,
                        0xFF007A45, 0xFF005A32, 0xFFFFFFFF,
                        0xFFD4F3E3, 0xFF073B23,
                        0xFF8F5300, 0xFFFFFFFF,
                        0xFFB42318, 0xFFFFFFFF,
                        0xFF175CD3, 0xFFFFFFFF,
                        0xFF0F4C81, 0xFFE2E6E2, 0xFF48554F);
        }
    }
}
