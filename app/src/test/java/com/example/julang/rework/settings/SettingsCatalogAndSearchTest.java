package com.example.julang.rework.settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.example.julang.rework.core.contracts.AppResult;
import com.example.julang.rework.core.contracts.PreferencesContract;

import org.junit.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Verifies grouped Settings categories, search filtering, and zero fake unbacked toggles ([AX003], [AX023]).
 */
public class SettingsCatalogAndSearchTest {

    @Test
    public void catalogCoversAllCategoriesWithoutFakeUnbackedToggles() {
        List<SettingsCatalog.Item> items = SettingsCatalog.build(
                PreferencesContract.PreferencesSnapshot.defaults(),
                new SettingsAdapterRegistry(),
                "Izin lokasi belum aktif");

        Set<SettingsCatalog.Category> categories = new HashSet<>();
        for (SettingsCatalog.Item item : items) {
            categories.add(item.category);
            if (!item.supportedNow) {
                assertEquals("Unconnected feature slots must be STATUS_ONLY, never fake toggles",
                        SettingsCatalog.ControlKind.STATUS_ONLY, item.controlKind);
            }
        }
        assertEquals(SettingsCatalog.Category.values().length, categories.size());
    }

    @Test
    public void companionCanBeReenabledFromLocalizedSettings() {
        for (String language : new String[]{"id", "en", "ms", "es", "fr", "nl"}) {
            List<SettingsCatalog.Item> items = SettingsCatalog.build(
                    PreferencesContract.PreferencesSnapshot.defaults(),
                    new SettingsAdapterRegistry(), "", null, language);
            SettingsCatalog.Item floating = null;
            SettingsCatalog.Item archive = null;
            for (SettingsCatalog.Item item : items) {
                if ("mascot_floating".equals(item.id)) floating = item;
                if ("legacy_conversations".equals(item.id)) archive = item;
            }
            assertTrue("Missing companion control for " + language, floating != null);
            assertEquals(SettingsCatalog.ControlKind.TOGGLE, floating.controlKind);
            assertTrue(floating.supportedNow);
            assertEquals(PreferencesContract.PreferencesSnapshot.defaults().mascotFloatingEnabled,
                    floating.toggleValue);
            assertFalse(floating.title.isEmpty());
            assertTrue("Missing local archive action for " + language, archive != null);
            assertEquals(SettingsCatalog.ControlKind.ACTION, archive.controlKind);
            assertEquals(SettingsCatalog.Category.DATA_OFFLINE, archive.category);
            assertTrue(archive.supportedNow);
        }
    }

    @Test
    public void searchFilterMatchesIndonesianKeywordsAndConnectsAdaptersWhenRegistered() {
        SettingsAdapterRegistry reg = new SettingsAdapterRegistry();
        reg.register(SettingsAdapterRegistry.AdapterSlot.ACCOUNT_SESSION,
                new SettingsAdapterRegistry.SettingsActionAdapter() {
                    @Override public String getStatusSummary() { return "Masuk sebagai Budi"; }
                    @Override public boolean isActionable() { return true; }
                    @Override public AppResult<String> invoke() { return AppResult.success("OK"); }
                });

        List<SettingsCatalog.Item> items = SettingsCatalog.build(
                PreferencesContract.PreferencesSnapshot.defaults(), reg, "");
        assertEquals(SettingsCatalog.ControlKind.ACTION, items.get(0).controlKind);
        assertTrue(items.get(0).supportedNow);

        List<SettingsSearchFilter.Row> filtered = SettingsSearchFilter.filterToRows(items, "kidal");
        assertEquals(2, filtered.size()); // 1 category header + 1 handedness row
        assertTrue(filtered.get(0).isHeader);
        assertFalse(filtered.get(1).isHeader);
        assertEquals("handedness", filtered.get(1).item.id);
    }
}
