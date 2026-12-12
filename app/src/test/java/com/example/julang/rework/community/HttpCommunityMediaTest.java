package com.example.julang.rework.community;

import com.example.julang.rework.auth.AuthSessionManager;
import com.example.julang.rework.auth.InMemoryTokenStore;
import com.example.julang.rework.auth.TokenPair;
import com.example.julang.rework.core.contracts.AccountRef;
import com.example.julang.rework.server.BackendEndpointConfig;
import com.example.julang.rework.server.HttpAuthApiClient;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.*;

public class HttpCommunityMediaTest {
    private static final String IMAGE = "/api/v1/community/media/m_image01";
    private final AtomicReference<String> authorization = new AtomicReference<>();
    private final AtomicInteger requests = new AtomicInteger();
    private ServerSocket server;
    private Thread serverThread;
    private AuthSessionManager sessions;
    private HttpCommunityApi api;
    private Runnable duringRequest = () -> {};
    private int status = 200;

    @Before public void setup() throws Exception {
        server = new ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"));
        BackendEndpointConfig config = BackendEndpointConfig.create(
                "http://127.0.0.1:" + server.getLocalPort(),
                BackendEndpointConfig.Environment.DEBUG_LOCAL, true);
        sessions = new AuthSessionManager(new HttpAuthApiClient(config),
                new InMemoryTokenStore(), null, false);
        api = new HttpCommunityApi(config, sessions);
        serverThread = new Thread(() -> {
            while (!server.isClosed()) {
                try (Socket socket = server.accept()) {
                    socket.setSoTimeout(2_000);
                    BufferedReader input = new BufferedReader(new InputStreamReader(
                            socket.getInputStream(), StandardCharsets.UTF_8));
                    if (input.readLine() == null) continue;
                    String line;
                    while ((line = input.readLine()) != null && !line.isEmpty()) {
                        if (line.toLowerCase(Locale.ROOT).startsWith("authorization:")) {
                            authorization.set(line.substring(line.indexOf(':') + 1).trim());
                        }
                    }
                    requests.incrementAndGet();
                    duringRequest.run();
                    String headers = "HTTP/1.1 " + status + " Test\r\nContent-Length: 3\r\n"
                            + (status == 302 ? "Location: /should-not-follow\r\n" : "")
                            + "Connection: close\r\n\r\n";
                    socket.getOutputStream().write(headers.getBytes(StandardCharsets.UTF_8));
                    socket.getOutputStream().write(new byte[]{7, 8, 9});
                } catch (IOException stopped) {
                    if (!server.isClosed()) throw new AssertionError(stopped);
                }
            }
        });
        serverThread.setDaemon(true);
        serverThread.start();
    }

    @After public void close() throws Exception { server.close(); serverThread.join(2_000); }

    private void signIn() {
        sessions.signInWithDebugFixture(
                AccountRef.authenticated("u_media01", AccountRef.Role.MEMBER, "s_media01", "Reader"),
                null, new TokenPair("test-access", "test-refresh",
                        System.currentTimeMillis() + 3_600_000L, "s_media01"));
    }

    @Test public void memberMediaRequestsCarryBearer() {
        signIn();
        assertArrayEquals(new byte[]{7, 8, 9}, api.downloadRelativeImage(IMAGE));
        assertEquals("Bearer test-access", authorization.get());
    }

    @Test public void publicMediaRemainsAvailableToGuests() {
        assertArrayEquals(new byte[]{7, 8, 9}, api.downloadRelativeImage(IMAGE));
        assertNull(authorization.get());
    }

    @Test public void accountChangeDiscardsInFlightPrivateImage() {
        signIn();
        duringRequest = sessions::continueAsGuest;
        assertNull(api.downloadRelativeImage(IMAGE));
    }

    @Test public void redirectsNeverReceiveCredentials() {
        signIn();
        status = 302;
        assertNull(api.downloadRelativeImage(IMAGE));
        assertEquals(1, requests.get());
    }

    @Test public void externalPathsNeverMakeRequests() {
        assertNull(api.downloadRelativeImage("https://example.invalid/private"));
        assertNull(api.downloadRelativeImage("/api/v1/community/media/../private"));
        assertEquals(0, requests.get());
    }
}
