package com.example.julang.rework.core.contracts;

/**
 * Typed preference keys, scopes, system-default vs override semantics, and observable store seam.
 */
public final class PreferencesContract {

    private PreferencesContract() {
    }

    public enum Scope {
        DEVICE,
        ACCOUNT
    }

    public enum OverrideState {
        SYSTEM_DEFAULT,
        USER_OVERRIDE
    }

    public enum ThemeMode {
        SYSTEM,
        LIGHT,
        DARK
    }

    public enum Handedness {
        RIGHT,
        LEFT
    }

    public enum Density {
        COMFORTABLE,
        COMPACT
    }

    public enum RouteAudioMode {
        MUTE,
        ESSENTIAL_ALERTS,
        FULL_GUIDANCE
    }

    public enum PreferenceKey {
        THEME_MODE("theme_mode", Scope.DEVICE),
        HIGH_CONTRAST("high_contrast", Scope.DEVICE),
        TEXT_SCALE_PERCENT("text_scale_percent", Scope.DEVICE),
        BOLD_READABILITY("bold_readability", Scope.DEVICE),
        LARGER_TOUCH_TARGETS("larger_touch_targets", Scope.DEVICE),
        HANDEDNESS("handedness", Scope.DEVICE),
        REDUCED_MOTION("reduced_motion", Scope.DEVICE),
        DECORATIVE_ANIMATION_ENABLED("decorative_animation_enabled", Scope.DEVICE),
        MASCOT_FLOATING_ENABLED("mascot_floating_enabled", Scope.DEVICE),
        MASCOT_PROACTIVE_SNIPPETS("mascot_proactive_snippets", Scope.DEVICE),
        SOUND_FEEDBACK_ENABLED("sound_feedback_enabled", Scope.DEVICE),
        HAPTICS_ENABLED("haptics_enabled", Scope.DEVICE),
        ROUTE_AUDIO_MODE("route_audio_mode", Scope.DEVICE),
        SIMPLIFIED_MAP_STYLE("simplified_map_style", Scope.DEVICE),
        DENSITY("density", Scope.DEVICE),
        WIFI_ONLY_DOWNLOADS("wifi_only_downloads", Scope.DEVICE),
        REMOTE_AI_CONSENT("remote_ai_consent", Scope.ACCOUNT);

        public final String key;
        public final Scope scope;

        PreferenceKey(String key, Scope scope) {
            this.key = key;
            this.scope = scope;
        }
    }

    /**
     * Immutable preference snapshot consumed by design, mascot, map, AI, and download packages.
     */
    public static final class PreferencesSnapshot {
        public final int schemaVersion;
        public final ThemeMode themeMode;
        public final OverrideState themeOverrideState;
        public final boolean highContrast;
        public final int textScalePercent;
        public final OverrideState textScaleOverrideState;
        public final boolean boldReadability;
        public final boolean largerTouchTargets;
        public final Handedness handedness;
        public final boolean reducedMotion;
        public final OverrideState reducedMotionOverrideState;
        public final boolean decorativeAnimationEnabled;
        public final boolean mascotFloatingEnabled;
        public final boolean mascotProactiveSnippets;
        public final boolean soundFeedbackEnabled;
        public final boolean hapticsEnabled;
        public final RouteAudioMode routeAudioMode;
        public final boolean simplifiedMapStyle;
        public final Density density;
        public final boolean wifiOnlyDownloads;
        public final boolean remoteAiConsent;

        public PreferencesSnapshot(
                int schemaVersion,
                ThemeMode themeMode,
                OverrideState themeOverrideState,
                boolean highContrast,
                int textScalePercent,
                OverrideState textScaleOverrideState,
                boolean boldReadability,
                boolean largerTouchTargets,
                Handedness handedness,
                boolean reducedMotion,
                OverrideState reducedMotionOverrideState,
                boolean decorativeAnimationEnabled,
                boolean mascotFloatingEnabled,
                boolean mascotProactiveSnippets,
                boolean soundFeedbackEnabled,
                boolean hapticsEnabled,
                RouteAudioMode routeAudioMode,
                boolean simplifiedMapStyle,
                Density density,
                boolean wifiOnlyDownloads,
                boolean remoteAiConsent) {
            this.schemaVersion = schemaVersion;
            this.themeMode = themeMode;
            this.themeOverrideState = themeOverrideState;
            this.highContrast = highContrast;
            this.textScalePercent = Math.max(100, Math.min(200, textScalePercent));
            this.textScaleOverrideState = textScaleOverrideState;
            this.boldReadability = boldReadability;
            this.largerTouchTargets = largerTouchTargets;
            this.handedness = handedness;
            this.reducedMotion = reducedMotion;
            this.reducedMotionOverrideState = reducedMotionOverrideState;
            this.decorativeAnimationEnabled = decorativeAnimationEnabled;
            this.mascotFloatingEnabled = mascotFloatingEnabled;
            this.mascotProactiveSnippets = mascotProactiveSnippets;
            this.soundFeedbackEnabled = soundFeedbackEnabled;
            this.hapticsEnabled = hapticsEnabled;
            this.routeAudioMode = routeAudioMode;
            this.simplifiedMapStyle = simplifiedMapStyle;
            this.density = density;
            this.wifiOnlyDownloads = wifiOnlyDownloads;
            this.remoteAiConsent = remoteAiConsent;
        }

        public static PreferencesSnapshot defaults() {
            return new PreferencesSnapshot(
                    1,
                    ThemeMode.SYSTEM,
                    OverrideState.SYSTEM_DEFAULT,
                    false,
                    100,
                    OverrideState.SYSTEM_DEFAULT,
                    false,
                    false,
                    Handedness.RIGHT,
                    false,
                    OverrideState.SYSTEM_DEFAULT,
                    true,
                    true,
                    true,
                    true,
                    true,
                    RouteAudioMode.ESSENTIAL_ALERTS,
                    false,
                    Density.COMFORTABLE,
                    true,
                    false);
        }
    }

    public interface PreferenceObserver {
        void onPreferencesChanged(PreferencesSnapshot snapshot);
    }

    public interface PreferencesStore {
        PreferencesSnapshot snapshot();
        void resetToSystemDefaults();
        void addObserver(PreferenceObserver observer);
        void removeObserver(PreferenceObserver observer);
    }
}
