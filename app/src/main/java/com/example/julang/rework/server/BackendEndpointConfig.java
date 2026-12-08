package com.example.julang.rework.server;

import java.net.URI;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Build-aware backend endpoint configuration enforcing HTTPS in release
 * and restricting debug cleartext HTTP strictly to local emulator/loopback hosts ([SEC007], [SEC008]).
 */
public final class BackendEndpointConfig {

    public enum Environment {
        DEBUG_LOCAL,
        STAGING,
        PRODUCTION
    }

    private static final Set<String> DEBUG_CLEARTEXT_HOSTS = Collections.unmodifiableSet(
            new HashSet<>(Arrays.asList("10.0.2.2", "127.0.0.1", "localhost")));

    private final String baseUrl;
    private final Environment environment;
    private final boolean debugBuild;

    private BackendEndpointConfig(String baseUrl, Environment environment, boolean debugBuild) {
        this.baseUrl = baseUrl;
        this.environment = environment;
        this.debugBuild = debugBuild;
    }

    public static BackendEndpointConfig create(String rawBaseUrl, Environment environment, boolean isDebugBuild) {
        if (environment == null) {
            throw new IllegalArgumentException("environment must not be null");
        }
        if (!isDebugBuild && environment == Environment.DEBUG_LOCAL) {
            throw new SecurityException("DEBUG_LOCAL environment is forbidden in release builds");
        }
        if (rawBaseUrl == null || rawBaseUrl.trim().isEmpty()) {
            throw new IllegalArgumentException("baseUrl must not be blank");
        }

        String trimmed = rawBaseUrl.trim();
        if (trimmed.contains("..") || trimmed.contains("\\")) {
            throw new IllegalArgumentException("Unsafe path tokens in baseUrl");
        }

        URI uri = URI.create(trimmed);
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!"https".equals(scheme) && !"http".equals(scheme)) {
            throw new IllegalArgumentException("Unsupported scheme in baseUrl: " + scheme);
        }
        if (uri.getRawUserInfo() != null) {
            throw new SecurityException("Embedded credentials in baseUrl are forbidden");
        }
        if (uri.getRawQuery() != null || uri.getRawFragment() != null) {
            throw new IllegalArgumentException("baseUrl must not include query or fragment");
        }

        String host = uri.getHost();
        if (host == null || host.trim().isEmpty()) {
            throw new IllegalArgumentException("baseUrl must include a valid host");
        }
        String normalizedHost = host.toLowerCase(Locale.ROOT);

        if ("http".equals(scheme)) {
            if (!isDebugBuild) {
                throw new SecurityException("Cleartext HTTP endpoint is forbidden in release builds");
            }
            if (!DEBUG_CLEARTEXT_HOSTS.contains(normalizedHost)) {
                throw new SecurityException(
                        "Cleartext HTTP in debug is restricted to localhost, 127.0.0.1, or 10.0.2.2");
            }
        }

        String normalized = trimmed.endsWith("/") ? trimmed.substring(0, trimmed.length() - 1) : trimmed;
        return new BackendEndpointConfig(normalized, environment, isDebugBuild);
    }

    public static BackendEndpointConfig debugEmulatorDefault() {
        return create("http://10.0.2.2:8080", Environment.DEBUG_LOCAL, true);
    }

    public String getBaseUrl() {
        return baseUrl;
    }

    public Environment getEnvironment() {
        return environment;
    }

    public boolean isDebugBuild() {
        return debugBuild;
    }

    public String endpointUrl(String relativePath) {
        if (relativePath == null || !relativePath.startsWith("/") || relativePath.contains("..")) {
            throw new IllegalArgumentException("relativePath must start with '/' and not contain '..'");
        }
        return baseUrl + relativePath;
    }
}
