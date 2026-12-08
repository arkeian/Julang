package com.example.julang.rework.server;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Pure-Java log sanitizer preventing credential, token, and precise coordinate leaks ([SEC018]).
 */
public final class LogRedactor {

    private static final String REDACTED = "[REDACTED]";
    private static final Pattern BEARER_PATTERN =
            Pattern.compile("(?i)Bearer\\s+[A-Za-z0-9._~+/=-]+");
    private static final Pattern JWT_PATTERN =
            Pattern.compile("\\beyJ[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+\\b");
    private static final Pattern JSON_SECRET_FIELD = Pattern.compile(
            "(?i)\"(password|passwordHash|accessToken|refreshToken|idToken|token|secret|authorization|recoveryToken)\"\\s*:\\s*\"[^\"]*\"");

    private static final Set<String> SENSITIVE_KEYS = new HashSet<>(Arrays.asList(
            "authorization", "password", "passwordhash", "token", "accesstoken",
            "refreshtoken", "idtoken", "secret", "jwt", "cookie", "credential", "recoverytoken"));

    private LogRedactor() {
    }

    public static String redact(String raw) {
        if (raw == null || raw.isEmpty()) {
            return raw;
        }
        String sanitized = BEARER_PATTERN.matcher(raw).replaceAll("Bearer " + REDACTED);
        sanitized = JWT_PATTERN.matcher(sanitized).replaceAll(REDACTED);
        sanitized = JSON_SECRET_FIELD.matcher(sanitized).replaceAll("\"$1\":\"" + REDACTED + "\"");
        return sanitized;
    }

    public static String redactKeyValue(String key, String value) {
        if (key != null) {
            String norm = key.replace("_", "").replace("-", "").toLowerCase(Locale.ROOT);
            if (SENSITIVE_KEYS.contains(norm)) {
                return REDACTED;
            }
        }
        return redact(value);
    }

    /**
     * Rounds coordinates to ~1.1 km precision (2 decimals) for safe diagnostic logging.
     */
    public static String redactCoordinate(double latitude, double longitude) {
        return String.format(Locale.US, "~%.2f,~%.2f", latitude, longitude);
    }
}
