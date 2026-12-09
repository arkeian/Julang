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

    public void attachPreferencesStore(JulangPreferencesStore store) {
        this.preferencesStore = store;
    }

    private AuthSession restoreInitialSession() {
        String activeId = tokenStore.getActiveUserId();
        if (activeId == null) {
            return AuthSession.guest();
        }
        AuthSession restored = tokenStore.loadSessionMetadata(activeId);
        TokenPair tokens = tokenStore.loadTokens(activeId);
        if (restored == null || tokens == null) {
            tokenStore.deleteAccountSession(activeId);
            return AuthSession.guest();
        }
        if (releaseBuild && (restored.getProvenance().isFixture()
                || restored.getProvider() == AuthSession.AuthProvider.FIXTURE_DEBUG)) {
            tokenStore.deleteAccountSession(activeId);
            return AuthSession.guest();
        }
        return restored;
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
        AppResult<JulangAuthApiClient.AuthPayload> res = apiClient.register(
                username,
                email,
                password,
                displayName,
                true,
                consent.optionalRemoteAiConsent);
        return acceptAuthResult(res, AuthSession.AuthProvider.PASSWORD, DataProvenance.PROVIDER_LIVE);
    }

    public AppResult<AuthSession> loginWithEmail(String email, String password) {
        AppResult<JulangAuthApiClient.AuthPayload> res = apiClient.login(email, password);
        return acceptAuthResult(res, AuthSession.AuthProvider.PASSWORD, DataProvenance.PROVIDER_LIVE);
    }

    public AppResult<AuthSession> signInWithGoogle(
            GoogleSignInBridge.GoogleSignInRequest request,
            ConsentPolicyState consent,
            DataProvenance provenance) {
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
        return acceptAuthResult(apiRes, AuthSession.AuthProvider.GOOGLE, provenance);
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
        setSessionAndNotify(session);
        return session;
    }

    public synchronized AppResult<String> ensureFreshAccessToken(long nowEpochMs) {
        if (currentSession.isGuest()) {
            return AppResult.unauthorized("Masuk ke akun Julang diperlukan untuk tindakan ini.");
        }
        String userId = currentSession.getAccountRef().getUserId();
        TokenPair tokens = tokenStore.loadTokens(userId);
        if (tokens == null) {
            revertToGuestAfterRevocation(userId);
            return AppResult.unauthorized("Sesi tidak ditemukan. Silakan masuk kembali.");
        }
        if (!tokens.isExpiredAt(nowEpochMs + REFRESH_SKEW_MS)) {
            return AppResult.success(tokens.getAccessToken());
        }

        AppResult<JulangAuthApiClient.AuthPayload> refreshRes =
                apiClient.refresh(tokens.getRefreshToken());
        if (refreshRes.getState() == AppResult.State.SUCCESS) {
            AppResult<AuthSession> updated = acceptAuthResult(
                    refreshRes,
                    currentSession.getProvider(),
                    currentSession.getProvenance());
            if (updated.getState() == AppResult.State.SUCCESS) {
                return AppResult.success(refreshRes.getData().tokens.getAccessToken());
            }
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

    public AppResult<AuthSession.UserProfile> refreshCurrentProfile(long nowEpochMs) {
        AppResult<String> tokenRes = ensureFreshAccessToken(nowEpochMs);
        if (tokenRes.getState() != AppResult.State.SUCCESS) {
            return propagateError(tokenRes);
        }
        AppResult<AuthSession.UserProfile> profileRes = apiClient.getSelf(tokenRes.getData());
        if (profileRes.getState() == AppResult.State.UNAUTHORIZED) {
            revertToGuestAfterRevocation(getCurrentAccountRef().getUserId());
            return profileRes;
        }
        if (profileRes.getState() == AppResult.State.SUCCESS) {
            synchronized (this) {
                TokenPair tokens = tokenStore.loadTokens(currentSession.getAccountRef().getUserId());
                if (tokens != null) {
                    AuthSession.UserProfile p = profileRes.getData();
                    AccountRef updatedRef = AccountRef.authenticated(
                            currentSession.getAccountRef().getUserId(),
                            currentSession.getAccountRef().getRole(),
                            currentSession.getAccountRef().getSessionContextId(),
                            p.displayName);
                    AuthSession updated = AuthSession.authenticated(
                            updatedRef,
                            currentSession.getProvider(),
                            currentSession.getProvenance(),
                            p,
                            tokens.getExpiresAtEpochMs(),
                            releaseBuild);
                    tokenStore.saveAccountSession(updatedRef.getUserId(), updated, tokens);
                    setSessionAndNotify(updated);
                }
            }
        }
        return profileRes;
    }

    public AppResult<AuthSession.UserProfile> updateProfile(
            long nowEpochMs,
            JulangAuthApiClient.ProfilePatch patch) {
        AppResult<String> tokenRes = ensureFreshAccessToken(nowEpochMs);
        if (tokenRes.getState() != AppResult.State.SUCCESS) {
            return propagateError(tokenRes);
        }
        AppResult<AuthSession.UserProfile> res = apiClient.updateProfile(tokenRes.getData(), patch);
        if (res.getState() == AppResult.State.UNAUTHORIZED) {
            revertToGuestAfterRevocation(getCurrentAccountRef().getUserId());
            return res;
        }
        if (res.getState() == AppResult.State.SUCCESS) {
            synchronized (this) {
                AuthSession.UserProfile p = res.getData();
                TokenPair tokens = tokenStore.loadTokens(currentSession.getAccountRef().getUserId());
                if (tokens != null) {
                    AccountRef updatedRef = AccountRef.authenticated(
                            currentSession.getAccountRef().getUserId(),
                            currentSession.getAccountRef().getRole(),
                            currentSession.getAccountRef().getSessionContextId(),
                            p.displayName);
                    AuthSession updated = AuthSession.authenticated(
                            updatedRef,
                            currentSession.getProvider(),
                            currentSession.getProvenance(),
                            p,
                            tokens.getExpiresAtEpochMs(),
                            releaseBuild);
                    tokenStore.saveAccountSession(updatedRef.getUserId(), updated, tokens);
                    setSessionAndNotify(updated);
                    if (preferencesStore != null) {
                        preferencesStore.setRemoteAiConsent(p.remoteAiConsent);
                    }
                }
            }
        }
        return res;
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
        if (target == null || tokens == null) {
            return AppResult.unauthorized("Sesi akun tujuan tidak ditemukan. Silakan masuk ulang.");
        }
        tokenStore.setActiveUserId(targetUserId);
        setSessionAndNotify(target);
        return AppResult.success(target);
    }

    public synchronized void continueAsGuest() {
        tokenStore.setActiveUserId(null);
        setSessionAndNotify(AuthSession.guest());
    }

    public synchronized AppResult<Boolean> logout() {
        if (currentSession.isGuest()) {
            return AppResult.success(Boolean.TRUE);
        }
        String userId = currentSession.getAccountRef().getUserId();
        TokenPair tokens = tokenStore.loadTokens(userId);
        if (tokens != null) {
            // Best-effort remote revocation; local credential wipe is mandatory even when offline.
            apiClient.logout(tokens.getAccessToken(), tokens.getRefreshToken());
        }
        tokenStore.deleteAccountSession(userId);
        tokenStore.setActiveUserId(null);
        setSessionAndNotify(AuthSession.guest());
        return AppResult.success(Boolean.TRUE);
    }

    public AppResult<Boolean> deleteAccount(
            long nowEpochMs,
            String password,
            String confirmDeletePhrase) {
        if (getCurrentSession().isGuest()) {
            return AppResult.unauthorized("Tidak ada akun aktif untuk dihapus.");
        }
        AppResult<String> tokenRes = ensureFreshAccessToken(nowEpochMs);
        if (tokenRes.getState() != AppResult.State.SUCCESS) {
            return propagateError(tokenRes);
        }
        String userId = getCurrentAccountRef().getUserId();
        AppResult<Boolean> res = apiClient.deleteSelf(
                tokenRes.getData(),
                password,
                confirmDeletePhrase);
        if (res.getState() == AppResult.State.SUCCESS) {
            synchronized (this) {
                tokenStore.deleteAccountSession(userId);
                tokenStore.setActiveUserId(null);
                if (preferencesStore != null) {
                    preferencesStore.setRemoteAiConsent(false);
                }
                setSessionAndNotify(AuthSession.guest());
            }
        }
        return res;
    }

    private synchronized AppResult<AuthSession> acceptAuthResult(
            AppResult<JulangAuthApiClient.AuthPayload> apiRes,
            AuthSession.AuthProvider provider,
            DataProvenance provenance) {
        if (apiRes.getState() != AppResult.State.SUCCESS) {
            return propagateError(apiRes);
        }
        JulangAuthApiClient.AuthPayload payload = apiRes.getData();
        AuthSession session = AuthSession.authenticated(
                payload.accountRef,
                provider,
                provenance,
                payload.profile,
                payload.tokens.getExpiresAtEpochMs(),
                releaseBuild);
        tokenStore.saveAccountSession(payload.accountRef.getUserId(), session, payload.tokens);
        setSessionAndNotify(session);
        if (preferencesStore != null && payload.profile != null) {
            preferencesStore.setRemoteAiConsent(payload.profile.remoteAiConsent);
        }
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
        this.currentSession = next;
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
