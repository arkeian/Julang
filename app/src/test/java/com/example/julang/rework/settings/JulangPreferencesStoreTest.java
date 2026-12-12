package com.example.julang.rework.settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.example.julang.rework.core.contracts.PreferencesContract;

import org.junit.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Verifies persistence, system-default vs user-override semantics, account isolation,
 * observer notifications, and reset behavior ([AX022]).
 */
public class JulangPreferencesStoreTest {

    private static final class InMemoryBackend implements JulangPreferencesStore.KeyValueBackend {
        private final Map<String, Object> data = new HashMap<>();

        @Override public String getString(String key, String def) {
            Object v = data.get(key);
            return v instanceof String ? (String) v : def;
        }
        @Override public int getInt(String key, int def) {
            Object v = data.get(key);
            return v instanceof Integer ? (Integer) v : def;
        }
        @Override public boolean getBoolean(String key, boolean def) {
            Object v = data.get(key);
            return v instanceof Boolean ? (Boolean) v : def;
        }
        @Override public void putString(String key, String value) { data.put(key, value); }
        @Override public void putInt(String key, int value) { data.put(key, value); }
        @Override public void putBoolean(String key, boolean value) { data.put(key, value); }
        @Override public void clearAll() { data.clear(); }
    }

    @Test
    public void persistsOverridesNotifiesObserversAndResetsToDefaults() {
        InMemoryBackend device = new InMemoryBackend();
        InMemoryBackend accountA = new InMemoryBackend();
        InMemoryBackend accountB = new InMemoryBackend();

        JulangPreferencesStore store = new JulangPreferencesStore(device, accountA);
        AtomicInteger notifications = new AtomicInteger();
        store.addObserver(s -> notifications.incrementAndGet());

        PreferencesContract.PreferencesSnapshot initial = store.snapshot();
        assertEquals(PreferencesContract.ThemeMode.SYSTEM, initial.themeMode);
        assertEquals(PreferencesContract.OverrideState.SYSTEM_DEFAULT, initial.themeOverrideState);
        assertEquals(100, initial.textScalePercent);

        store.setThemeMode(PreferencesContract.ThemeMode.DARK);
        store.setTextScalePercent(250, true); // Clamped to 200
        store.setHandedness(PreferencesContract.Handedness.LEFT);
        store.setRemoteAiConsent(true);

        PreferencesContract.PreferencesSnapshot updated = store.snapshot();
        assertEquals(PreferencesContract.ThemeMode.DARK, updated.themeMode);
        assertEquals(PreferencesContract.OverrideState.USER_OVERRIDE, updated.themeOverrideState);
        assertEquals(200, updated.textScalePercent);
        assertEquals(PreferencesContract.Handedness.LEFT, updated.handedness);
        assertTrue(updated.remoteAiConsent);
        assertEquals(4, notifications.get());

        // Switching to Account B keeps device settings but isolates account remote AI consent
        store.switchAccountBackend(accountB);
        PreferencesContract.PreferencesSnapshot acctB = store.snapshot();
        assertEquals(PreferencesContract.ThemeMode.DARK, acctB.themeMode);
        assertFalse(acctB.remoteAiConsent);

        store.resetToSystemDefaults();
        PreferencesContract.PreferencesSnapshot reset = store.snapshot();
        assertEquals(PreferencesContract.ThemeMode.SYSTEM, reset.themeMode);
        assertEquals(PreferencesContract.OverrideState.SYSTEM_DEFAULT, reset.themeOverrideState);
        assertEquals(100, reset.textScalePercent);
        assertEquals(PreferencesContract.Handedness.RIGHT, reset.handedness);
    }

    @Test
    public void remoteAiConsentRequiresOptInEvenWhenKeyConfigured() {
        JulangPreferencesStore store = new JulangPreferencesStore(
                new InMemoryBackend(), new InMemoryBackend(), true);

        assertFalse(store.snapshot().remoteAiConsent);
        store.setRemoteAiConsent(true);
        assertTrue(store.snapshot().remoteAiConsent);

        store.setRemoteAiConsent(false);
        assertFalse(store.snapshot().remoteAiConsent);

        store.resetToSystemDefaults();
        assertFalse(store.snapshot().remoteAiConsent);
    }

    @Test
    public void consentMigrationPreservesChoicesWithoutExplicitMarker() {
        for (boolean previousChoice : new boolean[] {false, true}) {
            InMemoryBackend account = new InMemoryBackend();
            account.putBoolean("rw_remote_ai_consent", previousChoice);
            JulangPreferencesStore store = new JulangPreferencesStore(new InMemoryBackend(), account, true);
            assertEquals(previousChoice, store.snapshot().remoteAiConsent);
            store.switchAccountBackend(new InMemoryBackend());
            assertFalse(store.snapshot().remoteAiConsent);
            store.switchAccountBackend(account);
            assertEquals(previousChoice, store.snapshot().remoteAiConsent);
        }
    }
}
