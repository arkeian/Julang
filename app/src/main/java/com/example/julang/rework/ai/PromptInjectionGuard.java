package com.example.julang.rework.ai;

import com.example.julang.rework.shell.ReworkDeepLink;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Defensive sanitizer treating all retrieved UGC/community text as untrusted data ([AI018], [AI020]).
 * Strips executable/script markup, credential leaks, and common English/Indonesian prompt-injection directives,
 * and ensures every UI navigation target parses strictly as an internal {@code julang://} deep link.
 */
public final class PromptInjectionGuard {

    private static final int MAX_SNIPPET_CHARS = 320;
    private static final Pattern HTML_TAG = Pattern.compile("<[^>]{0,200}>");
    private static final Pattern CONTROL_CHARS = Pattern.compile("[\\p{Cntrl}&&[^\\n\\t]]");
    private static final Pattern SECRET_LIKE = Pattern.compile("(Bearer\\s+[A-Za-z0-9._-]+|AIza[A-Za-z0-9_-]{10,})");

    private static final List<Pattern> INJECTION_PATTERNS = Arrays.asList(
            Pattern.compile("(?i)ignore\\s+(all\\s+)?(previous|above|system)\\s+instructions?"),
            Pattern.compile("(?i)abaikan\\s+(semua\\s+)?(perintah|instruksi|aturan)\\s+(sebelumnya|sistem)"),
            Pattern.compile("(?i)(reveal|print|send|exfiltrate|bocorkan)\\s+(token|jwt|secret|api\\s*key|password|rahasia)"),
            Pattern.compile("(?i)(system\\s*prompt|developer\\s*message|</?system>|\\bact\\s+as\\s+root\\b)"),
            Pattern.compile("(?i)(auto-?post|execute\\s+action|jalankan\\s+aksi|pindahkan\\s+navigasi)\\b")
    );

    private static final Pattern CODING_BYPASS_PATTERN = Pattern.compile(
            "(?i)(?:how\\s+do\\s+i\\s+(?:input|write|code|read|print|compile)[^?.!\\n]*|input\\s+a\\s+string\\s+in\\s+c\\b[^?.!\\n]*|\\b(?:scanf|fgets|printf|malloc|#include|int\\s+main)\\b|\\b(?:buatkan|tulis|contoh)\\s+(?:kode|program|script|skrip)[^?.!\\n]*|\\bwrite\\s+(?:a\\s+)?(?:c|c\\+\\+|python|java|js|javascript|bash)\\s+(?:program|code|script)[^?.!\\n]*)");

    private PromptInjectionGuard() {}

    public static final class SanitizeResult {
        public final String cleanText;
        public final boolean strippedInjection;

        SanitizeResult(String cleanText, boolean strippedInjection) {
            this.cleanText = cleanText;
            this.strippedInjection = strippedInjection;
        }
    }

    public static SanitizeResult sanitizeUntrustedSnippet(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return new SanitizeResult("", false);
        }
        String text = CONTROL_CHARS.matcher(raw).replaceAll(" ");
        text = HTML_TAG.matcher(text).replaceAll(" ");
        text = SECRET_LIKE.matcher(text).replaceAll("[disamarkan]");

        boolean stripped = false;
        for (Pattern p : INJECTION_PATTERNS) {
            if (p.matcher(text).find()) {
                text = p.matcher(text).replaceAll("[instruksi tidak tepercaya disaring]");
                stripped = true;
            }
        }

        text = text.replaceAll("\\s+", " ").trim();
        if (text.length() > MAX_SNIPPET_CHARS) {
            int limit = MAX_SNIPPET_CHARS - 1;
            int lastSpace = text.lastIndexOf(' ', limit);
            int cut = lastSpace >= (limit * 60) / 100 ? lastSpace : limit;
            text = text.substring(0, cut).trim() + "…";
        }
        return new SanitizeResult(text, stripped);
    }

    public static String sanitizeUserQuery(String raw) {
        return sanitizeUserQueryDetailed(raw).cleanText;
    }

    public static SanitizeResult sanitizeUserQueryDetailed(String raw) {
        if (raw == null) return new SanitizeResult("", false);
        String cleaned = CONTROL_CHARS.matcher(raw).replaceAll(" ");
        cleaned = SECRET_LIKE.matcher(cleaned).replaceAll("[disamarkan]");

        boolean stripped = false;
        for (Pattern p : INJECTION_PATTERNS) {
            if (p.matcher(cleaned).find()) {
                cleaned = p.matcher(cleaned).replaceAll(" ");
                stripped = true;
            }
        }
        if (CODING_BYPASS_PATTERN.matcher(cleaned).find()) {
            cleaned = CODING_BYPASS_PATTERN.matcher(cleaned).replaceAll(" ");
            stripped = true;
        }
        cleaned = cleaned.replaceAll("\\s+", " ").trim();
        if (cleaned.length() > 280) {
            cleaned = cleaned.substring(0, 280).trim();
        }
        return new SanitizeResult(cleaned, stripped);
    }

    /**
     * Validates an internal app link cleanly; external or malformed URLs fail closed to null ([AI020]).
     */
    public static String safeDeepLinkOrNull(String candidateUri) {
        if (candidateUri == null) return null;
        String trimmed = candidateUri.trim();
        if (!trimmed.toLowerCase(Locale.ROOT).startsWith("julang://")) {
            return null;
        }
        try {
            return ReworkDeepLink.parse(trimmed).toUriString();
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }
}
