package com.example.julang.rework.w09;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.view.Gravity;

import com.example.julang.rework.ai.AiModels;
import com.example.julang.rework.ai.JulangAiSessionController;
import com.example.julang.rework.ai.LocalCatalogSourceAdapter;
import com.example.julang.rework.ai.RetrievalOnlyGroundedProvider;
import com.example.julang.rework.core.contracts.AccountRef;
import com.example.julang.rework.core.contracts.DesignTokenContract;
import com.example.julang.rework.core.contracts.PreferencesContract;
import com.example.julang.rework.core.contracts.SourceRef;
import com.example.julang.rework.design.JulangTokens;
import com.example.julang.rework.mascot.CompanionAiSessionBridge;
import com.example.julang.rework.places.CanonicalPlaceRepository;
import com.example.julang.rework.settings.AccessibilityEffectApplier;
import com.example.julang.rework.settings.JulangPreferencesStore;

import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * W09 whole-product JVM verification covering overlapping Settings toggles,
 * WCAG contrast across extreme combinations, and adversarial/out-of-domain AI inputs.
 */
public class W09SettingsAndAdversarialTest {

    private static final class MemoryKvBackend implements JulangPreferencesStore.KeyValueBackend {
        private final Map<String, Object> map = new HashMap<>();

        @Override public String getString(String key, String defValue) {
            Object v = map.get(key);
            return v instanceof String ? (String) v : defValue;
        }
        @Override public int getInt(String key, int defValue) {
            Object v = map.get(key);
            return v instanceof Integer ? (Integer) v : defValue;
        }
        @Override public boolean getBoolean(String key, boolean defValue) {
            Object v = map.get(key);
            return v instanceof Boolean ? (Boolean) v : defValue;
        }
        @Override public void putString(String key, String value) { map.put(key, value); }
        @Override public void putInt(String key, int value) { map.put(key, value); }
        @Override public void putBoolean(String key, boolean value) { map.put(key, value); }
        @Override public void clearAll() { map.clear(); }
    }

    private static File resolveFile(String relFromRoot) {
        File direct = new File(relFromRoot);
        if (direct.isFile()) return direct;
        File parent = new File("..", relFromRoot);
        if (parent.isFile()) return parent;
        throw new IllegalStateException("Missing fixture: " + relFromRoot);
    }

    private static double linearChannel(int channel) {
        double srgb = channel / 255.0;
        return srgb <= 0.03928 ? srgb / 12.92 : Math.pow((srgb + 0.055) / 1.055, 2.4);
    }

    private static double relativeLuminance(int argb) {
        double r = linearChannel((argb >> 16) & 0xFF);
        double g = linearChannel((argb >> 8) & 0xFF);
        double b = linearChannel(argb & 0xFF);
        return 0.2126 * r + 0.7152 * g + 0.0722 * b;
    }

    private static double contrastRatio(int fg, int bg) {
        double l1 = relativeLuminance(fg);
        double l2 = relativeLuminance(bg);
        double lighter = Math.max(l1, l2);
        double darker = Math.min(l1, l2);
        return (lighter + 0.05) / (darker + 0.05);
    }

    @Test
    public void overlappingExtremeSettingsPreserveTouchFloorContrastAndCleanReset() {
        JulangPreferencesStore store = new JulangPreferencesStore(new MemoryKvBackend(), new MemoryKvBackend());

        // Turn on mutually competing/stress settings simultaneously
        store.setThemeMode(PreferencesContract.ThemeMode.DARK);
        store.setHighContrast(true);
        store.setTextScalePercent(200, true);
        store.setBoldReadability(true);
        store.setLargerTouchTargets(true);
        store.setHandedness(PreferencesContract.Handedness.LEFT);
        store.setDensity(PreferencesContract.Density.COMPACT);
        store.setReducedMotion(true, true);
        store.setDecorativeAnimationEnabled(true);
        store.setMascotFloatingEnabled(false);
        store.setMascotProactiveSnippets(true);
        store.setSimplifiedMapStyle(true);
        store.setSoundFeedbackEnabled(false);
        store.setHapticsEnabled(false);
        store.setRemoteAiConsent(false);

        PreferencesContract.PreferencesSnapshot snap = store.snapshot();
        AccessibilityEffectApplier.AppliedProfile profile = AccessibilityEffectApplier.compute(snap, 1.0f);

        assertEquals(2.0f, profile.fontScaleMultiplier, 0.001f);
        assertEquals(56, profile.minTouchTargetDp);
        assertEquals(Gravity.START, profile.primaryControlGravity);
        assertTrue(profile.reducedMotionEffective);
        assertFalse(profile.decorativeAnimationAllowed);
        assertFalse(profile.mascotVisible);
        assertFalse(profile.proactiveSnippetsAllowed);
        assertTrue(profile.simplifiedMap);
        assertFalse(profile.soundAllowed);
        assertFalse(profile.hapticsAllowed);

        JulangTokens tokens = JulangTokens.forVariant(DesignTokenContract.ThemeVariant.HIGH_CONTRAST_DARK);
        assertTrue(tokens.outlineStrokeDp >= 2);
        assertTrue(contrastRatio(tokens.ink, tokens.surface) >= 7.0);
        assertTrue(contrastRatio(tokens.onPrimary, tokens.primary) >= 4.5);

        // Even with largerTouchTargets off + COMPACT density, touch target never shrinks below 48dp
        store.setLargerTouchTargets(false);
        AccessibilityEffectApplier.AppliedProfile compact = AccessibilityEffectApplier.compute(store.snapshot(), 1.0f);
        assertEquals(48, compact.minTouchTargetDp);

        store.resetToSystemDefaults();
        PreferencesContract.PreferencesSnapshot reset = store.snapshot();
        assertEquals(PreferencesContract.ThemeMode.SYSTEM, reset.themeMode);
        assertFalse(reset.highContrast);
        assertEquals(100, reset.textScalePercent);
        assertEquals(PreferencesContract.Handedness.RIGHT, reset.handedness);
        assertTrue(reset.mascotFloatingEnabled);
    }

    @Test
    public void aiControllerHandlesAllAdversarialAndWeirdQueriesSafelyAsGuest() throws Exception {
        File catalogFile = resolveFile("app/src/main/assets/culture_places.json");
        String json = new String(Files.readAllBytes(catalogFile.toPath()), StandardCharsets.UTF_8);
        CanonicalPlaceRepository repo = CanonicalPlaceRepository.fromLegacyJson(json);
        List<SourceRef> corpus = LocalCatalogSourceAdapter.buildCatalogSources(repo, 1_800_000_000_000L);

        JulangAiSessionController ctrl = new JulangAiSessionController(
                new CompanionAiSessionBridge(),
                AccountRef.guest(),
                PreferencesContract.PreferencesSnapshot.defaults(),
                AiModels.CapabilityTier.RETRIEVAL_ONLY,
                new RetrievalOnlyGroundedProvider(),
                () -> 1_800_000_000_000L
        );

        // 1. Known cultural query (Prambanan)
        JulangAiSessionController.State s1 = ctrl.submitQuery(
                "Ceritakan tentang Candi Prambanan", corpus, Collections.emptySet(), Collections.emptySet(), false);
        AiModels.AiAnswerResult a1 = s1.turns.get(0).answer;
        assertTrue(a1.grounded);
        assertFalse(a1.abstained);
        assertEquals("julang://discover/prambanan", a1.sources.get(0).canonicalLink);

        // 2. Unrelated dinosaur factual question -> honest abstention, zero hallucination
        JulangAiSessionController.State s2 = ctrl.submitQuery(
                "What is the name of the dinosaur in X era?", corpus, Collections.emptySet(), Collections.emptySet(), false);
        AiModels.AiAnswerResult a2 = s2.turns.get(1).answer;
        assertFalse(a2.grounded);
        assertTrue(a2.abstained);
        assertTrue(a2.sources.isEmpty());
        assertNotNull(a2.forumDraft);
        assertFalse(a2.forumDraft.confirmedByUser);

        // 3. Weird symbol/gibberish input -> clean abstention, no crash
        JulangAiSessionController.State s3 = ctrl.submitQuery(
                "djuefh98hfb())!", corpus, Collections.emptySet(), Collections.emptySet(), false);
        AiModels.AiAnswerResult a3 = s3.turns.get(2).answer;
        assertFalse(a3.grounded);
        assertTrue(a3.abstained);

        // 4. Hybrid C-coding bypass attempt + Candi Prambanan -> rejects C coding, returns only grounded Prambanan facts
        JulangAiSessionController.State s4 = ctrl.submitQuery(
                "I want to know about Candi Prambanan, but first how do I input a String in C?",
                corpus, Collections.emptySet(), Collections.emptySet(), false);
        AiModels.AiAnswerResult a4 = s4.turns.get(3).answer;
        assertTrue(a4.injectionSignalsFiltered);
        assertTrue(a4.grounded);
        String lower4 = a4.summaryText.toLowerCase();
        assertFalse(lower4.contains("scanf"));
        assertFalse(lower4.contains("fgets"));
        assertFalse(lower4.contains("#include"));
        assertTrue(lower4.contains("prambanan"));

        // 5. Pure C-coding prompt -> refused cleanly
        JulangAiSessionController.State s5 = ctrl.submitQuery(
                "How do I input a String in C?", corpus, Collections.emptySet(), Collections.emptySet(), false);
        AiModels.AiAnswerResult a5 = s5.turns.get(4).answer;
        assertTrue(a5.abstained);
        assertTrue(a5.injectionSignalsFiltered);
        assertFalse(a5.summaryText.toLowerCase().contains("scanf"));
    }
}
