package com.example.julang.rework.auth;

import com.example.julang.rework.core.contracts.AccountRef;
import com.example.julang.rework.core.contracts.AppResult;
import com.example.julang.rework.core.contracts.DataProvenance;
import com.example.julang.rework.server.BackendEndpointConfig;
import com.example.julang.rework.server.HttpAuthApiClient;
import com.example.julang.rework.settings.JulangPreferencesStore;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class AuthSessionManagerTest {

    private static final class MapKeyValueBackend implements JulangPreferencesStore.KeyValueBackend {
        private final Map<String, Object> data = new HashMap<>();

        @Override public String getString(String key, String def) {
            Object v = data.get(key);
            return v instanceof String ? (String) v : def;
        }
        @Override public int getInt(String key, int def) {
            Object v = data.get(key);
            return v instanceof Integer ? (Integer) v : def;
        }
        @Override public boolean getBoolean(String key, boolean def) {
            Object v = data.get(key);
            return v instanceof Boolean ? (Boolean) v : def;
        }
        @Override public void putString(String key, String value) { data.put(key, value); }
        @Override public void putInt(String key, int value) { data.put(key, value); }
        @Override public void putBoolean(String key, boolean value) { data.put(key, value); }
        @Override public void clearAll() { data.clear(); }
    }

    private ServerSocket server;
    private Thread serverThread;
    private volatile boolean serverRunning;
    private int port;
    private final AtomicBoolean revokeRefresh = new AtomicBoolean(false);
    private final AtomicInteger logoutCalls = new AtomicInteger(0);
    private final AtomicInteger refreshCalls = new AtomicInteger(0);

    @Before
    public void startMockBackend() throws IOException {
        server = new ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"));
        port = server.getLocalPort();
        serverRunning = true;
        serverThread = new Thread(() -> {
            while (serverRunning && !server.isClosed()) {
                try (Socket client = server.accept()) {
                    handleConnection(client);
                } catch (IOException ignored) {
                    if (!serverRunning) {
                        break;
                    }
                }
            }
        }, "w03-mock-http");
        serverThread.setDaemon(true);
        serverThread.start();
    }

    @After
    public void stopMockBackend() {
        stopServerSocket();
    }

    private void stopServerSocket() {
        serverRunning = false;
        if (server != null && !server.isClosed()) {
            try {
                server.close();
            } catch (IOException ignored) {
            }
        }
        if (serverThread != null && serverThread != Thread.currentThread()) {
            try {
                serverThread.join(1000);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
        }
    }

    private void handleConnection(Socket client) throws IOException {
        BufferedReader reader = new BufferedReader(
                new InputStreamReader(client.getInputStream(), StandardCharsets.UTF_8));
        String requestLine = reader.readLine();
        if (requestLine == null || requestLine.isEmpty()) {
            return;
        }
        String[] parts = requestLine.split(" ");
        String method = parts.length > 0 ? parts[0] : "GET";
        String path = parts.length > 1 ? parts[1] : "/";

        int contentLength = 0;
        String line;
        while ((line = reader.readLine()) != null && !line.isEmpty()) {
            String lower = line.toLowerCase();
            if (lower.startsWith("content-length:")) {
                try {
                    contentLength = Integer.parseInt(line.substring("content-length:".length()).trim());
                } catch (NumberFormatException ignored) {
                }
            }
        }
        String body = "";
        if (contentLength > 0) {
            char[] buf = new char[contentLength];
            int read = 0;
            while (read < contentLength) {
                int n = reader.read(buf, read, contentLength - read);
                if (n < 0) {
                    break;
                }
                read += n;
            }
            body = new String(buf, 0, read);
        }

        int status = 404;
        String json = "{\"ok\":false,\"contractVersion\":\"v1\",\"data\":null,\"error\":{\"code\":\"NOT_FOUND\",\"message\":\"Not found\",\"retryable\":false},\"meta\":{\"timestampEpochMs\":1}}";
        if (path.endsWith("/api/v1/auth/register")) {
            if (body.contains("dup@example.id")) {
                status = 409;
                json = "{\"ok\":false,\"contractVersion\":\"v1\",\"data\":null,\"error\":{\"code\":\"CONFLICT\",\"message\":\"Pendaftaran tidak dapat diproses\",\"retryable\":false},\"meta\":{\"timestampEpochMs\":1}}";
            } else {
                status = 201;
                json = authSuccessJson("u_sari01", "sari_01", "Sari", "sess_sari01", "acc_1", "ref_1", true);
            }
        } else if (path.endsWith("/api/v1/auth/login")) {
            if (body.contains("budi@example.id")) {
                status = 200;
                json = authSuccessJson("u_budi02", "budi_02", "Budi", "sess_budi02", "acc_b1", "ref_b1", false);
            } else {
                status = 401;
                json = "{\"ok\":false,\"contractVersion\":\"v1\",\"data\":null,\"error\":{\"code\":\"UNAUTHORIZED\",\"message\":\"Email atau kata sandi tidak valid\",\"retryable\":false},\"meta\":{\"timestampEpochMs\":1}}";
            }
        } else if (path.endsWith("/api/v1/auth/refresh")) {
            refreshCalls.incrementAndGet();
            if (revokeRefresh.get()) {
                status = 401;
                json = "{\"ok\":false,\"contractVersion\":\"v1\",\"data\":null,\"error\":{\"code\":\"UNAUTHORIZED\",\"message\":\"Sesi dicabut\",\"retryable\":false},\"meta\":{\"timestampEpochMs\":1}}";
            } else {
                status = 200;
                json = authSuccessJson("u_sari01", "sari_01", "Sari", "sess_sari01", "acc_2", "ref_2", true);
            }
        } else if (path.endsWith("/api/v1/auth/logout")) {
            logoutCalls.incrementAndGet();
            status = 200;
            json = "{\"ok\":true,\"contractVersion\":\"v1\",\"data\":{\"loggedOut\":true},\"error\":null,\"meta\":{\"timestampEpochMs\":1}}";
        } else if (path.endsWith("/api/v1/users/me")) {
            if ("DELETE".equalsIgnoreCase(method)) {
                status = 200;
                json = "{\"ok\":true,\"contractVersion\":\"v1\",\"data\":{\"deleted\":true},\"error\":null,\"meta\":{\"timestampEpochMs\":1}}";
            } else {
                status = 200;
                json = "{\"ok\":true,\"contractVersion\":\"v1\",\"data\":{\"user\":{\"userId\":\"u_sari01\",\"username\":\"sari_01\",\"email\":\"sari@example.id\",\"displayName\":\"Sari\",\"bio\":\"\",\"interests\":[],\"language\":\"id\",\"privacy\":{\"profileVisibility\":\"PUBLIC\",\"remoteAiConsent\":true}}},\"error\":null,\"meta\":{\"timestampEpochMs\":1}}";
            }
        }

        byte[] payload = json.getBytes(StandardCharsets.UTF_8);
        String header = "HTTP/1.1 " + status + " OK\r\n"
                + "Content-Type: application/json\r\n"
                + "Content-Length: " + payload.length + "\r\n"
                + "Connection: close\r\n\r\n";
        OutputStream out = client.getOutputStream();
        out.write(header.getBytes(StandardCharsets.US_ASCII));
        out.write(payload);
        out.flush();
    }

    private AuthSessionManager createManager(boolean releaseBuild, InMemoryTokenStore tokenStore, JulangPreferencesStore prefs) {
        BackendEndpointConfig cfg = BackendEndpointConfig.create(
                "http://127.0.0.1:" + port,
                BackendEndpointConfig.Environment.DEBUG_LOCAL,
                true);
        AuthSessionManager mgr = new AuthSessionManager(
                new HttpAuthApiClient(cfg),
                tokenStore,
                new GoogleSignInBridge(null, releaseBuild),
                releaseBuild);
        if (prefs != null) {
            mgr.attachPreferencesStore(prefs);
        }
        return mgr;
    }

    @Test
    public void startsAsGuestAndRequiresConsentBeforeRegister() {
        InMemoryTokenStore store = new InMemoryTokenStore();
        AuthSessionManager mgr = createManager(false, store, null);
        assertTrue(mgr.getCurrentSession().isGuest());
        assertFalse(mgr.getCurrentAccountRef().canWriteRemote());

        AppResult<AuthSession> noConsent = mgr.registerWithEmail(
                "sari_01", "sari@example.id", "SandiKuat1", "Sari",
                new ConsentPolicyState(false, true, false, 1L));
        assertEquals(AppResult.State.ERROR, noConsent.getState());
        assertTrue(mgr.getCurrentSession().isGuest());
    }

    @Test
    public void registersRefreshesHandlesRevocationSwitchesAndDeletesAccount() {
        InMemoryTokenStore store = new InMemoryTokenStore();
        JulangPreferencesStore prefs = new JulangPreferencesStore(
                new MapKeyValueBackend(),
                new MapKeyValueBackend());
        AuthSessionManager mgr = createManager(false, store, prefs);

        // Register Sari with remoteAiConsent = true
        AppResult<AuthSession> reg = mgr.registerWithEmail(
                "sari_01", "sari@example.id", "SandiKuat1", "Sari",
                new ConsentPolicyState(true, true, true, 1L));
        assertEquals(AppResult.State.SUCCESS, reg.getState());
        assertEquals("u_sari01", mgr.getCurrentAccountRef().getUserId());
        assertTrue(prefs.snapshot().remoteAiConsent);

        // Expired token triggers refresh rotation
        long pastExpiry = System.currentTimeMillis() + 1_000_000L;
        AppResult<String> refreshed = mgr.ensureFreshAccessToken(pastExpiry);
        assertEquals(AppResult.State.SUCCESS, refreshed.getState());
        assertEquals("acc_2", refreshed.getData());
        assertEquals(1, refreshCalls.get());

        // Login second account (Budi) and switch back to Sari
        AppResult<AuthSession> budi = mgr.loginWithEmail("budi@example.id", "SandiBudi1");
        assertEquals(AppResult.State.SUCCESS, budi.getState());
        assertEquals(2, mgr.listSavedAccountIds().size());
        assertEquals("u_budi02", mgr.getCurrentAccountRef().getUserId());

        AppResult<AuthSession> switched = mgr.switchAccount("u_sari01");
        assertEquals(AppResult.State.SUCCESS, switched.getState());
        assertEquals("u_sari01", mgr.getCurrentAccountRef().getUserId());

        // Revoked refresh token forces wipe + revert to guest
        revokeRefresh.set(true);
        AppResult<String> revoked = mgr.ensureFreshAccessToken(System.currentTimeMillis() + 2_000_000L);
        assertEquals(AppResult.State.UNAUTHORIZED, revoked.getState());
        assertTrue(mgr.getCurrentSession().isGuest());
        assertNull(store.loadTokens("u_sari01"));

        // Switch to Budi, then delete Budi's account permanently
        assertEquals(AppResult.State.SUCCESS, mgr.switchAccount("u_budi02").getState());
        AppResult<Boolean> deleted = mgr.deleteAccount(System.currentTimeMillis(), "SandiBudi1", null);
        assertEquals(AppResult.State.SUCCESS, deleted.getState());
        assertTrue(mgr.getCurrentSession().isGuest());
        assertNull(store.loadTokens("u_budi02"));
        assertFalse(prefs.snapshot().remoteAiConsent);
    }

    @Test
    public void logoutWipesTokensAndGoogleBridgeFailsClosedWhenUnconfigured() {
        InMemoryTokenStore store = new InMemoryTokenStore();
        AuthSessionManager mgr = createManager(false, store, null);

        AppResult<AuthSession> googleRes = mgr.signInWithGoogle(
                new GoogleSignInBridge.GoogleSignInRequest("", "", false),
                new ConsentPolicyState(true, true, false, 1L),
                DataProvenance.PROVIDER_LIVE);
        assertEquals(AppResult.State.ERROR, googleRes.getState());
        assertFalse(mgr.isGoogleSignInConfigured());

        mgr.loginWithEmail("budi@example.id", "SandiBudi1");
        assertNotNull(store.loadTokens("u_budi02"));

        mgr.logout();
        assertEquals(1, logoutCalls.get());
        assertTrue(mgr.getCurrentSession().isGuest());
        assertNull(store.loadTokens("u_budi02"));
    }

    @Test
    public void blocksFixtureIdentityInReleaseBuildAndReportsOfflineWhenServerDown() {
        InMemoryTokenStore store = new InMemoryTokenStore();
        AuthSessionManager releaseMgr = new AuthSessionManager(
                new HttpAuthApiClient(BackendEndpointConfig.create(
                        "http://127.0.0.1:" + port,
                        BackendEndpointConfig.Environment.DEBUG_LOCAL,
                        true)),
                store,
                new GoogleSignInBridge(null, true),
                true);

        AccountRef fixtureRef = AccountRef.authenticated(
                "u_fixture_1", AccountRef.Role.MEMBER, "sess_fix", "Demo");
        AuthSession.UserProfile profile = new AuthSession.UserProfile(
                "u_fixture_1", "demo", null, "Demo", "", null,
                Collections.emptyList(), "id", AuthSession.ProfileVisibility.PUBLIC, false);
        TokenPair tokens = new TokenPair("tok", "ref", System.currentTimeMillis() + 60_000L, "sess_fix");

        assertThrows(SecurityException.class,
                () -> releaseMgr.signInWithDebugFixture(fixtureRef, profile, tokens));

        // Stop server to verify OFFLINE fallback
        stopServerSocket();
        AppResult<AuthSession> offlineRes = releaseMgr.loginWithEmail("budi@example.id", "SandiBudi1");
        assertEquals(AppResult.State.OFFLINE, offlineRes.getState());
    }

    private static String authSuccessJson(
            String userId, String username, String displayName,
            String sid, String access, String refresh, boolean remoteAi) {
        return "{\"ok\":true,\"contractVersion\":\"v1\",\"data\":{"
                + "\"accountRef\":{\"userId\":\"" + userId + "\",\"role\":\"MEMBER\",\"guest\":false,\"sessionContextId\":\"" + sid + "\",\"displayName\":\"" + displayName + "\"},"
                + "\"user\":{\"userId\":\"" + userId + "\",\"username\":\"" + username + "\",\"email\":\"" + username + "@example.id\",\"displayName\":\"" + displayName + "\",\"bio\":\"\",\"interests\":[],\"language\":\"id\",\"privacy\":{\"profileVisibility\":\"PUBLIC\",\"remoteAiConsent\":" + remoteAi + "}},"
                + "\"tokens\":{\"accessToken\":\"" + access + "\",\"refreshToken\":\"" + refresh + "\",\"expiresInSec\":900,\"sessionContextId\":\"" + sid + "\"}"
                + "},\"error\":null,\"meta\":{\"timestampEpochMs\":1}}";
    }
}
