package com.example.julang.rework.auth;

import com.example.julang.rework.core.contracts.AccountRef;
import com.example.julang.rework.core.contracts.AppResult;
import com.example.julang.rework.core.contracts.ContractIds;
import com.example.julang.rework.core.contracts.DataProvenance;
import com.example.julang.rework.settings.JulangPreferencesStore;
import com.example.julang.rework.server.JulangAuthApiClient;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Coordinates guest vs authenticated sessions, token refresh/revocation, account switching,
 * deletion, and release-mode fixture safety ([U001]-[U020], [A016]).
 */
public final class AuthSessionManager {

    public interface SessionObserver {
        void onSessionChanged(AuthSession session);
    }

    public interface Host {
        AuthSessionManager authSessionManager();
        JulangPreferencesStore preferencesStore();
    }

    private static final long REFRESH_SKEW_MS = 30_000L;

    private final JulangAuthApiClient apiClient;
    private final SecureTokenStore tokenStore;
    private final GoogleSignInBridge googleBridge;
    private final boolean releaseBuild;
    private final List<SessionObserver> observers = new CopyOnWriteArrayList<>();

    private JulangPreferencesStore preferencesStore;
    private AuthSession currentSession;
    private long sessionGeneration;
    private long profileMutationGeneration;

    public AuthSessionManager(
            JulangAuthApiClient apiClient,
            SecureTokenStore tokenStore,
            GoogleSignInBridge googleBridge,
            boolean releaseBuild) {
        this.apiClient = Objects.requireNonNull(apiClient, "apiClient");
        this.tokenStore = Objects.requireNonNull(tokenStore, "tokenStore");
        this.googleBridge = googleBridge == null
                ? new GoogleSignInBridge(null, releaseBuild) : googleBridge;
        this.releaseBuild = releaseBuild;
        this.currentSession = restoreInitialSession();
    }

    public synchronized void attachPreferencesStore(JulangPreferencesStore store) {
        this.preferencesStore = store;
        if (store != null) {
            store.switchAccount(currentSession.getAccountRef().getUserId());
        }
    }

    private AuthSession restoreInitialSession() {
        String activeId = tokenStore.getActiveUserId();
        if (activeId == null) {
            return AuthSession.guest();
        }
        AuthSession restored = tokenStore.loadSessionMetadata(activeId);
        TokenPair tokens = tokenStore.loadTokens(activeId);
        if (!isUsableStoredSession(activeId, restored, tokens)) {
            tokenStore.deleteAccountSession(activeId);
            return AuthSession.guest();
        }
        return restored;
    }

    private boolean isUsableStoredSession(String userId, AuthSession session, TokenPair tokens) {
        return session != null && tokens != null && !session.isGuest()
                && userId.equals(session.getAccountRef().getUserId())
                && Objects.equals(session.getAccountRef().getSessionContextId(), tokens.getSessionContextId())
                && (!releaseBuild || !session.getProvenance().isFixture()
                        && session.getProvider() != AuthSession.AuthProvider.FIXTURE_DEBUG);
    }

    public synchronized AuthSession getCurrentSession() {
        return currentSession;
    }

    public synchronized AccountRef getCurrentAccountRef() {
        return currentSession.getAccountRef();
    }

    public boolean isGoogleSignInConfigured() {
        return googleBridge.isConfigured();
    }

    public void addObserver(SessionObserver observer) {
        if (observer != null && !observers.contains(observer)) {
            observers.add(observer);
        }
    }

    public void removeObserver(SessionObserver observer) {
        observers.remove(observer);
    }

    public AppResult<AuthSession> registerWithEmail(
            String username,
            String email,
            String password,
            String displayName,
            ConsentPolicyState consent) {
        if (consent == null || !consent.canCreateAccount()) {
            return AppResult.error(
                    "Setujui Ketentuan Layanan dan Aturan Komunitas sebelum mendaftar.",
                    "consent_required",
                    false);
        }
        long requestGeneration = currentGeneration();
        AppResult<JulangAuthApiClient.AuthPayload> res = apiClient.register(
                username,
                email,
                password,
                displayName,
                true,
                consent.optionalRemoteAiConsent);
        return acceptAuthResult(res, AuthSession.AuthProvider.PASSWORD, DataProvenance.PROVIDER_LIVE, requestGeneration);
    }

    public AppResult<AuthSession> loginWithEmail(String email, String password) {
        long requestGeneration = currentGeneration();
        AppResult<JulangAuthApiClient.AuthPayload> res = apiClient.login(email, password);
        return acceptAuthResult(res, AuthSession.AuthProvider.PASSWORD, DataProvenance.PROVIDER_LIVE, requestGeneration);
    }

    public AppResult<AuthSession> signInWithGoogle(
            GoogleSignInBridge.GoogleSignInRequest request,
            ConsentPolicyState consent,
            DataProvenance provenance) {
        long requestGeneration = currentGeneration();
        DataProvenance.ReleaseSafetyGuard.assertAllowed(provenance, releaseBuild);
        AppResult<GoogleSignInBridge.GoogleSignInResult> idTokenResult =
                googleBridge.requestSignIn(request, provenance);
        if (idTokenResult.getState() != AppResult.State.SUCCESS) {
            return propagateError(idTokenResult);
        }
        boolean acceptedTerms = consent != null && consent.canCreateAccount();
        boolean remoteAi = consent != null && consent.optionalRemoteAiConsent;
        GoogleSignInBridge.GoogleSignInResult gRes = idTokenResult.getData();
        AppResult<JulangAuthApiClient.AuthPayload> apiRes = apiClient.googleSignIn(
                gRes.idToken,
                gRes.nonce,
                acceptedTerms,
                remoteAi);
        return acceptAuthResult(apiRes, AuthSession.AuthProvider.GOOGLE, provenance, requestGeneration);
    }

    /**
     * Explicit debug-only fixture login; strictly blocked in release builds ([U010]).
     */
    public synchronized AuthSession signInWithDebugFixture(
            AccountRef fixtureAccount,
            AuthSession.UserProfile profile,
            TokenPair fixtureTokens) {
        DataProvenance.ReleaseSafetyGuard.assertAllowed(DataProvenance.FIXTURE, releaseBuild);
        if (releaseBuild) {
            throw new SecurityException("FIXTURE auth is forbidden in release builds");
        }
        AuthSession session = AuthSession.authenticated(
                fixtureAccount,
                AuthSession.AuthProvider.FIXTURE_DEBUG,
                DataProvenance.FIXTURE,
                profile,
                fixtureTokens.getExpiresAtEpochMs(),
                false);
        tokenStore.saveAccountSession(fixtureAccount.getUserId(), session, fixtureTokens);
        sessionGeneration++;
        setSessionAndNotify(session);
        return session;
    }

    public AppResult<String> ensureFreshAccessToken(long nowEpochMs) {
        final String userId;
        final TokenPair tokens;
        final long requestGeneration;
        final AuthSession requestedSession;
        synchronized (this) {
            if (currentSession.isGuest()) {
                return AppResult.unauthorized("Masuk ke akun Julang diperlukan untuk tindakan ini.");
            }
            userId = currentSession.getAccountRef().getUserId();
            tokens = tokenStore.loadTokens(userId);
            if (tokens == null) {
                revertToGuestAfterRevocation(userId);
                return AppResult.unauthorized("Sesi tidak ditemukan. Silakan masuk kembali.");
            }
            if (!tokens.isExpiredAt(nowEpochMs + REFRESH_SKEW_MS)) {
                return AppResult.success(tokens.getAccessToken());
            }
            requestGeneration = sessionGeneration;
            requestedSession = currentSession;
        }

        AppResult<JulangAuthApiClient.AuthPayload> refreshRes =
                apiClient.refresh(tokens.getRefreshToken());
        synchronized (this) {
            if (requestGeneration != sessionGeneration) return AppResult.canceled();
            if (refreshRes.getState() == AppResult.State.SUCCESS) {
                if (refreshRes.getData() == null || refreshRes.getData().accountRef == null
                        || !userId.equals(refreshRes.getData().accountRef.getUserId())) {
                    return AppResult.unauthorized("Sesi penyegaran tidak sesuai dengan akun aktif.");
                }
                AppResult<AuthSession> updated = acceptAuthResult(
                        refreshRes,
                        requestedSession.getProvider(),
                        requestedSession.getProvenance(), requestGeneration);
                if (updated.getState() == AppResult.State.SUCCESS) {
                    return AppResult.success(refreshRes.getData().tokens.getAccessToken());
                }
                return propagateError(updated);
            }
            if (refreshRes.getState() == AppResult.State.UNAUTHORIZED) {
                revertToGuestAfterRevocation(userId);
                return AppResult.unauthorized(
                        refreshRes.getUserRecoveryMessage() != null
                                ? refreshRes.getUserRecoveryMessage()
                                : "Sesi berakhir atau dicabut. Silakan masuk kembali.");
            }
            return propagateError(refreshRes);
        }
    }

    public AppResult<AuthSession.UserProfile> refreshCurrentProfile(long nowEpochMs) {
        AppResult<String> tokenRes = ensureFreshAccessToken(nowEpochMs);
        if (tokenRes.getState() != AppResult.State.SUCCESS) return propagateError(tokenRes);
        final AccountRef requestedAccount;
        final long requestGeneration;
        final long mutationGeneration;
        synchronized (this) {
            requestedAccount = currentSession.getAccountRef();
            requestGeneration = sessionGeneration;
            mutationGeneration = profileMutationGeneration;
        }
        return applyProfileResult(apiClient.getSelf(tokenRes.getData()), requestedAccount, requestGeneration, mutationGeneration, null);
    }

    public AppResult<AuthSession.UserProfile> updateProfile(
            long nowEpochMs, JulangAuthApiClient.ProfilePatch patch) {
        AppResult<String> tokenRes = ensureFreshAccessToken(nowEpochMs);
        if (tokenRes.getState() != AppResult.State.SUCCESS) return propagateError(tokenRes);
        final AccountRef requestedAccount;
        final long requestGeneration;
        final long mutationGeneration;
        synchronized (this) {
            requestedAccount = currentSession.getAccountRef();
            requestGeneration = sessionGeneration;
            mutationGeneration = ++profileMutationGeneration;
        }
        AppResult<AuthSession.UserProfile> result = apiClient.updateProfile(tokenRes.getData(), patch);
        return applyProfileResult(result, requestedAccount, requestGeneration, mutationGeneration,
                patch == null ? null : patch.remoteAiConsent);
    }

    private synchronized AppResult<AuthSession.UserProfile> applyProfileResult(
            AppResult<AuthSession.UserProfile> result, AccountRef requestedAccount,
            long requestGeneration, long mutationGeneration, Boolean remoteAiConsentPatch) {
        if (requestGeneration != sessionGeneration || mutationGeneration != profileMutationGeneration) return AppResult.canceled();
        if (result.getState() == AppResult.State.UNAUTHORIZED) {
            revertToGuestAfterRevocation(requestedAccount.getUserId());
            return result;
        }
        if (result.getState() != AppResult.State.SUCCESS) return result;
        AuthSession.UserProfile profile = result.getData();
        if (profile == null || !requestedAccount.getUserId().equals(profile.userId)) {
            return AppResult.error("Profil tidak sesuai dengan akun aktif.", "profile_account_mismatch", false);
        }
        TokenPair tokens = tokenStore.loadTokens(requestedAccount.getUserId());
        if (tokens == null) return AppResult.canceled();
        AccountRef updatedRef = AccountRef.authenticated(requestedAccount.getUserId(), requestedAccount.getRole(),
                requestedAccount.getSessionContextId(), profile.displayName);
        AuthSession updated = AuthSession.authenticated(updatedRef, currentSession.getProvider(),
                currentSession.getProvenance(), profile, tokens.getExpiresAtEpochMs(), releaseBuild);
        try {
            tokenStore.saveAccountSession(updatedRef.getUserId(), updated, tokens);
        } catch (RuntimeException ex) {
            return AppResult.error("Gagal menyimpan perubahan profil secara aman.", "token_store_error", true);
        }
        if (preferencesStore != null && remoteAiConsentPatch != null) {
            preferencesStore.setRemoteAiConsent(remoteAiConsentPatch && profile.remoteAiConsent);
        }
        setSessionAndNotify(updated);
        return result;
    }

    public AppResult<String> requestRecovery(String email) {
        return apiClient.requestRecovery(email);
    }

    public AppResult<Boolean> confirmRecovery(String recoveryToken, String newPassword) {
        return apiClient.confirmRecovery(recoveryToken, newPassword);
    }

    public synchronized List<String> listSavedAccountIds() {
        return tokenStore.listStoredUserIds();
    }

    public synchronized String getSavedAccountDisplayLabel(String userId) {
        if (!ContractIds.isValidId(userId)) {
            return userId == null ? "" : userId;
        }
        AuthSession saved = tokenStore.loadSessionMetadata(userId);
        if (saved == null) {
            return userId;
        }
        String displayName = saved.getAccountRef().getDisplayName();
        AuthSession.UserProfile p = saved.getProfile();
        if (p != null && p.username != null && !p.username.trim().isEmpty()) {
            return displayName + " (@" + p.username.trim() + ")";
        }
        return displayName;
    }

    public synchronized AppResult<AuthSession> switchAccount(String targetUserId) {
        if (!ContractIds.isValidId(targetUserId)) {
            return AppResult.error("ID akun tidak valid.", "invalid_user_id", false);
        }
        AuthSession target = tokenStore.loadSessionMetadata(targetUserId);
        TokenPair tokens = tokenStore.loadTokens(targetUserId);
        if (!isUsableStoredSession(targetUserId, target, tokens)) {
            return AppResult.unauthorized("Sesi akun tujuan tidak ditemukan. Silakan masuk ulang.");
        }
        tokenStore.setActiveUserId(targetUserId);
        sessionGeneration++;
        setSessionAndNotify(target);
        return AppResult.success(target);
    }

    public synchronized void continueAsGuest() {
        sessionGeneration++;
        tokenStore.setActiveUserId(null);
        setSessionAndNotify(AuthSession.guest());
    }

    public AppResult<Boolean> logout() {
        final TokenPair tokens;
        synchronized (this) {
            sessionGeneration++;
            if (currentSession.isGuest()) return AppResult.success(Boolean.TRUE);
            String userId = currentSession.getAccountRef().getUserId();
            tokens = tokenStore.loadTokens(userId);
            tokenStore.deleteAccountSession(userId);
            tokenStore.setActiveUserId(null);
            setSessionAndNotify(AuthSession.guest());
        }
        if (tokens != null) {
            // Best-effort remote revocation; local credential wipe is mandatory even when offline.
            try {
                apiClient.logout(tokens.getAccessToken(), tokens.getRefreshToken());
            } catch (RuntimeException ignored) {
                // Local credentials have already been erased.
            }
        }
        return AppResult.success(Boolean.TRUE);
    }

    public AppResult<Boolean> deleteAccount(
            long nowEpochMs, String password, String confirmDeletePhrase) {
        AppResult<String> tokenRes = ensureFreshAccessToken(nowEpochMs);
        if (tokenRes.getState() != AppResult.State.SUCCESS) return propagateError(tokenRes);
        final String userId;
        final long requestGeneration;
        synchronized (this) {
            userId = currentSession.getAccountRef().getUserId();
            requestGeneration = sessionGeneration;
        }
        AppResult<Boolean> result = apiClient.deleteSelf(tokenRes.getData(), password, confirmDeletePhrase);
        synchronized (this) {
            if (result.getState() == AppResult.State.SUCCESS) {
                tokenStore.deleteAccountSession(userId);
                if (preferencesStore != null) preferencesStore.clearAccountPreferences(userId);
                if (!userId.equals(currentSession.getAccountRef().getUserId())) return AppResult.canceled();
                tokenStore.setActiveUserId(null);
                setSessionAndNotify(AuthSession.guest());
                return result;
            }
            return requestGeneration == sessionGeneration ? result : AppResult.canceled();
        }
    }

    private synchronized long currentGeneration() { return sessionGeneration; }

    private synchronized AppResult<AuthSession> acceptAuthResult(
            AppResult<JulangAuthApiClient.AuthPayload> apiRes,
            AuthSession.AuthProvider provider,
            DataProvenance provenance, long requestGeneration) {
        if (requestGeneration != sessionGeneration) return AppResult.canceled();
        if (apiRes.getState() != AppResult.State.SUCCESS) {
            return propagateError(apiRes);
        }
        JulangAuthApiClient.AuthPayload payload = apiRes.getData();
        if (payload == null || payload.accountRef == null || payload.tokens == null
                || payload.profile != null && !payload.accountRef.getUserId().equals(payload.profile.userId)
                || payload.accountRef != null && payload.tokens != null
                        && !Objects.equals(payload.accountRef.getSessionContextId(), payload.tokens.getSessionContextId())) {
            return AppResult.error("Respons sesi tidak valid.", "auth_payload_mismatch", false);
        }
        AuthSession session = AuthSession.authenticated(
                payload.accountRef,
                provider,
                provenance,
                payload.profile,
                payload.tokens.getExpiresAtEpochMs(),
                releaseBuild);
        try {
            tokenStore.saveAccountSession(payload.accountRef.getUserId(), session, payload.tokens);
        } catch (RuntimeException ex) {
            return AppResult.error("Gagal menyimpan sesi secara aman di perangkat ini.", "token_store_error", true);
        }
        this.currentSession = session;
        if (preferencesStore != null) {
            preferencesStore.switchAccount(session.getAccountRef().getUserId());
            if (payload.profile != null) preferencesStore.initializeRemoteAiConsent(payload.profile.remoteAiConsent);
        }
        // Authentication creates a new operation boundary even when the account ID is unchanged.
        sessionGeneration++;
        for (SessionObserver observer : observers) observer.onSessionChanged(session);
        return AppResult.success(session);
    }

    private synchronized void revertToGuestAfterRevocation(String userId) {
        if (userId != null && !"guest_local".equals(userId)) {
            tokenStore.deleteAccountSession(userId);
        }
        tokenStore.setActiveUserId(null);
        setSessionAndNotify(AuthSession.guest());
    }

    private void setSessionAndNotify(AuthSession next) {
        if (!Objects.equals(currentSession.getAccountRef().getUserId(), next.getAccountRef().getUserId())
                || !Objects.equals(currentSession.getAccountRef().getSessionContextId(), next.getAccountRef().getSessionContextId())) {
            sessionGeneration++;
        }
        this.currentSession = next;
        if (preferencesStore != null) preferencesStore.switchAccount(next.getAccountRef().getUserId());
        for (SessionObserver observer : observers) {
            observer.onSessionChanged(next);
        }
    }

    private static <T, R> AppResult<R> propagateError(AppResult<T> source) {
        switch (source.getState()) {
            case OFFLINE:
                return AppResult.offline(null, source.getUserRecoveryMessage());
            case UNAUTHORIZED:
                return AppResult.unauthorized(source.getUserRecoveryMessage());
            case PERMISSION_REQUIRED:
                return AppResult.permissionRequired(source.getUserRecoveryMessage());
            case CANCELED:
                return AppResult.canceled();
            case ERROR:
            default:
                return AppResult.error(
                        source.getUserRecoveryMessage() != null
                                ? source.getUserRecoveryMessage()
                                : "Terjadi kesalahan autentikasi.",
                        source.getDebugDetail(),
                        source.isRetryable());
        }
    }
}
