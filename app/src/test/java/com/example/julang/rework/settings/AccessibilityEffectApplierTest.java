package com.example.julang.rework.settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.view.Gravity;

import androidx.appcompat.app.AppCompatDelegate;

import com.example.julang.rework.core.contracts.PreferencesContract;

import org.junit.Test;

/**
 * Verifies every accessibility preference produces concrete, clamped observable profile behavior.
 */
public class AccessibilityEffectApplierTest {

    @Test
    public void computesFontScaleTouchTargetsHandednessAndReducedMotion() {
        PreferencesContract.PreferencesSnapshot prefs = new PreferencesContract.PreferencesSnapshot(
                1,
                PreferencesContract.ThemeMode.DARK,
                PreferencesContract.OverrideState.USER_OVERRIDE,
                true,
                200,
                PreferencesContract.OverrideState.USER_OVERRIDE,
                true,
                true,
                PreferencesContract.Handedness.LEFT,
                false,
                PreferencesContract.OverrideState.SYSTEM_DEFAULT,
                true,
                true,
                true,
                false,
                false,
                PreferencesContract.RouteAudioMode.MUTE,
                true,
                PreferencesContract.Density.COMPACT,
                true,
                false);

        // Even with system animations ON (1.0f), large target & left hand & 200% apply
        AccessibilityEffectApplier.AppliedProfile normalSys = AccessibilityEffectApplier.compute(prefs, 1.0f);
        assertEquals(2.0f, normalSys.fontScaleMultiplier, 0.001f);
        assertEquals(56, normalSys.minTouchTargetDp);
        assertEquals(Gravity.START, normalSys.primaryControlGravity);
        assertFalse(normalSys.reducedMotionEffective);
        assertTrue(normalSys.decorativeAnimationAllowed);
        assertFalse(normalSys.hapticsAllowed);
        assertFalse(normalSys.soundAllowed);
        assertTrue(normalSys.simplifiedMap);
        assertEquals(AppCompatDelegate.MODE_NIGHT_YES, normalSys.appCompatNightMode);

        // When system animator scale is 0.0f, reduced motion overrides decorative animations ([AX015])
        AccessibilityEffectApplier.AppliedProfile sysReduced = AccessibilityEffectApplier.compute(prefs, 0.0f);
        assertTrue(sysReduced.reducedMotionEffective);
        assertFalse(sysReduced.decorativeAnimationAllowed);

        // Compact density without largerTouchTargets STILL preserves >= 48dp minimum target ([AX007], [AX021])
        PreferencesContract.PreferencesSnapshot compactNormal = new PreferencesContract.PreferencesSnapshot(
                1,
                PreferencesContract.ThemeMode.LIGHT,
                PreferencesContract.OverrideState.USER_OVERRIDE,
                false,
                100,
                PreferencesContract.OverrideState.SYSTEM_DEFAULT,
                false,
                false,
                PreferencesContract.Handedness.RIGHT,
                true,
                PreferencesContract.OverrideState.USER_OVERRIDE,
                true,
                false,
                true,
                true,
                true,
                PreferencesContract.RouteAudioMode.FULL_GUIDANCE,
                false,
                PreferencesContract.Density.COMPACT,
                true,
                false);
        AccessibilityEffectApplier.AppliedProfile compactProfile = AccessibilityEffectApplier.compute(compactNormal, 1.0f);
        assertEquals(48, compactProfile.minTouchTargetDp);
        assertEquals(Gravity.END, compactProfile.primaryControlGravity);
        assertFalse(compactProfile.mascotVisible);
        assertFalse(compactProfile.proactiveSnippetsAllowed);
        assertTrue(compactProfile.soundAllowed);
        assertTrue(compactProfile.hapticsAllowed);
    }
}
