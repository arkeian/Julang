package com.example.julang.rework.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import androidx.fragment.app.Fragment;

import com.example.julang.rework.core.contracts.PreferencesContract;
import com.example.julang.rework.shell.FeatureRegistry;
import com.example.julang.rework.shell.ReworkTab;

import org.junit.Test;

public class FeatureRegistryTest {

    @Test
    public void defaultsAllFiveTabsToExplicitDevPlaceholders() {
        FeatureRegistry registry = new FeatureRegistry();
        assertEquals(5, registry.snapshot().size());
        for (ReworkTab tab : ReworkTab.values()) {
            FeatureRegistry.Descriptor d = registry.descriptorFor(tab);
            assertTrue(d.developmentPlaceholder);
            assertTrue(d.statusLabelIndonesian.contains("Pratinjau pengembang"));
            assertNull(d.factory);
        }
    }

    @Test
    public void allowsFeatureRegistrationAndPreferencesStoreBinding() {
        FeatureRegistry registry = new FeatureRegistry();
        FeatureRegistry.ScreenFactory factory = link -> new Fragment();
        registry.registerFeature(ReworkTab.SETTINGS, "W01", "Pengaturan Julang", factory);

        FeatureRegistry.Descriptor d = registry.descriptorFor(ReworkTab.SETTINGS);
        assertFalse(d.developmentPlaceholder);
        assertEquals("W01", d.ownerPackage);
        assertSame(factory, d.factory);

        PreferencesContract.PreferencesStore store = new PreferencesContract.PreferencesStore() {
            @Override
            public PreferencesContract.PreferencesSnapshot snapshot() {
                return PreferencesContract.PreferencesSnapshot.defaults();
            }

            @Override
            public void resetToSystemDefaults() {
            }

            @Override
            public void addObserver(PreferencesContract.PreferenceObserver observer) {
            }

            @Override
            public void removeObserver(PreferencesContract.PreferenceObserver observer) {
            }
        };
        registry.setPreferencesStore(store);
        assertSame(store, registry.getPreferencesStore());
    }
}
