package com.example.julang.rework.server;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

public class BackendEndpointConfigTest {

    @Test
    public void allowsHttpsInRelease() {
        BackendEndpointConfig cfg = BackendEndpointConfig.create(
                "https://api.julang.id/",
                BackendEndpointConfig.Environment.PRODUCTION,
                false);
        assertEquals("https://api.julang.id", cfg.getBaseUrl());
        assertEquals("https://api.julang.id/api/v1/auth/login", cfg.endpointUrl("/api/v1/auth/login"));
    }

    @Test
    public void rejectsCleartextHttpInRelease() {
        assertThrows(SecurityException.class, () -> BackendEndpointConfig.create(
                "http://10.0.2.2:8080",
                BackendEndpointConfig.Environment.PRODUCTION,
                false));
        assertThrows(SecurityException.class, () -> BackendEndpointConfig.create(
                "https://api.julang.id",
                BackendEndpointConfig.Environment.DEBUG_LOCAL,
                false));
    }

    @Test
    public void restrictsDebugCleartextToLoopbackAndEmulatorHostsOnly() {
        BackendEndpointConfig emulator = BackendEndpointConfig.create(
                "http://10.0.2.2:8080",
                BackendEndpointConfig.Environment.DEBUG_LOCAL,
                true);
        assertEquals("http://10.0.2.2:8080", emulator.getBaseUrl());

        BackendEndpointConfig localhost = BackendEndpointConfig.create(
                "http://127.0.0.1:8080",
                BackendEndpointConfig.Environment.DEBUG_LOCAL,
                true);
        assertEquals("http://127.0.0.1:8080", localhost.getBaseUrl());

        assertThrows(SecurityException.class, () -> BackendEndpointConfig.create(
                "http://192.168.1.55:8080",
                BackendEndpointConfig.Environment.DEBUG_LOCAL,
                true));
    }

    @Test
    public void rejectsEmbeddedCredentialsAndUnsafePaths() {
        assertThrows(SecurityException.class, () -> BackendEndpointConfig.create(
                "https://user:pass@api.julang.id",
                BackendEndpointConfig.Environment.PRODUCTION,
                false));
        assertThrows(IllegalArgumentException.class, () -> {
            BackendEndpointConfig cfg = BackendEndpointConfig.debugEmulatorDefault();
            cfg.endpointUrl("/api/v1/../admin");
        });
    }
}
