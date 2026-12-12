package com.example.julang.rework.settings;

import android.view.Gravity;

import androidx.appcompat.app.AppCompatDelegate;

import com.example.julang.rework.core.contracts.PreferencesContract;

/**
 * Computes concrete, observable UI & behavior adjustments from preferences and system settings.
 */
public final class AccessibilityEffectApplier {

    public static final int MIN_TOUCH_TARGET_DP = 48;
    public static final int LARGE_TOUCH_TARGET_DP = 56;

    public static final class AppliedProfile {
        public final float fontScaleMultiplier;
        public final int minTouchTargetDp;
        public final int rowVerticalPaddingDp;
        public final int primaryControlGravity;
        public final boolean reducedMotionEffective;
        public final boolean decorativeAnimationAllowed;
        public final boolean mascotVisible;
        public final boolean proactiveSnippetsAllowed;
        public final boolean hapticsAllowed;
        public final boolean soundAllowed;
        public final boolean boldText;
        public final boolean simplifiedMap;
        public final int appCompatNightMode;

        public AppliedProfile(
                float fontScaleMultiplier,
                int minTouchTargetDp,
                int rowVerticalPaddingDp,
                int primaryControlGravity,
                boolean reducedMotionEffective,
                boolean decorativeAnimationAllowed,
                boolean mascotVisible,
                boolean proactiveSnippetsAllowed,
                boolean hapticsAllowed,
                boolean soundAllowed,
                boolean boldText,
                boolean simplifiedMap,
                int appCompatNightMode) {
            this.fontScaleMultiplier = fontScaleMultiplier;
            this.minTouchTargetDp = minTouchTargetDp;
            this.rowVerticalPaddingDp = rowVerticalPaddingDp;
            this.primaryControlGravity = primaryControlGravity;
            this.reducedMotionEffective = reducedMotionEffective;
            this.decorativeAnimationAllowed = decorativeAnimationAllowed;
            this.mascotVisible = mascotVisible;
            this.proactiveSnippetsAllowed = proactiveSnippetsAllowed;
            this.hapticsAllowed = hapticsAllowed;
            this.soundAllowed = soundAllowed;
            this.boldText = boldText;
            this.simplifiedMap = simplifiedMap;
            this.appCompatNightMode = appCompatNightMode;
        }
    }

    private AccessibilityEffectApplier() {
    }

    public static AppliedProfile compute(
            PreferencesContract.PreferencesSnapshot snapshot,
            float systemAnimatorDurationScale) {
        return compute(snapshot, new SystemAccessibilitySnapshot(
                false, false, false, systemAnimatorDurationScale, 1.0f));
    }

    public static AppliedProfile compute(
            PreferencesContract.PreferencesSnapshot snapshot,
            SystemAccessibilitySnapshot sys) {
        PreferencesContract.PreferencesSnapshot s = snapshot == null
                ? PreferencesContract.PreferencesSnapshot.defaults() : snapshot;
        SystemAccessibilitySnapshot sysSnap = sys == null
                ? new SystemAccessibilitySnapshot(false, false, false, 1.0f, 1.0f)
                : sys;

        // SP already applies Android's system font scale.
        float fontScale = s.textScaleOverrideState == PreferencesContract.OverrideState.SYSTEM_DEFAULT
                ? 1.0f
                : Math.max(1.0f, Math.min(2.0f, s.textScalePercent / 100f));

        // Even under COMPACT density, touch targets never shrink below 48dp ([AX007], [AX021]).
        int minTargetDp = s.largerTouchTargets ? LARGE_TOUCH_TARGET_DP : MIN_TOUCH_TARGET_DP;
        int rowPadDp = s.density == PreferencesContract.Density.COMPACT ? 10 : 14;

        int gravity = s.handedness == PreferencesContract.Handedness.LEFT
                ? Gravity.START : Gravity.END;

        boolean systemAnimationsOff = sysSnap.animatorDurationScale <= 0f;
        boolean reducedMotion = s.reducedMotion || systemAnimationsOff;
        boolean decorativeAllowed = !reducedMotion && s.decorativeAnimationEnabled;

        int nightMode;
        if (s.themeMode == PreferencesContract.ThemeMode.LIGHT) {
            nightMode = AppCompatDelegate.MODE_NIGHT_NO;
        } else if (s.themeMode == PreferencesContract.ThemeMode.DARK) {
            nightMode = AppCompatDelegate.MODE_NIGHT_YES;
        } else {
            nightMode = AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM;
        }

        boolean effectiveBold = s.boldReadability || sysSnap.systemBoldText;

        return new AppliedProfile(
                fontScale,
                minTargetDp,
                rowPadDp,
                gravity,
                reducedMotion,
                decorativeAllowed,
                s.mascotFloatingEnabled,
                s.mascotFloatingEnabled && s.mascotProactiveSnippets,
                s.hapticsEnabled,
                s.soundFeedbackEnabled,
                effectiveBold,
                s.simplifiedMapStyle,
                nightMode);
    }

    public static void applyAppThemeMode(PreferencesContract.PreferencesSnapshot snapshot) {
        AppliedProfile profile = compute(snapshot, 1.0f);
        if (AppCompatDelegate.getDefaultNightMode() != profile.appCompatNightMode) {
            AppCompatDelegate.setDefaultNightMode(profile.appCompatNightMode);
        }
    }
}
