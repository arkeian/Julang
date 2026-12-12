package com.example.julang.rework.settings;

import android.content.Context;
import android.content.SharedPreferences;

import com.example.julang.rework.core.contracts.PreferencesContract;
import com.example.julang.rework.core.contracts.PreferencesContract.Density;
import com.example.julang.rework.core.contracts.PreferencesContract.Handedness;
import com.example.julang.rework.core.contracts.PreferencesContract.OverrideState;
import com.example.julang.rework.core.contracts.PreferencesContract.PreferenceObserver;
import com.example.julang.rework.core.contracts.PreferencesContract.PreferencesSnapshot;
import com.example.julang.rework.core.contracts.PreferencesContract.RouteAudioMode;
import com.example.julang.rework.core.contracts.PreferencesContract.ThemeMode;

import java.util.List;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Versioned, scope-isolated preferences store separating device settings from per-account settings ([AX022]).
 */
public final class JulangPreferencesStore implements PreferencesContract.PreferencesStore {

    public static final int CURRENT_SCHEMA_VERSION = 1;
    private static final String KEY_SCHEMA_VERSION = "rw_prefs_schema_version";
    private static final String KEY_THEME_MODE = "rw_theme_mode";
    private static final String KEY_THEME_OVERRIDE = "rw_theme_override";
    private static final String KEY_HIGH_CONTRAST = "rw_high_contrast";
    private static final String KEY_TEXT_SCALE = "rw_text_scale_percent";
    private static final String KEY_TEXT_SCALE_OVERRIDE = "rw_text_scale_override";
    private static final String KEY_BOLD_READABILITY = "rw_bold_readability";
    private static final String KEY_LARGER_TARGETS = "rw_larger_touch_targets";
    private static final String KEY_HANDEDNESS = "rw_handedness";
    private static final String KEY_REDUCED_MOTION = "rw_reduced_motion";
    private static final String KEY_REDUCED_MOTION_OVERRIDE = "rw_reduced_motion_override";
    private static final String KEY_DECORATIVE_ANIM = "rw_decorative_animation";
    private static final String KEY_MASCOT_FLOATING = "rw_mascot_floating";
    private static final String KEY_MASCOT_SNIPPETS = "rw_mascot_snippets";
    private static final String KEY_SOUND_FEEDBACK = "rw_sound_feedback";
    private static final String KEY_HAPTICS = "rw_haptics";
    private static final String KEY_ROUTE_AUDIO = "rw_route_audio";
    private static final String KEY_SIMPLIFIED_MAP = "rw_simplified_map";
    private static final String KEY_DENSITY = "rw_density";
    private static final String KEY_WIFI_ONLY = "rw_wifi_only_downloads";
    private static final String KEY_REMOTE_AI_CONSENT = "rw_remote_ai_consent";
    private static final String KEY_REMOTE_AI_CONSENT_EXPLICIT = "rw_remote_ai_consent_explicit";

    /**
     * Minimal storage abstraction allowing fast JVM tests alongside Android SharedPreferences.
     */
    public interface KeyValueBackend {
        String getString(String key, String defValue);
        int getInt(String key, int defValue);
        boolean getBoolean(String key, boolean defValue);
        void putString(String key, String value);
        void putInt(String key, int value);
        void putBoolean(String key, boolean value);
        void clearAll();
    }

    public static final class SharedPreferencesBackend implements KeyValueBackend {
        private final SharedPreferences prefs;

        public SharedPreferencesBackend(SharedPreferences prefs) {
            this.prefs = prefs;
        }

        @Override public String getString(String key, String defValue) { return prefs.getString(key, defValue); }
        @Override public int getInt(String key, int defValue) { return prefs.getInt(key, defValue); }
        @Override public boolean getBoolean(String key, boolean defValue) { return prefs.getBoolean(key, defValue); }
        @Override public void putString(String key, String value) { prefs.edit().putString(key, value).apply(); }
        @Override public void putInt(String key, int value) { prefs.edit().putInt(key, value).apply(); }
        @Override public void putBoolean(String key, boolean value) { prefs.edit().putBoolean(key, value).apply(); }
        @Override public void clearAll() { prefs.edit().clear().apply(); }
    }

    private final KeyValueBackend deviceBackend;
    private KeyValueBackend accountBackend;
    private final Function<String, KeyValueBackend> accountBackendFactory;
    private String accountUserId = "guest_local";
    private final List<PreferenceObserver> observers = new CopyOnWriteArrayList<>();

    public static JulangPreferencesStore create(Context context, String accountUserId) {
        return create(context, accountUserId, false);
    }

    public static JulangPreferencesStore create(
            Context context,
            String accountUserId,
            boolean remoteAiConsentDefault) {
        Context app = context.getApplicationContext();
        String safeAccount = (accountUserId == null || accountUserId.trim().isEmpty())
                ? "guest_local" : accountUserId.trim().replaceAll("[^a-zA-Z0-9_-]", "_");
        return new JulangPreferencesStore(
                new SharedPreferencesBackend(app.getSharedPreferences("rw_settings_device", Context.MODE_PRIVATE)),
                id -> new SharedPreferencesBackend(app.getSharedPreferences("rw_settings_account_" + id, Context.MODE_PRIVATE)),
                safeAccount);
    }

    public JulangPreferencesStore(KeyValueBackend deviceBackend, KeyValueBackend accountBackend) {
        this(deviceBackend, accountBackend, false);
    }

    public JulangPreferencesStore(
            KeyValueBackend deviceBackend,
            KeyValueBackend accountBackend,
            boolean remoteAiConsentDefault) {
        this.deviceBackend = deviceBackend;
        this.accountBackend = accountBackend;
        Map<String, KeyValueBackend> accounts = new HashMap<>();
        accounts.put(accountUserId, accountBackend);
        this.accountBackendFactory = id -> accounts.computeIfAbsent(id, ignored -> new MemoryBackend());
        migrateIfNeeded();
    }

    public JulangPreferencesStore(KeyValueBackend deviceBackend,
            Function<String, KeyValueBackend> accountBackendFactory, String accountUserId) {
        this.deviceBackend = deviceBackend;
        this.accountBackendFactory = accountBackendFactory;
        this.accountUserId = accountUserId;
        this.accountBackend = accountBackendFactory.apply(accountUserId);
        migrateIfNeeded();
    }

    private static final class MemoryBackend implements KeyValueBackend {
        private final Map<String, Object> values = new HashMap<>();
        @Override public String getString(String key, String fallback) { return (String) values.getOrDefault(key, fallback); }
        @Override public int getInt(String key, int fallback) { return (Integer) values.getOrDefault(key, fallback); }
        @Override public boolean getBoolean(String key, boolean fallback) { return (Boolean) values.getOrDefault(key, fallback); }
        @Override public void putString(String key, String value) { values.put(key, value); }
        @Override public void putInt(String key, int value) { values.put(key, value); }
        @Override public void putBoolean(String key, boolean value) { values.put(key, value); }
        @Override public void clearAll() { values.clear(); }
    }

    public synchronized void switchAccount(String userId) {
        String resolved = userId == null ? "guest_local" : userId;
        if (resolved.equals(accountUserId)) return;
        accountBackend = accountBackendFactory.apply(resolved);
        accountUserId = resolved;
        notifyObservers();
    }

    public synchronized void clearAccountPreferences(String userId) {
        accountBackendFactory.apply(userId).clearAll();
        if (userId.equals(accountUserId)) notifyObservers();
    }

    public synchronized void initializeRemoteAiConsent(boolean consented) {
        boolean storedWithTrueDefault = accountBackend.getBoolean(KEY_REMOTE_AI_CONSENT, true);
        boolean storedWithFalseDefault = accountBackend.getBoolean(KEY_REMOTE_AI_CONSENT, false);
        if (storedWithTrueDefault != storedWithFalseDefault) setRemoteAiConsent(consented);
    }

    private void migrateIfNeeded() {
        int storedVersion = deviceBackend.getInt(KEY_SCHEMA_VERSION, 0);
        if (storedVersion < CURRENT_SCHEMA_VERSION) {
            deviceBackend.putInt(KEY_SCHEMA_VERSION, CURRENT_SCHEMA_VERSION);
        }
    }

    public synchronized void switchAccountBackend(KeyValueBackend newAccountBackend) {
        this.accountBackend = newAccountBackend;
        notifyObservers();
    }

    @Override
    public synchronized PreferencesSnapshot snapshot() {
        PreferencesSnapshot def = PreferencesSnapshot.defaults();
        return new PreferencesSnapshot(
                deviceBackend.getInt(KEY_SCHEMA_VERSION, CURRENT_SCHEMA_VERSION),
                parseEnum(ThemeMode.class, deviceBackend.getString(KEY_THEME_MODE, def.themeMode.name()), def.themeMode),
                parseEnum(OverrideState.class, deviceBackend.getString(KEY_THEME_OVERRIDE, def.themeOverrideState.name()), def.themeOverrideState),
                deviceBackend.getBoolean(KEY_HIGH_CONTRAST, def.highContrast),
                clampScale(deviceBackend.getInt(KEY_TEXT_SCALE, def.textScalePercent)),
                parseEnum(OverrideState.class, deviceBackend.getString(KEY_TEXT_SCALE_OVERRIDE, def.textScaleOverrideState.name()), def.textScaleOverrideState),
                deviceBackend.getBoolean(KEY_BOLD_READABILITY, def.boldReadability),
                deviceBackend.getBoolean(KEY_LARGER_TARGETS, def.largerTouchTargets),
                parseEnum(Handedness.class, deviceBackend.getString(KEY_HANDEDNESS, def.handedness.name()), def.handedness),
                deviceBackend.getBoolean(KEY_REDUCED_MOTION, def.reducedMotion),
                parseEnum(OverrideState.class, deviceBackend.getString(KEY_REDUCED_MOTION_OVERRIDE, def.reducedMotionOverrideState.name()), def.reducedMotionOverrideState),
                deviceBackend.getBoolean(KEY_DECORATIVE_ANIM, def.decorativeAnimationEnabled),
                deviceBackend.getBoolean(KEY_MASCOT_FLOATING, def.mascotFloatingEnabled),
                deviceBackend.getBoolean(KEY_MASCOT_SNIPPETS, def.mascotProactiveSnippets),
                deviceBackend.getBoolean(KEY_SOUND_FEEDBACK, def.soundFeedbackEnabled),
                deviceBackend.getBoolean(KEY_HAPTICS, def.hapticsEnabled),
                parseEnum(RouteAudioMode.class, deviceBackend.getString(KEY_ROUTE_AUDIO, def.routeAudioMode.name()), def.routeAudioMode),
                deviceBackend.getBoolean(KEY_SIMPLIFIED_MAP, def.simplifiedMapStyle),
                parseEnum(Density.class, deviceBackend.getString(KEY_DENSITY, def.density.name()), def.density),
                deviceBackend.getBoolean(KEY_WIFI_ONLY, def.wifiOnlyDownloads),
                resolvedRemoteAiConsent());
    }

    private boolean resolvedRemoteAiConsent() {
        // Key configuration is not consent; preserve choices stored before the explicit marker existed.
        return accountBackend.getBoolean(KEY_REMOTE_AI_CONSENT, false);
    }

    public synchronized void setThemeMode(ThemeMode mode) {
        deviceBackend.putString(KEY_THEME_MODE, mode.name());
        deviceBackend.putString(KEY_THEME_OVERRIDE,
                mode == ThemeMode.SYSTEM ? OverrideState.SYSTEM_DEFAULT.name() : OverrideState.USER_OVERRIDE.name());
        notifyObservers();
    }

    public synchronized void setHighContrast(boolean enabled) {
        deviceBackend.putBoolean(KEY_HIGH_CONTRAST, enabled);
        notifyObservers();
    }

    public synchronized void setTextScalePercent(int percent, boolean userOverride) {
        deviceBackend.putInt(KEY_TEXT_SCALE, clampScale(percent));
        deviceBackend.putString(KEY_TEXT_SCALE_OVERRIDE,
                userOverride ? OverrideState.USER_OVERRIDE.name() : OverrideState.SYSTEM_DEFAULT.name());
        notifyObservers();
    }

    public synchronized void setBoldReadability(boolean enabled) {
        deviceBackend.putBoolean(KEY_BOLD_READABILITY, enabled);
        notifyObservers();
    }

    public synchronized void setLargerTouchTargets(boolean enabled) {
        deviceBackend.putBoolean(KEY_LARGER_TARGETS, enabled);
        notifyObservers();
    }

    public synchronized void setHandedness(Handedness handedness) {
        deviceBackend.putString(KEY_HANDEDNESS, handedness.name());
        notifyObservers();
    }

    public synchronized void setReducedMotion(boolean enabled, boolean userOverride) {
        deviceBackend.putBoolean(KEY_REDUCED_MOTION, enabled);
        deviceBackend.putString(KEY_REDUCED_MOTION_OVERRIDE,
                userOverride ? OverrideState.USER_OVERRIDE.name() : OverrideState.SYSTEM_DEFAULT.name());
        notifyObservers();
    }

    public synchronized void setDecorativeAnimationEnabled(boolean enabled) {
        deviceBackend.putBoolean(KEY_DECORATIVE_ANIM, enabled);
        notifyObservers();
    }

    public synchronized void setMascotFloatingEnabled(boolean enabled) {
        deviceBackend.putBoolean(KEY_MASCOT_FLOATING, enabled);
        notifyObservers();
    }

    public synchronized void setMascotProactiveSnippets(boolean enabled) {
        deviceBackend.putBoolean(KEY_MASCOT_SNIPPETS, enabled);
        notifyObservers();
    }

    public synchronized void setSoundFeedbackEnabled(boolean enabled) {
        deviceBackend.putBoolean(KEY_SOUND_FEEDBACK, enabled);
        notifyObservers();
    }

    public synchronized void setHapticsEnabled(boolean enabled) {
        deviceBackend.putBoolean(KEY_HAPTICS, enabled);
        notifyObservers();
    }

    public synchronized void setRouteAudioMode(RouteAudioMode mode) {
        deviceBackend.putString(KEY_ROUTE_AUDIO, mode.name());
        notifyObservers();
    }

    public synchronized void setSimplifiedMapStyle(boolean enabled) {
        deviceBackend.putBoolean(KEY_SIMPLIFIED_MAP, enabled);
        notifyObservers();
    }

    public synchronized void setDensity(Density density) {
        deviceBackend.putString(KEY_DENSITY, density.name());
        notifyObservers();
    }

    public synchronized void setWifiOnlyDownloads(boolean enabled) {
        deviceBackend.putBoolean(KEY_WIFI_ONLY, enabled);
        notifyObservers();
    }

    public synchronized void setRemoteAiConsent(boolean consented) {
        accountBackend.putBoolean(KEY_REMOTE_AI_CONSENT, consented);
        accountBackend.putBoolean(KEY_REMOTE_AI_CONSENT_EXPLICIT, true);
        notifyObservers();
    }

    @Override
    public synchronized void resetToSystemDefaults() {
        deviceBackend.clearAll();
        accountBackend.clearAll();
        deviceBackend.putInt(KEY_SCHEMA_VERSION, CURRENT_SCHEMA_VERSION);
        notifyObservers();
    }

    @Override
    public void addObserver(PreferenceObserver observer) {
        if (observer != null && !observers.contains(observer)) {
            observers.add(observer);
        }
    }

    @Override
    public void removeObserver(PreferenceObserver observer) {
        observers.remove(observer);
    }

    private void notifyObservers() {
        PreferencesSnapshot current = snapshot();
        for (PreferenceObserver observer : observers) {
            observer.onPreferencesChanged(current);
        }
    }

    private static int clampScale(int percent) {
        return Math.max(100, Math.min(200, percent));
    }

    private static <E extends Enum<E>> E parseEnum(Class<E> cls, String raw, E fallback) {
        if (raw == null) {
            return fallback;
        }
        try {
            return Enum.valueOf(cls, raw);
        } catch (IllegalArgumentException ignored) {
            return fallback;
        }
    }
}
