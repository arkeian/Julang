package com.example.julang.data;

import org.junit.Test;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

public final class HttpFetcherTest {
    private static final class Server implements AutoCloseable {
        final ServerSocket socket = new ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"));
        final AtomicInteger requests = new AtomicInteger();
        final Thread worker;

        Server(String headers, byte[] body) throws IOException {
            worker = new Thread(() -> {
                while (!socket.isClosed()) {
                    try (Socket client = socket.accept()) {
                        client.setSoTimeout(2000);
                        BufferedReader input = new BufferedReader(new InputStreamReader(
                                client.getInputStream(), StandardCharsets.UTF_8));
                        String line;
                        while ((line = input.readLine()) != null && !line.isEmpty()) { }
                        requests.incrementAndGet();
                        client.getOutputStream().write((headers + "\r\nConnection: close\r\n\r\n")
                                .getBytes(StandardCharsets.UTF_8));
                        client.getOutputStream().write(body);
                    } catch (IOException closedByBoundedReader) {
                        // An oversized response is intentionally abandoned by the client.
                    }
                }
            });
            worker.setDaemon(true);
            worker.start();
        }

        String url() { return "http://127.0.0.1:" + socket.getLocalPort() + "/test"; }
        @Override public void close() throws Exception { socket.close(); worker.join(2000); }
    }

    @Test public void preservesUtf8AndLineBreaks() throws Exception {
        String body = "{\n\"name\":\"Candi Prambanan – été\"\n}";
        try (Server server = new Server("HTTP/1.1 200 OK", body.getBytes(StandardCharsets.UTF_8))) {
            assertEquals(body, HttpFetcher.getSync(server.url()));
        }
    }

    @Test public void refusesRedirectBeforeForwardingCredentials() throws Exception {
        try (Server server = new Server("HTTP/1.1 302 Found\r\nLocation: /other", new byte[0])) {
            assertEquals("HTTP 302", assertThrows(IOException.class,
                    () -> HttpFetcher.getSync(server.url(), Map.of("X-Goog-Api-Key", "test-only"))).getMessage());
            assertEquals(1, server.requests.get());
        }
    }

    @Test public void rejectsDeclaredAndStreamingOversizeResponses() throws Exception {
        try (Server server = new Server("HTTP/1.1 200 OK\r\nContent-Length: "
                + (HttpFetcher.MAX_RESPONSE_BYTES + 1), new byte[0])) {
            assertEquals("Response too large", assertThrows(IOException.class,
                    () -> HttpFetcher.getSync(server.url())).getMessage());
        }
        try (Server server = new Server("HTTP/1.1 200 OK", new byte[HttpFetcher.MAX_RESPONSE_BYTES + 1])) {
            assertEquals("Response too large", assertThrows(IOException.class,
                    () -> HttpFetcher.getSync(server.url())).getMessage());
        }
    }

    @Test public void providerErrorBodyNeverEntersUiError() throws Exception {
        try (Server server = new Server("HTTP/1.1 403 Forbidden",
                "private-token user-query".getBytes(StandardCharsets.UTF_8))) {
            assertEquals("HTTP 403", assertThrows(IOException.class,
                    () -> HttpFetcher.getSync(server.url())).getMessage());
        }
    }
}
