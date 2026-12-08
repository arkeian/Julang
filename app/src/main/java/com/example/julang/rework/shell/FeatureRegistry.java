package com.example.julang.rework.shell;

import androidx.fragment.app.Fragment;

import com.example.julang.rework.core.contracts.PreferencesContract;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;

/**
 * Feature registration seam enabling W01-W08 screens to mount cleanly without concurrent MainActivity edits.
 */
public final class FeatureRegistry {

    public interface ScreenFactory {
        Fragment create(ReworkDeepLink initialDeepLink);
    }

    public static final class Descriptor {
        public final ReworkTab tab;
        public final String ownerPackage;
        public final boolean developmentPlaceholder;
        public final String statusLabelIndonesian;
        public final ScreenFactory factory;

        public Descriptor(
                ReworkTab tab,
                String ownerPackage,
                boolean developmentPlaceholder,
                String statusLabelIndonesian,
                ScreenFactory factory) {
            this.tab = Objects.requireNonNull(tab, "tab");
            this.ownerPackage = Objects.requireNonNull(ownerPackage, "ownerPackage");
            this.developmentPlaceholder = developmentPlaceholder;
            this.statusLabelIndonesian = Objects.requireNonNull(statusLabelIndonesian, "statusLabelIndonesian");
            this.factory = factory;
        }
    }

    private final Map<ReworkTab, Descriptor> descriptors = new EnumMap<>(ReworkTab.class);
    private PreferencesContract.PreferencesStore preferencesStore;

    public FeatureRegistry() {
        registerDefaultDevPlaceholders();
    }

    private void registerDefaultDevPlaceholders() {
        descriptors.put(ReworkTab.MAP, new Descriptor(
                ReworkTab.MAP, "W04", true, "Pratinjau pengembang (Peta)", null));
        descriptors.put(ReworkTab.DISCOVER, new Descriptor(
                ReworkTab.DISCOVER, "W05", true, "Pratinjau pengembang (Jelajah)", null));
        descriptors.put(ReworkTab.AI, new Descriptor(
                ReworkTab.AI, "W07", true, "Pratinjau pengembang (AI)", null));
        descriptors.put(ReworkTab.COMMUNITY, new Descriptor(
                ReworkTab.COMMUNITY, "W06", true, "Pratinjau pengembang (Diskusi)", null));
        descriptors.put(ReworkTab.SETTINGS, new Descriptor(
                ReworkTab.SETTINGS, "W01", true, "Pratinjau pengembang (Pengaturan)", null));
    }

    public synchronized void registerFeature(
            ReworkTab tab,
            String ownerPackage,
            String statusLabelIndonesian,
            ScreenFactory factory) {
        Objects.requireNonNull(factory, "factory");
        descriptors.put(tab, new Descriptor(tab, ownerPackage, false, statusLabelIndonesian, factory));
    }

    public synchronized Descriptor descriptorFor(ReworkTab tab) {
        return descriptors.get(Objects.requireNonNull(tab, "tab"));
    }

    public synchronized Map<ReworkTab, Descriptor> snapshot() {
        return Collections.unmodifiableMap(new EnumMap<>(descriptors));
    }

    public synchronized void setPreferencesStore(PreferencesContract.PreferencesStore store) {
        this.preferencesStore = store;
    }

    public synchronized PreferencesContract.PreferencesStore getPreferencesStore() {
        return preferencesStore;
    }
}
