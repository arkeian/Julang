package com.example.julang.rework.settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.example.julang.rework.core.contracts.DesignTokenContract;
import com.example.julang.rework.core.contracts.PreferencesContract;
import com.example.julang.rework.design.JulangThemeResolver;

import org.junit.Test;

import java.util.List;

/**
 * Verifies OS accessibility synchronization, high-contrast theme propagation, and Settings language support.
 */
public class SystemAccessibilityAndLocaleTest {

    @Test
    public void systemHighContrastPropagatesIntoThemeResolution() {
        PreferencesContract.PreferencesSnapshot defaults = PreferencesContract.PreferencesSnapshot.defaults();
        assertEquals(DesignTokenContract.ThemeVariant.HIGH_CONTRAST_LIGHT,
                JulangThemeResolver.resolveVariant(false, true, defaults));
        assertEquals(DesignTokenContract.ThemeVariant.HIGH_CONTRAST_DARK,
                JulangThemeResolver.resolveVariant(true, true, defaults));
    }

    @Test
    public void systemFontWeightAndFontScalePropagateWhenNotOverridden() {
        PreferencesContract.PreferencesSnapshot defaults = PreferencesContract.PreferencesSnapshot.defaults();
        SystemAccessibilitySnapshot sys = new SystemAccessibilitySnapshot(true, false, true, 0f, 1.35f);

        AccessibilityEffectApplier.AppliedProfile profile = AccessibilityEffectApplier.compute(defaults, sys);
        // TextView SP already follows the system font scale.
        assertEquals(1.0f, profile.fontScaleMultiplier, 0.001f);
        assertTrue(profile.boldText);
        assertTrue(profile.reducedMotionEffective);
        assertFalse(profile.decorativeAnimationAllowed);
    }

    @Test
    public void settingsCatalogIncludesLanguageRowAndLocalizedCategories() {
        List<SettingsCatalog.Item> items = SettingsCatalog.build(
                PreferencesContract.PreferencesSnapshot.defaults(),
                new SettingsAdapterRegistry(),
                "",
                null,
                "en");

        assertEquals("account_session", items.get(0).id);
        boolean foundLang = false;
        for (SettingsCatalog.Item item : items) {
            if ("app_language".equals(item.id)) {
                foundLang = true;
                assertEquals(SettingsCatalog.ControlKind.CHOICE, item.controlKind);
                assertEquals("English", item.statusBadge);
            }
        }
        assertTrue(foundLang);
        assertEquals("Appearance & Language", SettingsCatalog.Category.APPEARANCE.localizedTitle("en"));
        assertEquals("Weergave & taal", SettingsCatalog.Category.APPEARANCE.localizedTitle("nl"));
    }
}
