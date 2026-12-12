package com.example.julang.rework.auth;

import com.example.julang.rework.core.contracts.AccountRef;
import com.example.julang.rework.core.contracts.AppResult;
import com.example.julang.rework.server.JulangAuthApiClient;
import com.example.julang.rework.settings.JulangPreferencesStore;

import org.junit.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.Assert.*;

public class AuthSessionBoundaryTest {
    private static final class Backend implements JulangPreferencesStore.KeyValueBackend {
        final Map<String, Object> values = new HashMap<>();
        public String getString(String key, String fallback) { return (String) values.getOrDefault(key, fallback); }
        public int getInt(String key, int fallback) { return (Integer) values.getOrDefault(key, fallback); }
        public boolean getBoolean(String key, boolean fallback) { return (Boolean) values.getOrDefault(key, fallback); }
        public void putString(String key, String value) { values.put(key, value); }
        public void putInt(String key, int value) { values.put(key, value); }
        public void putBoolean(String key, boolean value) { values.put(key, value); }
        public void clearAll() { values.clear(); }
    }

    private static AccountRef account(String userId) {
        return AccountRef.authenticated(userId, AccountRef.Role.MEMBER, "session_" + userId, userId);
    }

    private static AuthSession.UserProfile profile(String userId, boolean consent) {
        return new AuthSession.UserProfile(userId, userId, userId + "@example.invalid", userId,
                "", null, null, "id", AuthSession.ProfileVisibility.PUBLIC, consent);
    }

    private static final class Api implements JulangAuthApiClient {
        AuthSessionManager manager;
        Runnable duringResponse = () -> {};
        boolean failLogout;
        AppResult<AuthSession.UserProfile> profileResult = AppResult.success(profile("alice", true));
        public AppResult<AuthPayload> register(String u, String e, String p, String d, boolean t, boolean c) { return login(e, p); }
        public AppResult<AuthPayload> login(String email, String password) {
            duringResponse.run();
            return AppResult.success(new AuthPayload(account("alice"), profile("alice", true), tokens("alice")));
        }
        public AppResult<AuthPayload> googleSignIn(String t, String n, boolean terms, boolean consent) { return login("", ""); }
        public AppResult<AuthPayload> refresh(String token) { return login("", ""); }
        public AppResult<Boolean> logout(String a, String r) {
            if (failLogout) throw new IllegalStateException("Offline");
            return AppResult.success(true);
        }
        public AppResult<String> requestRecovery(String e) { return AppResult.success(""); }
        public AppResult<Boolean> confirmRecovery(String t, String p) { return AppResult.success(true); }
        public AppResult<AuthSession.UserProfile> getSelf(String a) {
            AppResult<AuthSession.UserProfile> result = profileResult;
            duringResponse.run();
            return result;
        }
        public AppResult<AuthSession.UserProfile> updateProfile(String a, ProfilePatch patch) { return getSelf(a); }
        public AppResult<Boolean> deleteSelf(String a, String p, String c) { duringResponse.run(); return AppResult.success(true); }
    }

    private static TokenPair tokens(String userId) {
        return new TokenPair("access_fake", "refresh_fake", Long.MAX_VALUE, "session_" + userId);
    }

    private static AuthSessionManager manager(Api api, InMemoryTokenStore tokens) {
        api.manager = new AuthSessionManager(api, tokens, null, false);
        return api.manager;
    }

    private static void signIn(AuthSessionManager manager, String userId) {
        manager.signInWithDebugFixture(account(userId), profile(userId, false), tokens(userId));
    }

    @Test public void preferencesSwitchBeforeObserversAndDoNotOverwriteLocalOptOut() {
        Api api = new Api();
        AuthSessionManager manager = manager(api, new InMemoryTokenStore());
        Map<String, Backend> scopes = new HashMap<>();
        JulangPreferencesStore preferences = new JulangPreferencesStore(new Backend(),
                id -> scopes.computeIfAbsent(id, ignored -> new Backend()), "guest_local");
        manager.attachPreferencesStore(preferences);
        preferences.setRemoteAiConsent(true);
        manager.addObserver(session -> {
            if (!session.isGuest()) assertFalse(preferences.snapshot().remoteAiConsent);
        });
        signIn(manager, "alice");
        preferences.setRemoteAiConsent(false);
        assertEquals(AppResult.State.SUCCESS, manager.loginWithEmail("alice@example.invalid", "fake").getState());
        assertFalse(preferences.snapshot().remoteAiConsent);
        signIn(manager, "bob");
        assertFalse(preferences.snapshot().remoteAiConsent);
        manager.continueAsGuest();
        assertTrue(preferences.snapshot().remoteAiConsent);
        manager.switchAccount("alice");
        assertFalse(preferences.snapshot().remoteAiConsent);
    }

    @Test public void restoredAccountUsesItsOwnPersistedConsent() {
        Api api = new Api();
        InMemoryTokenStore tokenStore = new InMemoryTokenStore();
        AuthSessionManager initial = manager(api, tokenStore);
        signIn(initial, "alice");
        Map<String, Backend> scopes = new HashMap<>();
        scopes.computeIfAbsent("guest_local", ignored -> new Backend()).putBoolean("rw_remote_ai_consent", true);
        scopes.computeIfAbsent("alice", ignored -> new Backend()).putBoolean("rw_remote_ai_consent", false);
        JulangPreferencesStore preferences = new JulangPreferencesStore(new Backend(),
                id -> scopes.computeIfAbsent(id, ignored -> new Backend()), "guest_local");
        AuthSessionManager restored = manager(api, tokenStore);
        restored.attachPreferencesStore(preferences);
        assertFalse(preferences.snapshot().remoteAiConsent);
    }

    @Test public void lateProfileSuccessCannotReplaceNewAccount() {
        Api api = new Api();
        AuthSessionManager manager = manager(api, new InMemoryTokenStore());
        signIn(manager, "bob");
        signIn(manager, "alice");
        api.duringResponse = () -> manager.switchAccount("bob");
        assertEquals(AppResult.State.CANCELED, manager.refreshCurrentProfile(0).getState());
        assertEquals("bob", manager.getCurrentAccountRef().getUserId());
        assertEquals("bob", manager.getCurrentSession().getProfile().userId);
    }

    @Test public void lateUnauthorizedProfileCannotSignOutNewAccount() {
        Api api = new Api();
        AuthSessionManager manager = manager(api, new InMemoryTokenStore());
        signIn(manager, "bob");
        signIn(manager, "alice");
        api.profileResult = AppResult.unauthorized("expired");
        api.duringResponse = () -> manager.switchAccount("bob");
        assertEquals(AppResult.State.CANCELED, manager.updateProfile(0, null).getState());
        assertEquals("bob", manager.getCurrentAccountRef().getUserId());
    }

    @Test public void lateDeleteCannotWipeNewAccountSession() {
        Api api = new Api();
        InMemoryTokenStore tokenStore = new InMemoryTokenStore();
        AuthSessionManager manager = manager(api, tokenStore);
        signIn(manager, "bob");
        signIn(manager, "alice");
        api.duringResponse = () -> manager.switchAccount("bob");
        assertEquals(AppResult.State.CANCELED, manager.deleteAccount(0, "fake", null).getState());
        assertEquals("bob", manager.getCurrentAccountRef().getUserId());
        assertNotNull(tokenStore.loadTokens("bob"));
        assertNull(tokenStore.loadTokens("alice"));
    }

    @Test public void mismatchedProfileIsRejectedWithoutMutation() {
        Api api = new Api();
        AuthSessionManager manager = manager(api, new InMemoryTokenStore());
        signIn(manager, "alice");
        api.profileResult = AppResult.success(profile("bob", true));
        assertEquals(AppResult.State.ERROR, manager.refreshCurrentProfile(0).getState());
        assertEquals("alice", manager.getCurrentSession().getProfile().userId);
    }

    @Test public void choosingGuestCancelsPendingLoginEvenWhenAlreadyGuest() {
        Api api = new Api();
        AuthSessionManager manager = manager(api, new InMemoryTokenStore());
        api.duringResponse = manager::continueAsGuest;
        assertEquals(AppResult.State.CANCELED, manager.loginWithEmail("alice@example.invalid", "fake").getState());
        assertTrue(manager.getCurrentSession().isGuest());
    }

    @Test public void releaseCannotSwitchToSavedDebugFixture() {
        Api api = new Api();
        InMemoryTokenStore store = new InMemoryTokenStore();
        AuthSessionManager debug = manager(api, store);
        signIn(debug, "alice");
        store.saveAccountSession("bob", AuthSession.authenticated(account("bob"), AuthSession.AuthProvider.PASSWORD,
                com.example.julang.rework.core.contracts.DataProvenance.PROVIDER_LIVE,
                profile("bob", false), Long.MAX_VALUE, true), tokens("bob"));
        AuthSessionManager release = new AuthSessionManager(api, store, null, true);
        assertEquals(AppResult.State.UNAUTHORIZED, release.switchAccount("alice").getState());
        assertEquals("bob", release.getCurrentAccountRef().getUserId());
    }
    @Test public void logoutFailureStillErasesCredentials() {
        Api api = new Api();
        InMemoryTokenStore store = new InMemoryTokenStore();
        AuthSessionManager manager = manager(api, store);
        signIn(manager, "alice");
        api.failLogout = true;
        assertEquals(AppResult.State.SUCCESS, manager.logout().getState());
        assertTrue(manager.getCurrentSession().isGuest());
        assertNull(store.loadTokens("alice"));
    }

    @Test public void lateConsentOptInCannotOverwriteNewerOptOut() {
        Api api = new Api();
        AuthSessionManager manager = manager(api, new InMemoryTokenStore());
        JulangPreferencesStore preferences = new JulangPreferencesStore(new Backend(), new Backend());
        manager.attachPreferencesStore(preferences);
        signIn(manager, "alice");
        JulangAuthApiClient.ProfilePatch optOut = new JulangAuthApiClient.ProfilePatch(null, null, null,
                null, null, null, false);
        api.duringResponse = () -> {
            api.duringResponse = () -> {};
            api.profileResult = AppResult.success(profile("alice", false));
            assertEquals(AppResult.State.SUCCESS, manager.updateProfile(0, optOut).getState());
        };
        JulangAuthApiClient.ProfilePatch optIn = new JulangAuthApiClient.ProfilePatch(null, null, null,
                null, null, null, true);
        assertEquals(AppResult.State.CANCELED, manager.updateProfile(0, optIn).getState());
        assertFalse(preferences.snapshot().remoteAiConsent);
        assertFalse(manager.getCurrentSession().getProfile().remoteAiConsent);
    }

    @Test public void deletedAccountCannotRemainSignedInAfterSameAccountSessionChange() {
        Api api = new Api();
        InMemoryTokenStore store = new InMemoryTokenStore();
        AuthSessionManager manager = manager(api, store);
        signIn(manager, "alice");
        api.duringResponse = () -> signIn(manager, "alice");
        assertEquals(AppResult.State.SUCCESS, manager.deleteAccount(0, "fake", null).getState());
        assertTrue(manager.getCurrentSession().isGuest());
        assertNull(store.loadTokens("alice"));
    }

}
