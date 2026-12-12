package com.example.julang.rework.mascot;

import com.example.julang.rework.core.contracts.PreferencesContract;
import com.example.julang.rework.settings.JulangPreferencesStore;

/**
 * Pure-Java controller for the floating circular companion shortcut ([L013]-[L020]).
 * Handles left/right placement, dismiss/mute/disable persistence, obstruction hiding
 * (keyboard, dialog, active turn-by-turn navigation), and snippet suppression.
 */
public final class JulangCompanionController {

    public enum EdgePlacement {
        BOTTOM_RIGHT,
        BOTTOM_LEFT
    }

    public static final class UiState {
        public final boolean shortcutVisible;
        public final boolean snippetVisible;
        public final String snippetText;
        public final EdgePlacement edgePlacement;
        public final boolean animated;

        public UiState(
                boolean shortcutVisible,
                boolean snippetVisible,
                String snippetText,
                EdgePlacement edgePlacement,
                boolean animated) {
            this.shortcutVisible = shortcutVisible;
            this.snippetVisible = snippetVisible;
            this.snippetText = snippetText;
            this.edgePlacement = edgePlacement;
            this.animated = animated;
        }
    }

    private PreferencesContract.PreferencesSnapshot prefs = PreferencesContract.PreferencesSnapshot.defaults();
    private JulangPreferencesStore writableStore;

    private boolean keyboardOpen;
    private boolean blockingDialogOpen;
    private boolean activeNavigation;
    private boolean dismissedForSession;
    private boolean muted;

    private String lastSnippetId;
    private String currentSnippetText;

    public synchronized void attachPreferencesStore(JulangPreferencesStore store) {
        this.writableStore = store;
        if (store != null) {
            this.prefs = store.snapshot();
        }
    }

    public synchronized void onPreferencesChanged(PreferencesContract.PreferencesSnapshot snapshot) {
        PreferencesContract.PreferencesSnapshot next = snapshot == null
                ? PreferencesContract.PreferencesSnapshot.defaults() : snapshot;
        if (!prefs.mascotFloatingEnabled && next.mascotFloatingEnabled) dismissedForSession = false;
        this.prefs = next;
    }

    public synchronized void setObstructionFlags(
            boolean keyboardOpen,
            boolean blockingDialogOpen,
            boolean activeNavigation) {
        this.keyboardOpen = keyboardOpen;
        this.blockingDialogOpen = blockingDialogOpen;
        this.activeNavigation = activeNavigation;
    }

    public synchronized boolean offerSnippet(CompanionSnippetCatalog.ContextualSnippet snippet) {
        if (snippet == null || activeNavigation || muted || !prefs.mascotProactiveSnippets
                || !prefs.mascotFloatingEnabled || dismissedForSession) {
            return false;
        }
        if (snippet.snippetId.equals(lastSnippetId)) {
            return false;
        }
        this.lastSnippetId = snippet.snippetId;
        this.currentSnippetText = snippet.messageIndonesian;
        return true;
    }

    public synchronized void dismissSnippetOnly() {
        this.currentSnippetText = null;
    }

    public synchronized void dismissForCurrentSession() {
        this.dismissedForSession = true;
        this.currentSnippetText = null;
    }

    public synchronized void muteSnippets(boolean persist) {
        this.muted = !persist || writableStore == null;
        this.currentSnippetText = null;
        if (persist && writableStore != null) {
            writableStore.setMascotProactiveSnippets(false);
            this.prefs = writableStore.snapshot();
        }
    }

    public synchronized void disableCompanionPermanently() {
        this.currentSnippetText = null;
        if (writableStore != null) {
            writableStore.setMascotFloatingEnabled(false);
            this.prefs = writableStore.snapshot();
        }
    }

    public synchronized void toggleLeftHandPlacement() {
        PreferencesContract.Handedness next = prefs.handedness == PreferencesContract.Handedness.LEFT
                ? PreferencesContract.Handedness.RIGHT : PreferencesContract.Handedness.LEFT;
        if (writableStore != null) {
            writableStore.setHandedness(next);
            this.prefs = writableStore.snapshot();
        }
    }

    public synchronized UiState snapshotUiState() {
        boolean visible = prefs.mascotFloatingEnabled
                && !dismissedForSession
                && !keyboardOpen
                && !blockingDialogOpen;
        // During active navigation, hide nonessential floating companion & suggestions ([L018], [MAP020])
        if (activeNavigation) {
            visible = false;
        }
        boolean showSnippet = visible
                && prefs.mascotProactiveSnippets
                && !muted
                && currentSnippetText != null
                && !currentSnippetText.trim().isEmpty();
        EdgePlacement edge = prefs.handedness == PreferencesContract.Handedness.LEFT
                ? EdgePlacement.BOTTOM_LEFT : EdgePlacement.BOTTOM_RIGHT;
        boolean anim = !prefs.reducedMotion && prefs.decorativeAnimationEnabled;
        return new UiState(visible, showSnippet, showSnippet ? currentSnippetText : null, edge, anim);
    }
}
