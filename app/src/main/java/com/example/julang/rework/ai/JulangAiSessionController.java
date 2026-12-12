package com.example.julang.rework.ai;

import com.example.julang.rework.core.contracts.AccountRef;
import com.example.julang.rework.core.contracts.AppResult;
import com.example.julang.rework.core.contracts.MascotEvent;
import com.example.julang.rework.core.contracts.PreferencesContract;
import com.example.julang.rework.core.contracts.SourceRef;
import com.example.julang.rework.mascot.CompanionAiSessionBridge;
import com.google.gson.Gson;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Stateful, account-isolated controller unifying the central AI workspace and the
 * floating companion shortcut through W02 CompanionAiSessionBridge ([AI001], [AI019], [AI021], [AI024], [AI025]).
 */
public final class JulangAiSessionController {

    public interface Observer {
        void onStateChanged(State snapshot);
        void onMascotEvent(MascotEvent event);
    }

    public interface TimeSource {
        long nowEpochMs();
    }

    public static final class State {
        public final AccountRef account;
        public final String sessionId;
        public final String activePlaceId;
        public final boolean aiEnabled;
        public final boolean busy;
        public final AiModels.CapabilityTier capabilityTier;
        public final AiModels.AiProviderMode activeMode;
        public final String lastError;
        public final List<AiModels.AiTurn> turns;

        State(
                AccountRef account,
                String sessionId,
                String activePlaceId,
                boolean aiEnabled,
                boolean busy,
                AiModels.CapabilityTier capabilityTier,
                AiModels.AiProviderMode activeMode,
                String lastError,
                List<AiModels.AiTurn> turns) {
            this.account = account;
            this.sessionId = sessionId;
            this.activePlaceId = activePlaceId;
            this.aiEnabled = aiEnabled;
            this.busy = busy;
            this.capabilityTier = capabilityTier;
            this.activeMode = activeMode;
            this.lastError = lastError;
            this.turns = Collections.unmodifiableList(new ArrayList<>(turns));
        }
    }

    private static final int SNAPSHOT_SCHEMA_VERSION = 1;
    private static final Gson GSON = new Gson();

    private final CompanionAiSessionBridge bridge;
    private final AiInferenceProvider localFallbackProvider;
    private final TimeSource timeSource;
    private AiInferenceProvider remoteProvider;

    private AccountRef account;
    private PreferencesContract.PreferencesSnapshot prefs;
    private AiModels.CapabilityTier capabilityTier;
    private String sessionId;
    private boolean aiEnabled = true;
    private boolean busy;
    private String lastError;
    private final List<AiModels.AiTurn> turns = new ArrayList<>();
    private final List<Observer> observers = new ArrayList<>();

    private final AtomicInteger generation = new AtomicInteger(0);
    private AtomicBoolean activeCancelFlag = new AtomicBoolean(false);

    public JulangAiSessionController(
            CompanionAiSessionBridge bridge,
            AccountRef initialAccount,
            PreferencesContract.PreferencesSnapshot initialPrefs,
            AiModels.CapabilityTier capabilityTier,
            AiInferenceProvider localFallbackProvider,
            TimeSource timeSource) {
        this.bridge = Objects.requireNonNull(bridge, "bridge");
        this.account = initialAccount == null ? AccountRef.guest() : initialAccount;
        this.prefs = initialPrefs == null ? PreferencesContract.PreferencesSnapshot.defaults() : initialPrefs;
        this.capabilityTier = capabilityTier == null ? AiModels.CapabilityTier.RETRIEVAL_ONLY : capabilityTier;
        this.localFallbackProvider = localFallbackProvider == null
                ? new RetrievalOnlyGroundedProvider()
                : localFallbackProvider;
        this.timeSource = timeSource == null ? System::currentTimeMillis : timeSource;
        this.sessionId = "ai_" + UUID.randomUUID().toString();
        this.bridge.bindSharedAiSessionId(this.sessionId);
    }

    public synchronized State getState() {
        return snapshotLocked();
    }

    public synchronized void setRemoteProvider(AiInferenceProvider remoteProvider) {
        this.remoteProvider = remoteProvider;
    }

    public synchronized void addObserver(Observer observer) {
        if (observer != null && !observers.contains(observer)) {
            observers.add(observer);
            observer.onStateChanged(snapshotLocked());
        }
    }

    public synchronized void removeObserver(Observer observer) {
        observers.remove(observer);
    }

    public synchronized void updatePreferences(PreferencesContract.PreferencesSnapshot nextPrefs) {
        PreferencesContract.PreferencesSnapshot resolved = nextPrefs == null
                ? PreferencesContract.PreferencesSnapshot.defaults() : nextPrefs;
        if (prefs.remoteAiConsent && !resolved.remoteAiConsent) cancelLocked();
        this.prefs = resolved;
        notifyStateChanged();
    }

    public synchronized void setAiEnabled(boolean enabled) {
        this.aiEnabled = enabled;
        if (!enabled) {
            cancelLocked();
            emitMascot(MascotEvent.Type.REST, 10);
        } else {
            emitMascot(MascotEvent.Type.WELCOME, 15);
        }
        notifyStateChanged();
    }

    public synchronized void clearHistory() {
        cancelLocked();
        this.turns.clear();
        this.lastError = null;
        this.sessionId = "ai_" + UUID.randomUUID().toString();
        this.bridge.bindSharedAiSessionId(this.sessionId);
        notifyStateChanged();
    }

    /**
     * Clears session history immediately on account switch or sign-out to prevent cross-account leakage ([AI021], [AI024]).
     */
    public synchronized void switchAccount(AccountRef nextAccount) {
        AccountRef resolved = nextAccount == null ? AccountRef.guest() : nextAccount;
        if (Objects.equals(this.account.getUserId(), resolved.getUserId())
                && Objects.equals(this.account.getSessionContextId(), resolved.getSessionContextId())
                && this.account.getRole() == resolved.getRole()) {
            this.account = resolved;
            notifyStateChanged();
            return;
        }
        cancelLocked();
        this.account = resolved;
        this.turns.clear();
        this.lastError = null;
        this.sessionId = "ai_" + UUID.randomUUID().toString();
        this.bridge.bindSharedAiSessionId(this.sessionId);
        emitMascot(MascotEvent.Type.WELCOME, 15);
        notifyStateChanged();
    }

    public synchronized void cancelInFlight() {
        cancelLocked();
        emitMascot(MascotEvent.Type.REASSURE, 15);
        notifyStateChanged();
    }

    /**
     * Executes grounded retrieval + inference synchronously on caller background thread cleanly,
     * falling back from remote -> retrieval-only if remote is declined, offline, or unconfigured.
     */
    public State submitQuery(
            String rawQuery,
            List<SourceRef> corpus,
            Set<String> blockedAuthors,
            Set<String> deletedAuthors,
            boolean useRemoteIfAllowed) {
        return submitQueryForSession(null, rawQuery, corpus, blockedAuthors, deletedAuthors, useRemoteIfAllowed);
    }

    public State submitQueryForSession(String expectedSessionId, String rawQuery, List<SourceRef> corpus,
            Set<String> blockedAuthors, Set<String> deletedAuthors, boolean useRemoteIfAllowed) {
        final PromptInjectionGuard.SanitizeResult queryDetail =
                PromptInjectionGuard.sanitizeUserQueryDetailed(rawQuery);
        final String displayQuery = rawQuery == null ? "" : rawQuery.replaceAll("[\\p{Cntrl}&&[^\\n\\t]]", " ").trim();
        final String query = queryDetail.cleanText;
        final int runGen;
        final AtomicBoolean cancelFlag;
        final AccountRef requester;
        final PreferencesContract.PreferencesSnapshot prefSnap;
        final String placeCtx;
        final AiInferenceProvider chosen;

        synchronized (this) {
            if (expectedSessionId != null && !Objects.equals(expectedSessionId, sessionId)) return snapshotLocked();
            if (!aiEnabled) {
                lastError = "Asisten AI sedang dimatikan. Aktifkan lagi di Info & Privasi untuk bertanya.";
                emitMascot(MascotEvent.Type.REST, 15);
                return notifyStateChanged();
            }
            if (displayQuery.isEmpty()) {
                lastError = "Tuliskan pertanyaan terlebih dahulu.";
                emitMascot(MascotEvent.Type.REASSURE, 15);
                return notifyStateChanged();
            }
            cancelLocked();
            runGen = generation.incrementAndGet();
            cancelFlag = new AtomicBoolean(false);
            activeCancelFlag = cancelFlag;
            busy = true;
            lastError = null;
            requester = this.account;
            prefSnap = this.prefs;
            chosen = useRemoteIfAllowed && canUseRemote(requester, prefSnap) ? remoteProvider : localFallbackProvider;
            placeCtx = bridge.getActivePlaceContext() == null ? null : bridge.getActivePlaceContext().getPlaceId();
            emitMascot(MascotEvent.Type.THINK, 35);
            notifyStateChanged();
        }

        long nowMs = timeSource.nowEpochMs();
        DeterministicSourceRetriever.RetrievalOutput retrieval = DeterministicSourceRetriever.retrieve(
                corpus,
                requester,
                blockedAuthors == null ? Collections.<String>emptySet() : new HashSet<>(blockedAuthors),
                deletedAuthors == null ? Collections.<String>emptySet() : new HashSet<>(deletedAuthors),
                rawQuery,
                placeCtx,
                nowMs
        );

        AppResult<AiModels.AiAnswerResult> result;
        try {
            result = chosen.generateAnswer(query, placeCtx, requester, prefSnap, retrieval, cancelFlag);
        } catch (RuntimeException ex) {
            result = AppResult.error("Asisten belum dapat menjawab. Coba lagi.", "ai_provider_failed", true);
        }

        // Fallback gracefully to offline deterministic retrieval if remote fails cleanly ([AI013])
        if (result.getState() != AppResult.State.SUCCESS && chosen != localFallbackProvider && !cancelFlag.get()) {
            result = localFallbackProvider.generateAnswer(
                    query, placeCtx, requester, prefSnap, retrieval, cancelFlag);
        }

        synchronized (this) {
            if (runGen != generation.get() || cancelFlag.get()) {
                return snapshotLocked();
            }
            busy = false;
            if (result.getState() != AppResult.State.SUCCESS || !result.hasData()) {
                lastError = result.getUserRecoveryMessage();
                emitMascot(MascotEvent.Type.ERROR, 40);
                return notifyStateChanged();
            }
            AiModels.AiAnswerResult ans = result.getData();
            String shown = displayQuery.length() > 280 ? displayQuery.substring(0, 280).trim() : displayQuery;
            turns.add(new AiModels.AiTurn("turn_" + UUID.randomUUID().toString(), shown, nowMs, ans));
            emitMascot(ans.abstained ? MascotEvent.Type.REASSURE : MascotEvent.Type.SUCCESS, 30);
            return notifyStateChanged();
        }
    }

    public synchronized String saveSnapshotJson() {
        String placeCtx = bridge.getActivePlaceContext() == null ? null : bridge.getActivePlaceContext().getPlaceId();
        AiModels.AiSessionSnapshot snap = new AiModels.AiSessionSnapshot(
                SNAPSHOT_SCHEMA_VERSION,
                account.getUserId(),
                sessionId,
                placeCtx,
                turns
        );
        return GSON.toJson(snap);
    }

    /**
     * Restores state across Android process death ONLY when account identity matches strictly ([AI024]).
     */
    public synchronized boolean restoreSnapshotJson(String json, AccountRef expectedAccount) {
        if (json == null || json.length() > 1024 * 1024 || json.trim().isEmpty()) {
            return false;
        }
        try {
            AiModels.AiSessionSnapshot snap = GSON.fromJson(json, AiModels.AiSessionSnapshot.class);
            if (snap == null || snap.schemaVersion != SNAPSHOT_SCHEMA_VERSION || snap.accountUserId == null) {
                return false;
            }
            String expectedId = expectedAccount == null ? AccountRef.guest().getUserId() : expectedAccount.getUserId();
            if (!Objects.equals(expectedId, snap.accountUserId)) {
                return false;
            }
            if (snap.turns != null) {
                for (AiModels.AiTurn turn : snap.turns) {
                    if (turn == null || turn.answer == null) return false;
                }
            }
            cancelLocked();
            this.lastError = null;
            this.account = expectedAccount == null ? AccountRef.guest() : expectedAccount;
            this.turns.clear();
            if (snap.turns != null) {
                this.turns.addAll(snap.turns);
            }
            if (snap.sessionId != null && !snap.sessionId.trim().isEmpty()) {
                this.sessionId = snap.sessionId;
                this.bridge.bindSharedAiSessionId(this.sessionId);
            }
            notifyStateChanged();
            return true;
        } catch (RuntimeException ex) {
            return false;
        }
    }

    private void cancelLocked() {
        generation.incrementAndGet();
        if (activeCancelFlag != null) {
            activeCancelFlag.set(true);
        }
        busy = false;
    }

    private void emitMascot(MascotEvent.Type type, int priority) {
        boolean reduced = prefs != null && prefs.reducedMotion;
        MascotEvent ev = new MascotEvent(type, priority, MascotEvent.InterruptPolicy.PREEMPT_IF_HIGHER, reduced, null);
        for (Observer o : new ArrayList<>(observers)) {
            o.onMascotEvent(ev);
        }
    }

    private boolean canUseRemote(AccountRef requester, PreferencesContract.PreferencesSnapshot prefs) {
        if (prefs == null || !prefs.remoteAiConsent || remoteProvider == null || requester == null) {
            return false;
        }
        return !requester.isGuest() || remoteProvider.allowsGuestRemote();
    }

    private State snapshotLocked() {
        String placeCtx = bridge.getActivePlaceContext() == null ? null : bridge.getActivePlaceContext().getPlaceId();
        AiModels.AiProviderMode mode = !aiEnabled
                ? AiModels.AiProviderMode.OFF
                : (canUseRemote(account, prefs)
                        ? AiModels.AiProviderMode.REMOTE_OPT_IN
                        : localFallbackProvider.getMode());
        return new State(account, sessionId, placeCtx, aiEnabled, busy, capabilityTier, mode, lastError, turns);
    }

    private State notifyStateChanged() {
        State snap = snapshotLocked();
        for (Observer o : new ArrayList<>(observers)) {
            o.onStateChanged(snap);
        }
        return snap;
    }
}
