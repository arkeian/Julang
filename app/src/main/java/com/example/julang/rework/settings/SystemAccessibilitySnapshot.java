package com.example.julang.rework.settings;

import android.app.UiModeManager;
import android.content.Context;
import android.content.res.Configuration;
import android.os.Build;
import android.provider.Settings;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Captures native Android system display and accessibility state (dark mode, high-contrast
 * text/UI, bold font weight adjustment, animator duration scale, and font scale) so Julang
 * adapts seamlessly to device-level user settings.
 */
public final class SystemAccessibilitySnapshot {

    public final boolean systemDark;
    public final boolean systemHighContrast;
    public final boolean systemBoldText;
    public final float animatorDurationScale;
    public final float systemFontScale;

    public SystemAccessibilitySnapshot(
            boolean systemDark,
            boolean systemHighContrast,
            boolean systemBoldText,
            float animatorDurationScale,
            float systemFontScale) {
        this.systemDark = systemDark;
        this.systemHighContrast = systemHighContrast;
        this.systemBoldText = systemBoldText;
        this.animatorDurationScale = animatorDurationScale;
        this.systemFontScale = Math.max(1.0f, Math.min(2.0f, systemFontScale));
    }

    @NonNull
    public static SystemAccessibilitySnapshot capture(@Nullable Context context) {
        if (context == null) {
            return new SystemAccessibilitySnapshot(false, false, false, 1.0f, 1.0f);
        }
        Configuration cfg = context.getResources().getConfiguration();
        boolean dark = (cfg.uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        boolean bold = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && cfg.fontWeightAdjustment >= 300;
        boolean highContrast = false;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            UiModeManager um = (UiModeManager) context.getSystemService(Context.UI_MODE_SERVICE);
            if (um != null) {
                highContrast = um.getContrast() >= 0.5f;
            }
        }
        float animScale = 1.0f;
        try {
            animScale = Settings.Global.getFloat(
                    context.getContentResolver(), Settings.Global.ANIMATOR_DURATION_SCALE, 1.0f);
        } catch (Exception ignored) {
            animScale = 1.0f;
        }
        float fScale = cfg.fontScale > 0f ? cfg.fontScale : 1.0f;
        return new SystemAccessibilitySnapshot(dark, highContrast, bold, animScale, fScale);
    }
}
