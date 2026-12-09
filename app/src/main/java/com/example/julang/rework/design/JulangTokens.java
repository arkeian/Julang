package com.example.julang.rework.design;

import com.example.julang.rework.core.contracts.DesignTokenContract;

/**
 * Immutable semantic color & geometry tokens across Light, Dark, and High-Contrast variants.
 * Neutral slate foundation (~90% screen area) paired with restrained Nusantara emerald & plumage accents.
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
    public final int accentAmber;
    public final int accentAmberSoft;
    public final int accentCoral;
    public final int accentCoralSoft;
    public final int accentIndigo;
    public final int accentIndigoSoft;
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
            int accentAmber,
            int accentAmberSoft,
            int accentCoral,
            int accentCoralSoft,
            int accentIndigo,
            int accentIndigoSoft,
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
        this.accentAmber = accentAmber;
        this.accentAmberSoft = accentAmberSoft;
        this.accentCoral = accentCoral;
        this.accentCoralSoft = accentCoralSoft;
        this.accentIndigo = accentIndigo;
        this.accentIndigoSoft = accentIndigoSoft;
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
                        0xFF111318, 0xFF191C23, 0xFF232833,
                        0xFFECEFF4, 0xFF9BA5B7, 0xFF2D3340, 1,
                        0xFF34B879, 0xFF228B5B, 0xFF061E13,
                        0xFF1A3128, 0xFFAEE8CA,
                        0xFFE5A93C, 0xFF2C2314,
                        0xFFF27983, 0xFF331B20,
                        0xFF79B0EB, 0xFF1A283A,
                        0xFFE5A93C, 0xFF241600,
                        0xFFF27983, 0xFF36070C,
                        0xFF79B0EB, 0xFF071F3A,
                        0xFF79B0EB, 0xFF222731, 0xFF949EB0);
            case HIGH_CONTRAST_LIGHT:
                return new JulangTokens(
                        DesignTokenContract.ThemeVariant.HIGH_CONTRAST_LIGHT,
                        0xFFFFFFFF, 0xFFFFFFFF, 0xFFF0F2F6,
                        0xFF0D1117, 0xFF2B3240, 0xFF1F2633, 2,
                        0xFF075E38, 0xFF044226, 0xFFFFFFFF,
                        0xFFD7F0E3, 0xFF042B1A,
                        0xFF734200, 0xFFFEF0D6,
                        0xFF8C1620, 0xFFFCE4E6,
                        0xFF0E4499, 0xFFE3ECFA,
                        0xFF734200, 0xFFFFFFFF,
                        0xFF8C1620, 0xFFFFFFFF,
                        0xFF0E4499, 0xFFFFFFFF,
                        0xFF0A326E, 0xFFDCE0E8, 0xFF242B38);
            case HIGH_CONTRAST_DARK:
                return new JulangTokens(
                        DesignTokenContract.ThemeVariant.HIGH_CONTRAST_DARK,
                        0xFF0A0C10, 0xFF13161D, 0xFF1C212C,
                        0xFFFFFFFF, 0xFFD8DEE9, 0xFFA2AEC2, 2,
                        0xFF5AD197, 0xFF2FA86E, 0xFF08140E,
                        0xFF143D2C, 0xFFE2FFF0,
                        0xFFFFCA66, 0xFF2A1D05,
                        0xFFFF9CA4, 0xFF380B10,
                        0xFF9AC7FA, 0xFF10243E,
                        0xFFFFCA66, 0xFF0A0C10,
                        0xFFFF9CA4, 0xFF0A0C10,
                        0xFF9AC7FA, 0xFF0A0C10,
                        0xFFFFFFFF, 0xFF1E232E, 0xFFC8D0DE);
            case LIGHT:
            default:
                return new JulangTokens(
                        DesignTokenContract.ThemeVariant.LIGHT,
                        0xFFF8F9FB, 0xFFFFFFFF, 0xFFF0F2F6,
                        0xFF161B22, 0xFF525D6E, 0xFFD8DEE9, 1,
                        0xFF0B7D4B, 0xFF085C37, 0xFFFFFFFF,
                        0xFFE5F4EC, 0xFF074228,
                        0xFF9A5B00, 0xFFFEF5E7,
                        0xFFC02A34, 0xFFFDECEE,
                        0xFF245EA6, 0xFFEAF1FA,
                        0xFF9A5B00, 0xFFFFFFFF,
                        0xFFC02A34, 0xFFFFFFFF,
                        0xFF245EA6, 0xFFFFFFFF,
                        0xFF1E56A0, 0xFFE6E9EF, 0xFF4A5362);
        }
    }
}
