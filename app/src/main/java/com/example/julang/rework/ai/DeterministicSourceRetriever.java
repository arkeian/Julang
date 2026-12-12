package com.example.julang.rework.ai;

import com.example.julang.rework.core.contracts.AccountRef;
import com.example.julang.rework.core.contracts.DataProvenance;
import com.example.julang.rework.core.contracts.SourceRef;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure-Java authorized full-text retriever ([AI003], [AI004], [AI017], [AI018]).
 * Filters every candidate SourceRef BEFORE scoring so private, deleted, hidden,
 * or blocked authors can never influence ranking or model prompts.
 */
public final class DeterministicSourceRetriever {

    public static final long STALE_THRESHOLD_MS = 14L * 24L * 60L * 60L * 1000L;
    private static final int MAX_RESULTS = 6;
    private static final float MIN_RELEVANCE_SCORE = 1.0f;

    private static final Pattern WORD_PATTERN = Pattern.compile("[\\p{L}\\p{Nd}]{2,}");

    private static final Set<String> INDONESIAN_STOPWORDS = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            "ada", "adalah", "agar", "apa", "apakah", "atau", "bagaimana", "bagi", "bisa",
            "buat", "cari", "dan", "dari", "dengan", "di", "ke", "ini", "itu", "jika",
            "juga", "kalau", "kami", "kamu", "kapan", "ke", "kita", "lagi", "mana",
            "masih", "mau", "mengenai", "menurut", "nya", "oleh", "pada", "para",
            "saja", "sama", "saya", "sedang", "siapa", "sudah", "tahu", "tak", "tentang",
            "terdekat", "tidak", "tolong", "untuk", "yang"
    )));

    private DeterministicSourceRetriever() {}

    public static final class RetrievalOutput {
        public final List<AiModels.AiSourceCard> cards;
        public final boolean injectionSignalsFiltered;

        RetrievalOutput(List<AiModels.AiSourceCard> cards, boolean injectionSignalsFiltered) {
            this.cards = Collections.unmodifiableList(cards);
            this.injectionSignalsFiltered = injectionSignalsFiltered;
        }
    }

    public static RetrievalOutput retrieve(
            List<SourceRef> corpus,
            AccountRef requester,
            Set<String> blockedAuthorIds,
            Set<String> deletedAuthorIds,
            String rawQuery,
            String activePlaceId,
            long nowEpochMs) {
        PromptInjectionGuard.SanitizeResult querySanitized =
                PromptInjectionGuard.sanitizeUserQueryDetailed(rawQuery);
        if (corpus == null || corpus.isEmpty()) {
            return new RetrievalOutput(Collections.emptyList(), querySanitized.strippedInjection);
        }
        String query = querySanitized.cleanText;
        List<String> queryTokens = tokenizeMeaningful(query);
        if (queryTokens.isEmpty()) {
            return new RetrievalOutput(Collections.emptyList(), querySanitized.strippedInjection);
        }

        String lowerQuery = query.toLowerCase(Locale.ROOT);
        Set<String> blocked = blockedAuthorIds == null ? Collections.emptySet() : blockedAuthorIds;
        Set<String> deleted = deletedAuthorIds == null ? Collections.emptySet() : deletedAuthorIds;

        List<AiModels.AiSourceCard> scored = new ArrayList<>();
        boolean filteredAnyInjection = querySanitized.strippedInjection;

        for (SourceRef src : corpus) {
            if (src == null || !src.isRetrievableBy(requester)) {
                continue;
            }
            String owner = src.getOwnerUserId();
            if (owner != null && (blocked.contains(owner) || deleted.contains(owner))) {
                continue;
            }
            PromptInjectionGuard.SanitizeResult sanitized =
                    PromptInjectionGuard.sanitizeUntrustedSnippet(src.getSnippet());
            if (sanitized.cleanText.isEmpty()) {
                continue;
            }
            if (sanitized.strippedInjection) {
                filteredAnyInjection = true;
            }

            String safeLink = PromptInjectionGuard.safeDeepLinkOrNull(src.getCanonicalLink());
            if (safeLink == null) {
                continue;
            }

            float score = scoreDocument(lowerQuery, queryTokens, sanitized.cleanText, src, activePlaceId);
            if (score < MIN_RELEVANCE_SCORE) {
                continue;
            }

            boolean outdated = src.getTimestampEpochMs() > 0L
                    && (nowEpochMs - src.getTimestampEpochMs()) > STALE_THRESHOLD_MS
                    && src.getSourceType() != SourceRef.SourceType.PLACE_CATALOG;

            AiModels.ClaimClassification classification = classify(src, outdated);
            scored.add(new AiModels.AiSourceCard(
                    src.getSourceId(),
                    src.getSourceType(),
                    src.getPlaceId(),
                    sanitized.cleanText,
                    src.getTimestampEpochMs(),
                    safeLink,
                    src.getProvenance(),
                    classification,
                    score,
                    outdated
            ));
        }

        scored.sort((a, b) -> {
            int cmp = Float.compare(b.score, a.score);
            if (cmp != 0) return cmp;
            return Long.compare(b.timestampEpochMs, a.timestampEpochMs);
        });

        List<AiModels.AiSourceCard> top = scored.size() > MAX_RESULTS
                ? new ArrayList<>(scored.subList(0, MAX_RESULTS))
                : scored;
        return new RetrievalOutput(top, filteredAnyInjection);
    }

    private static float scoreDocument(
            String lowerQuery,
            List<String> queryTokens,
            String cleanSnippet,
            SourceRef src,
            String activePlaceId) {
        String hay = cleanSnippet.toLowerCase(Locale.ROOT);
        if (src.getPlaceId() != null) {
            hay = hay + " " + src.getPlaceId().toLowerCase(Locale.ROOT).replace('_', ' ');
        }

        Set<String> docTokens = new HashSet<>(tokenizeMeaningful(hay));
        int hits = 0;
        for (String qt : queryTokens) {
            if (docTokens.contains(qt)) {
                hits++;
            }
        }
        if (hits == 0) {
            return 0f;
        }
        boolean exactPhrase = lowerQuery.length() >= 8 && hay.contains(lowerQuery);
        if (queryTokens.size() >= 2 && hits < 2 && !exactPhrase) {
            return 0f;
        }

        float coverage = (float) hits / Math.max(1, queryTokens.size());
        float score = hits * 1.15f + coverage * 1.5f;

        if (exactPhrase) {
            score += 1.6f;
        }
        if (activePlaceId != null && activePlaceId.equals(src.getPlaceId())) {
            score += 0.9f;
        }
        if (src.getProvenance() == DataProvenance.VERIFIED_CATALOG) {
            score += 0.35f;
        }
        return score;
    }

    private static AiModels.ClaimClassification classify(SourceRef src, boolean outdated) {
        if (outdated) {
            return AiModels.ClaimClassification.OUTDATED_REPORT;
        }
        if (src.getSourceType() == SourceRef.SourceType.PLACE_CATALOG
                && src.getProvenance() == DataProvenance.VERIFIED_CATALOG) {
            return AiModels.ClaimClassification.VERIFIED_METADATA;
        }
        if (src.getProvenance() == DataProvenance.MODEL_INFERENCE) {
            return AiModels.ClaimClassification.MODEL_INFERENCE;
        }
        if (src.getSourceType() == SourceRef.SourceType.PLACE_CATALOG) {
            return AiModels.ClaimClassification.CATALOG_REFERENCE;
        }
        return AiModels.ClaimClassification.COMMUNITY_OPINION;
    }

    static List<String> tokenizeMeaningful(String input) {
        if (input == null || input.trim().isEmpty()) {
            return Collections.emptyList();
        }
        Set<String> tokens = new LinkedHashSet<>();
        Matcher m = WORD_PATTERN.matcher(input.toLowerCase(Locale.ROOT));
        while (m.find()) {
            String t = m.group();
            if (!INDONESIAN_STOPWORDS.contains(t)) {
                tokens.add(t);
            }
        }
        return new ArrayList<>(tokens);
    }
}
