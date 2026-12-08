package com.example.julang.rework.design;

import android.content.Context;
import android.content.res.Configuration;

import com.example.julang.rework.core.contracts.DesignTokenContract;
import com.example.julang.rework.core.contracts.PreferencesContract;

/**
 * Resolves the active semantic token variant without mixing light/dark resources.
 */
public final class JulangThemeResolver {

    private JulangThemeResolver() {
    }

    public static DesignTokenContract.ThemeVariant resolveVariant(
            boolean systemDark,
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
        boolean hc = prefs != null && prefs.highContrast;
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
        int nightMask = context.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK;
        boolean systemDark = nightMask == Configuration.UI_MODE_NIGHT_YES;
        return JulangTokens.forVariant(resolveVariant(systemDark, prefs));
    }
}
