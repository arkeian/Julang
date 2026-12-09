package com.example.julang.rework.design;

import android.content.Context;

import com.example.julang.rework.core.contracts.DesignTokenContract;
import com.example.julang.rework.core.contracts.PreferencesContract;
import com.example.julang.rework.settings.SystemAccessibilitySnapshot;

/**
 * Resolves the active semantic token variant without mixing light/dark resources.
 */
public final class JulangThemeResolver {

    private JulangThemeResolver() {
    }

    public static DesignTokenContract.ThemeVariant resolveVariant(
            boolean systemDark,
            PreferencesContract.PreferencesSnapshot prefs) {
        return resolveVariant(systemDark, false, prefs);
    }

    public static DesignTokenContract.ThemeVariant resolveVariant(
            boolean systemDark,
            boolean systemHighContrast,
            PreferencesContract.PreferencesSnapshot prefs) {
        PreferencesContract.ThemeMode mode = prefs == null
                ? PreferencesContract.ThemeMode.SYSTEM
                : prefs.themeMode;
        boolean dark;
        if (mode == PreferencesContract.ThemeMode.DARK) {
            dark = true;
        } else if (mode == PreferencesContract.ThemeMode.LIGHT) {
            dark = false;
        } else {
            dark = systemDark;
        }
        boolean hc = (prefs != null && prefs.highContrast) || systemHighContrast;
        if (dark) {
            return hc
                    ? DesignTokenContract.ThemeVariant.HIGH_CONTRAST_DARK
                    : DesignTokenContract.ThemeVariant.DARK;
        }
        return hc
                ? DesignTokenContract.ThemeVariant.HIGH_CONTRAST_LIGHT
                : DesignTokenContract.ThemeVariant.LIGHT;
    }

    public static JulangTokens resolve(Context context, PreferencesContract.PreferencesSnapshot prefs) {
        SystemAccessibilitySnapshot sys = SystemAccessibilitySnapshot.capture(context);
        return JulangTokens.forVariant(resolveVariant(sys.systemDark, sys.systemHighContrast, prefs));
    }
}
