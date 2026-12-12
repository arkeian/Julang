package com.example.julang.rework.mascot;

import com.example.julang.rework.core.contracts.PlaceRef;
import com.example.julang.rework.core.contracts.PreferencesContract;
import com.example.julang.rework.core.fixtures.SyntheticFixtures;
import com.example.julang.rework.settings.JulangPreferencesStore;
import com.example.julang.rework.shell.ReworkTab;

import org.junit.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

public class CompanionControllerTest {

    private static final class MapBackend implements JulangPreferencesStore.KeyValueBackend {
        private final Map<String, Object> map = new HashMap<>();

        @Override public String getString(String key, String def) {
            Object v = map.get(key);
            return v instanceof String ? (String) v : def;
        }
        @Override public int getInt(String key, int def) {
            Object v = map.get(key);
            return v instanceof Integer ? (Integer) v : def;
        }
        @Override public boolean getBoolean(String key, boolean def) {
            Object v = map.get(key);
            return v instanceof Boolean ? (Boolean) v : def;
        }
        @Override public void putString(String key, String value) { map.put(key, value); }
        @Override public void putInt(String key, int value) { map.put(key, value); }
        @Override public void putBoolean(String key, boolean value) { map.put(key, value); }
        @Override public void clearAll() { map.clear(); }
    }

    @Test
    public void persistsLeftPlacementMuteDisableAndSuppressesObstructions() {
        JulangPreferencesStore store = new JulangPreferencesStore(new MapBackend(), new MapBackend());
        JulangCompanionController ctrl = new JulangCompanionController();
        ctrl.attachPreferencesStore(store);

        assertEquals(JulangCompanionController.EdgePlacement.BOTTOM_RIGHT, ctrl.snapshotUiState().edgePlacement);
        assertTrue(ctrl.snapshotUiState().shortcutVisible);

        ctrl.toggleLeftHandPlacement();
        assertEquals(JulangCompanionController.EdgePlacement.BOTTOM_LEFT, ctrl.snapshotUiState().edgePlacement);
        assertEquals(PreferencesContract.Handedness.LEFT, store.snapshot().handedness);

        PlaceRef prambanan = SyntheticFixtures.prambananPlace();
        CompanionSnippetCatalog.ContextualSnippet tip =
                CompanionSnippetCatalog.forContext(prambanan, null, false);
        assertFalse(tip.messageIndonesian.toLowerCase().contains("streak"));
        assertTrue(ctrl.offerSnippet(tip));
        assertFalse("Duplicate identical snippet should not re-trigger", ctrl.offerSnippet(tip));
        assertTrue(ctrl.snapshotUiState().snippetVisible);

        // Keyboard / dialog / active navigation hide shortcut cleanly ([L017], [L018])
        ctrl.setObstructionFlags(true, false, false);
        assertFalse(ctrl.snapshotUiState().shortcutVisible);
        ctrl.setObstructionFlags(false, false, true);
        assertFalse(ctrl.snapshotUiState().shortcutVisible);
        ctrl.setObstructionFlags(false, false, false);
        assertTrue(ctrl.snapshotUiState().shortcutVisible);

        ctrl.muteSnippets(true);
        assertFalse(store.snapshot().mascotProactiveSnippets);
        assertFalse(ctrl.snapshotUiState().snippetVisible);

        ctrl.disableCompanionPermanently();
        assertFalse(store.snapshot().mascotFloatingEnabled);
        assertFalse(ctrl.snapshotUiState().shortcutVisible);
    }

    @Test
    public void explicitReenableClearsSessionDismissal() {
        JulangPreferencesStore store = new JulangPreferencesStore(new MapBackend(), new MapBackend());
        JulangCompanionController controller = new JulangCompanionController();
        controller.attachPreferencesStore(store);
        controller.dismissForCurrentSession();
        assertFalse(controller.snapshotUiState().shortcutVisible);
        store.setMascotFloatingEnabled(false);
        controller.onPreferencesChanged(store.snapshot());
        store.setMascotFloatingEnabled(true);
        controller.onPreferencesChanged(store.snapshot());
        assertTrue(controller.snapshotUiState().shortcutVisible);
    }

    @Test
    public void persistedMuteCanBeReenabledInSettings() {
        JulangPreferencesStore store = new JulangPreferencesStore(new MapBackend(), new MapBackend());
        JulangCompanionController controller = new JulangCompanionController();
        controller.attachPreferencesStore(store);
        controller.muteSnippets(true);
        store.setMascotProactiveSnippets(true);
        controller.onPreferencesChanged(store.snapshot());
        assertTrue(controller.offerSnippet(CompanionSnippetCatalog.forContext(null, null, true)));
    }

    @Test
    public void buildsSharedAiTabDeepLinkMatchingContext() {
        CompanionAiSessionBridge bridge = new CompanionAiSessionBridge();
        AtomicReference<String> opened = new AtomicReference<>();
        bridge.launchSharedAi((link, seed) -> opened.set(link.toUriString()), null);
        assertEquals("julang://ai", opened.get());

        bridge.setActivePlaceContext(SyntheticFixtures.prambananPlace());
        bridge.bindSharedAiSessionId("ai_session_shared_01");
        assertEquals("ai_session_shared_01", bridge.getSharedAiSessionId());
        assertEquals(ReworkTab.AI, bridge.buildTargetDeepLink().getTab());
        assertEquals("prambanan", bridge.buildTargetDeepLink().getPlaceId());
        assertNotNull(CompanionSnippetCatalog.forContext(null, null, true).messageIndonesian);
    }
}
