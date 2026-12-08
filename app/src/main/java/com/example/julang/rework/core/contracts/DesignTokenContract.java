package com.example.julang.rework.core.contracts;

/**
 * Shared design token contract and WCAG 2.1 contrast calculation utilities.
 */
public final class DesignTokenContract {

    public static final String RESOURCE_PREFIX = "rw_design_";
    /** Mandatory Julang brand/environmental anchor (#009353). */
    public static final int BRAND_ANCHOR_HEX = 0xFF009353;
    public static final double WCAG_AA_NORMAL_TEXT = 4.5;
    public static final double WCAG_AA_LARGE_TEXT = 3.0;
    public static final double WCAG_HIGH_CONTRAST_TEXT = 7.0;

    private DesignTokenContract() {
    }

    public enum ThemeVariant {
        LIGHT,
        DARK,
        HIGH_CONTRAST_LIGHT,
        HIGH_CONTRAST_DARK
    }

    /**
     * Pure JVM WCAG 2.1 contrast math so every package can verify token contrast in unit tests.
     */
    public static final class ContrastMath {
        private ContrastMath() {
        }

        public static double relativeLuminance(int argb) {
            double r = linearize(((argb >> 16) & 0xFF) / 255.0);
            double g = linearize(((argb >> 8) & 0xFF) / 255.0);
            double b = linearize((argb & 0xFF) / 255.0);
            return 0.2126 * r + 0.7152 * g + 0.0722 * b;
        }

        private static double linearize(double srgb) {
            return srgb <= 0.04045 ? srgb / 12.92 : Math.pow((srgb + 0.055) / 1.055, 2.4);
        }

        public static double contrastRatio(int foregroundArgb, int backgroundArgb) {
            double l1 = relativeLuminance(foregroundArgb);
            double l2 = relativeLuminance(backgroundArgb);
            double lighter = Math.max(l1, l2);
            double darker = Math.min(l1, l2);
            return (lighter + 0.05) / (darker + 0.05);
        }
    }
}
