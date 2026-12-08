package com.example.julang.rework.core.contracts;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Trust-boundary identifier and safe URI validation shared across Julang packages.
 */
public final class ContractIds {

    public static final String CONTRACT_VERSION = "v1";
    private static final Pattern SAFE_ID = Pattern.compile("^[a-z][a-z0-9_-]{1,63}$");
    private static final Pattern SHA256_HEX = Pattern.compile("^[a-f0-9]{64}$");

    private ContractIds() {
    }

    public static boolean isValidId(String id) {
        return id != null && SAFE_ID.matcher(id).matches();
    }

    public static String requireValidId(String fieldName, String id) {
        if (!isValidId(id)) {
            throw new IllegalArgumentException(
                    "Invalid " + fieldName + ": must match ^[a-z][a-z0-9_-]{1,63}$");
        }
        return id;
    }

    public static String requireNonBlank(String fieldName, String value) {
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException(fieldName + " must not be blank");
        }
        return value.trim();
    }

    public static boolean isValidSha256(String digest) {
        return digest != null && SHA256_HEX.matcher(digest).matches();
    }

    public static String requireValidSha256(String fieldName, String digest) {
        if (!isValidSha256(digest)) {
            throw new IllegalArgumentException(fieldName + " must be a 64-char lowercase SHA-256 hex");
        }
        return digest;
    }

    /**
     * Validates a URI or relative asset path against traversal and active schemes.
     */
    public static String requireSafeUri(String fieldName, String uri) {
        String clean = requireNonBlank(fieldName, uri);
        String lower = clean.toLowerCase(Locale.ROOT);
        if (lower.startsWith("javascript:")
                || lower.startsWith("data:")
                || lower.startsWith("vbscript:")
                || lower.startsWith("file:")) {
            throw new IllegalArgumentException("Unsafe URI scheme in " + fieldName);
        }
        if (clean.contains("..") || clean.contains("\\")) {
            throw new IllegalArgumentException("Path traversal token rejected in " + fieldName);
        }
        boolean allowed = lower.startsWith("https://")
                || lower.startsWith("julang://")
                || lower.startsWith("asset://")
                || lower.startsWith("content://")
                || lower.startsWith("assets/");
        if (!allowed) {
            throw new IllegalArgumentException("Unsupported URI prefix in " + fieldName);
        }
        return clean;
    }
}
