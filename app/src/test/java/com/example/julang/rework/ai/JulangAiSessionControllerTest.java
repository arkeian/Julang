package com.example.julang.rework.ai;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import com.example.julang.rework.core.contracts.AccountRef;
import com.example.julang.rework.core.contracts.AppResult;
import com.example.julang.rework.core.contracts.DataProvenance;
import com.example.julang.rework.core.contracts.MascotEvent;
import com.example.julang.rework.core.contracts.PreferencesContract;
import com.example.julang.rework.core.contracts.SourceRef;
import com.example.julang.rework.core.contracts.ThreadRef;
import com.example.julang.rework.mascot.CompanionAiSessionBridge;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * JVM unit tests for W07 single companion/tab session bridge, account isolation,
 * process-death restoration, cancellation, remote consent gating, and MascotEvent cues.
 */
public class JulangAiSessionControllerTest {

    @Test
    public void accountSwitchClearsHistoryAndBlocksForeignSnapshotRestore() {
        CompanionAiSessionBridge bridge = new CompanionAiSessionBridge();
        AccountRef alice = AccountRef.authenticated("acct_alice", AccountRef.Role.MEMBER, "sess_a", "Alice");
        AccountRef bob = AccountRef.authenticated("acct_bob", AccountRef.Role.MEMBER, "sess_b", "Bob");

        JulangAiSessionController ctrl = new JulangAiSessionController(
                bridge, alice, PreferencesContract.PreferencesSnapshot.defaults(),
                AiModels.CapabilityTier.RETRIEVAL_ONLY,
                new RetrievalOnlyGroundedProvider(),
                () -> 1_800_000_000_000L
        );

        List<MascotEvent.Type> events = new ArrayList<>();
        ctrl.addObserver(new JulangAiSessionController.Observer() {
            @Override public void onStateChanged(JulangAiSessionController.State snapshot) {}
            @Override public void onMascotEvent(MascotEvent event) { events.add(event.getType()); }
        });

        List<SourceRef> corpus = Collections.singletonList(new SourceRef(
                SourceRef.SourceType.PLACE_CATALOG, "place_borobudur", "borobudur",
                "Candi Borobudur di Magelang", 1_799_000_000_000L,
                "julang://discover/borobudur", DataProvenance.VERIFIED_CATALOG,
                ThreadRef.Visibility.PUBLIC, ThreadRef.ModerationState.ACTIVE, null
        ));

        JulangAiSessionController.State afterQuery = ctrl.submitQuery(
                "Candi Borobudur", corpus, Collections.emptySet(), Collections.emptySet(), false);
        assertEquals(1, afterQuery.turns.size());
        assertEquals(afterQuery.sessionId, bridge.getSharedAiSessionId());
        assertTrue(events.contains(MascotEvent.Type.THINK));
        assertTrue(events.contains(MascotEvent.Type.SUCCESS));

        String aliceSnapshot = ctrl.saveSnapshotJson();
        assertFalse(ctrl.restoreSnapshotJson(aliceSnapshot, bob));

        String initialSession = afterQuery.sessionId;
        ctrl.switchAccount(bob);
        JulangAiSessionController.State bobState = ctrl.getState();
        assertEquals(0, bobState.turns.size());
        assertNotEquals(initialSession, bobState.sessionId);
        assertEquals("acct_bob", bobState.account.getUserId());

        assertTrue(ctrl.restoreSnapshotJson(aliceSnapshot, alice));
        assertEquals(1, ctrl.getState().turns.size());
    }

    @Test
    public void aiDisableAndRemoteFallbackBehaveCleanly() {
        CompanionAiSessionBridge bridge = new CompanionAiSessionBridge();
        AccountRef alice = AccountRef.authenticated("acct_alice", AccountRef.Role.MEMBER, "sess_a", "Alice");

        JulangAiSessionController ctrl = new JulangAiSessionController(
                bridge, alice, PreferencesContract.PreferencesSnapshot.defaults(),
                AiModels.CapabilityTier.RETRIEVAL_ONLY,
                new RetrievalOnlyGroundedProvider(),
                () -> 1_800_000_000_000L
        );

        // Configure remote provider that fails without consent; controller must fall back locally cleanly
        OptionalRemoteBackendProvider remote = new OptionalRemoteBackendProvider(null, null);
        ctrl.setRemoteProvider(remote);

        List<SourceRef> corpus = Collections.singletonList(new SourceRef(
                SourceRef.SourceType.PLACE_CATALOG, "place_borobudur", "borobudur",
                "Candi Borobudur di Magelang", 1_799_000_000_000L,
                "julang://discover/borobudur", DataProvenance.VERIFIED_CATALOG,
                ThreadRef.Visibility.PUBLIC, ThreadRef.ModerationState.ACTIVE, null
        ));

        JulangAiSessionController.State fallback = ctrl.submitQuery(
                "Candi Borobudur", corpus, Collections.emptySet(), Collections.emptySet(), true);
        assertEquals(AiModels.AiProviderMode.RETRIEVAL_ONLY, fallback.activeMode);
        assertEquals(1, fallback.turns.size());

        ctrl.setAiEnabled(false);
        JulangAiSessionController.State disabled = ctrl.submitQuery(
                "Candi Borobudur", corpus, Collections.emptySet(), Collections.emptySet(), false);
        assertEquals(AiModels.AiProviderMode.OFF, disabled.activeMode);
        assertFalse(disabled.aiEnabled);
        assertEquals(1, disabled.turns.size());
        assertNotNull(disabled.lastError);

        AppResult<AiModels.AiAnswerResult> deniedRemote = remote.generateAnswer(
                "Borobudur", null, alice,
                PreferencesContract.PreferencesSnapshot.defaults(),
                new DeterministicSourceRetriever.RetrievalOutput(Collections.emptyList(), false),
                null
        );
        assertEquals(AppResult.State.ERROR, deniedRemote.getState());
    }

    private static void assertNotNull(Object o) {
        org.junit.Assert.assertNotNull(o);
    }
}
