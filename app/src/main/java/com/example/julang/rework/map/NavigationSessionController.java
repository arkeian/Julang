package com.example.julang.rework.map;

import com.example.julang.rework.core.contracts.PreferencesContract;
import com.example.julang.rework.core.contracts.RouteRef;

import java.util.List;

/**
 * Turn-by-turn navigation state machine enforcing off-route recovery, audio/haptic cue gating,
 * and active-navigation suppression of decorative mascot events ([MAP012], [MAP019]–[MAP021]).
 */
public final class NavigationSessionController {

    public enum State {
        IDLE,
        PREVIEW,
        ACTIVE,
        OFF_ROUTE,
        ARRIVED,
        CANCELED,
        ERROR
    }

    public enum AudioCueLevel {
        NONE,
        ESSENTIAL_ALERT,
        FULL_GUIDANCE
    }

    public static final double OFF_ROUTE_THRESHOLD_METERS = 50.0;
    public static final double MANEUVER_ADVANCE_RADIUS_METERS = 35.0;
    public static final double ARRIVAL_RADIUS_METERS = 30.0;

    public static final class NavigationTick {
        public final State state;
        public final int maneuverIndex;
        public final RouteRef.Maneuver currentManeuver;
        public final double distanceFromRouteMeters;
        public final double distanceToDestinationMeters;
        public final boolean suppressDecorativeMascot;
        public final boolean rerouteRecommended;
        public final AudioCueLevel audioCueLevel;
        public final String spokenPrompt;
        public final boolean hapticPulse;
        public final String statusMessage;

        public NavigationTick(
                State state,
                int maneuverIndex,
                RouteRef.Maneuver currentManeuver,
                double distanceFromRouteMeters,
                double distanceToDestinationMeters,
                boolean suppressDecorativeMascot,
                boolean rerouteRecommended,
                AudioCueLevel audioCueLevel,
                String spokenPrompt,
                boolean hapticPulse,
                String statusMessage) {
            this.state = state;
            this.maneuverIndex = maneuverIndex;
            this.currentManeuver = currentManeuver;
            this.distanceFromRouteMeters = distanceFromRouteMeters;
            this.distanceToDestinationMeters = distanceToDestinationMeters;
            this.suppressDecorativeMascot = suppressDecorativeMascot;
            this.rerouteRecommended = rerouteRecommended;
            this.audioCueLevel = audioCueLevel;
            this.spokenPrompt = spokenPrompt;
            this.hapticPulse = hapticPulse;
            this.statusMessage = statusMessage;
        }
    }

    private State state = State.IDLE;
    private RouteRef activeRoute;
    private int maneuverIndex;
    private int completedStopCount;
    private int requiredStopCount;
    private String lastSpokenKey = "";

    public State getState() {
        return state;
    }

    public RouteRef getActiveRoute() {
        return activeRoute;
    }

    public int getCompletedStopCount() {
        return completedStopCount;
    }

    public int getManeuverIndex() {
        return maneuverIndex;
    }

    /**
     * Suppresses decorative AI mascot events whenever active turn-by-turn or off-route recovery runs ([MAP020]).
     */
    public boolean shouldSuppressDecorativeMascot() {
        return state == State.ACTIVE || state == State.OFF_ROUTE;
    }

    public NavigationTick startPreview(RouteRef route) {
        if (route == null || route.getGeometry().size() < 2) {
            state = State.ERROR;
            return new NavigationTick(state, 0, null, Double.NaN, Double.NaN,
                    false, false, AudioCueLevel.NONE, null, false,
                    "Rute tidak valid untuk pratinjau.");
        }
        this.activeRoute = route;
        this.maneuverIndex = 0;
        this.lastSpokenKey = "";
        this.state = State.PREVIEW;
        RouteRef.Maneuver first = route.getManeuvers().isEmpty() ? null : route.getManeuvers().get(0);
        return new NavigationTick(state, 0, first, 0.0, route.getDistanceMeters(),
                false, false, AudioCueLevel.NONE, null, false,
                "Pratinjau rute siap (" + MapGeoMath.formatDistanceIndonesian(route.getDistanceMeters()) + ").");
    }

    public NavigationTick startNavigation(
            RouteRef route,
            PreferencesContract.PreferencesSnapshot prefs) {
        if (route == null || route.getGeometry().size() < 2 || route.getManeuvers().isEmpty()) {
            state = State.ERROR;
            activeRoute = null;
            return new NavigationTick(state, 0, null, Double.NaN, Double.NaN,
                    false, false, AudioCueLevel.NONE, null, false,
                    "Tidak dapat memulai navigasi: petunjuk rute tidak tersedia.");
        }
        this.activeRoute = route;
        this.maneuverIndex = 0;
        this.completedStopCount = 0;
        this.requiredStopCount = 0;
        for (RouteRef.Maneuver maneuver : route.getManeuvers()) {
            if (maneuver.instructionId.startsWith("stop_leg_")) requiredStopCount++;
        }
        this.state = State.ACTIVE;
        RouteRef.Maneuver first = route.getManeuvers().isEmpty() ? null : route.getManeuvers().get(0);
        String instr = first != null ? first.instructionText : "Ikuti jalur menuju tujuan.";
        PreferencesContract.RouteAudioMode mode = prefs == null
                ? PreferencesContract.RouteAudioMode.ESSENTIAL_ALERTS
                : prefs.routeAudioMode;
        boolean haptics = prefs == null || prefs.hapticsEnabled;

        AudioCueLevel cueLevel = mode == PreferencesContract.RouteAudioMode.MUTE
                ? AudioCueLevel.NONE
                : (mode == PreferencesContract.RouteAudioMode.FULL_GUIDANCE
                        ? AudioCueLevel.FULL_GUIDANCE
                        : AudioCueLevel.ESSENTIAL_ALERT);
        String spoken = cueLevel == AudioCueLevel.NONE ? null : instr;
        lastSpokenKey = "start:0";
        return new NavigationTick(state, 0, first, 0.0, route.getDistanceMeters(),
                true, false, cueLevel, spoken, haptics,
                "Navigasi aktif. " + instr);
    }

    public NavigationTick onPositionUpdate(
            double lat,
            double lng,
            PreferencesContract.PreferencesSnapshot prefs) {
        if (state != State.ACTIVE && state != State.OFF_ROUTE) {
            return new NavigationTick(state, maneuverIndex, currentManeuver(), Double.NaN, Double.NaN,
                    false, false, AudioCueLevel.NONE, null, false,
                    "Navigasi belum aktif.");
        }
        if (activeRoute == null || !MapGeoMath.isValidCoordinate(lat, lng)) {
            AudioCueLevel cue = prefs != null && prefs.routeAudioMode == PreferencesContract.RouteAudioMode.MUTE
                    ? AudioCueLevel.NONE : AudioCueLevel.ESSENTIAL_ALERT;
            return new NavigationTick(state, maneuverIndex, currentManeuver(), Double.NaN, Double.NaN,
                    true, false, cue, cue == AudioCueLevel.NONE ? null : "Sinyal posisi tidak valid.",
                    false, "Sinyal koordinat tidak valid.");
        }

        List<RouteRef.LatLngPoint> geom = activeRoute.getGeometry();
        RouteRef.LatLngPoint dest = geom.get(geom.size() - 1);
        double distToDest = MapGeoMath.distanceMeters(lat, lng, dest.latitude, dest.longitude);
        double distFromRoute = MapGeoMath.distanceToPolylineMeters(lat, lng, geom);

        PreferencesContract.RouteAudioMode audioMode = prefs == null
                ? PreferencesContract.RouteAudioMode.ESSENTIAL_ALERTS
                : prefs.routeAudioMode;
        boolean hapticsEnabled = prefs == null || prefs.hapticsEnabled;

        if (distToDest <= ARRIVAL_RADIUS_METERS
                && completedStopCount >= requiredStopCount
                && maneuverIndex >= activeRoute.getManeuvers().size() - 2) {
            state = State.ARRIVED;
            String arrivalMsg = "Anda telah tiba di tujuan.";
            AudioCueLevel cue = audioMode == PreferencesContract.RouteAudioMode.MUTE
                    ? AudioCueLevel.NONE : AudioCueLevel.ESSENTIAL_ALERT;
            return new NavigationTick(state, maneuverIndex, currentManeuver(),
                    distFromRoute, distToDest, false, false, cue,
                    cue == AudioCueLevel.NONE ? null : arrivalMsg,
                    hapticsEnabled, arrivalMsg);
        }

        if (distFromRoute > OFF_ROUTE_THRESHOLD_METERS) {
            boolean newlyOffRoute = state != State.OFF_ROUTE;
            state = State.OFF_ROUTE;
            String offMsg = "Keluar dari jalur rute. Siapkan pencarian ulang rute.";
            AudioCueLevel cue = audioMode == PreferencesContract.RouteAudioMode.MUTE
                    ? AudioCueLevel.NONE : AudioCueLevel.ESSENTIAL_ALERT;
            String spoken = (cue != AudioCueLevel.NONE && newlyOffRoute) ? offMsg : null;
            return new NavigationTick(state, maneuverIndex, currentManeuver(),
                    distFromRoute, distToDest, true, true, cue, spoken,
                    hapticsEnabled && newlyOffRoute, offMsg);
        }

        state = State.ACTIVE;
        boolean maneuverChanged = advanceManeuverIfNeeded(lat, lng);
        RouteRef.Maneuver current = currentManeuver();
        String instr = current != null ? current.instructionText : "Lanjutkan mengikuti jalur.";
        String stepKey = "step:" + maneuverIndex;

        AudioCueLevel cue = AudioCueLevel.NONE;
        String spoken = null;
        if (audioMode == PreferencesContract.RouteAudioMode.FULL_GUIDANCE) {
            cue = AudioCueLevel.FULL_GUIDANCE;
            if (maneuverChanged || !stepKey.equals(lastSpokenKey)) {
                spoken = instr;
                lastSpokenKey = stepKey;
            }
        } else if (audioMode == PreferencesContract.RouteAudioMode.ESSENTIAL_ALERTS && maneuverChanged) {
            cue = AudioCueLevel.ESSENTIAL_ALERT;
            spoken = instr;
            lastSpokenKey = stepKey;
        }

        return new NavigationTick(state, maneuverIndex, current,
                distFromRoute, distToDest, true, false, cue, spoken,
                hapticsEnabled && maneuverChanged, instr);
    }

    public NavigationTick cancelNavigation() {
        state = State.CANCELED;
        activeRoute = null;
        maneuverIndex = 0;
        lastSpokenKey = "";
        return new NavigationTick(state, 0, null, Double.NaN, Double.NaN,
                false, false, AudioCueLevel.NONE, null, false,
                "Navigasi dibatalkan oleh pengguna.");
    }

    public NavigationTick stopNavigation() {
        state = State.IDLE;
        activeRoute = null;
        maneuverIndex = 0;
        lastSpokenKey = "";
        return new NavigationTick(state, 0, null, Double.NaN, Double.NaN,
                false, false, AudioCueLevel.NONE, null, false,
                "Navigasi dihentikan.");
    }

    private boolean advanceManeuverIfNeeded(double lat, double lng) {
        if (activeRoute == null) {
            return false;
        }
        java.util.List<RouteRef.Maneuver> mvs = activeRoute.getManeuvers();
        if (mvs.isEmpty() || maneuverIndex >= mvs.size() - 1) {
            return false;
        }
        RouteRef.Maneuver next = mvs.get(maneuverIndex + 1);
        double distToNext = MapGeoMath.distanceMeters(
                lat, lng, next.location.latitude, next.location.longitude);
        if (distToNext <= MANEUVER_ADVANCE_RADIUS_METERS) {
            maneuverIndex++;
            if (next.instructionId.startsWith("stop_leg_")) completedStopCount++;
            return true;
        }
        return false;
    }

    private RouteRef.Maneuver currentManeuver() {
        if (activeRoute == null || activeRoute.getManeuvers().isEmpty()) {
            return null;
        }
        int idx = Math.max(0, Math.min(maneuverIndex, activeRoute.getManeuvers().size() - 1));
        return activeRoute.getManeuvers().get(idx);
    }
}
