package com.example.julang.rework.ai;

import com.example.julang.rework.core.contracts.AccountRef;
import com.example.julang.rework.core.contracts.AppResult;
import com.example.julang.rework.core.contracts.PreferencesContract;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Useful non-generative grounded retrieval engine ([AI005]-[AI008], [AI013]).
 * Operates completely offline without any local model download or remote API key.
 */
public final class RetrievalOnlyGroundedProvider implements AiInferenceProvider {

    public static final String STANDARD_LIMITATIONS_ID =
            "Informasi AI bersifat panduan ringkas dari catatan yang tersedia—jam buka, harga tiket, rute jalan, dan kondisi cuaca di lapangan tetap perlu dipastikan ulang.";

    @Override
    public AiModels.AiProviderMode getMode() {
        return AiModels.AiProviderMode.RETRIEVAL_ONLY;
    }

    @Override
    public AppResult<AiModels.AiAnswerResult> generateAnswer(
            String sanitizedQuery,
            String activePlaceId,
            AccountRef requester,
            PreferencesContract.PreferencesSnapshot prefs,
            DeterministicSourceRetriever.RetrievalOutput retrieval,
            AtomicBoolean canceledFlag) {
        long startNs = System.nanoTime();
        if (canceledFlag != null && canceledFlag.get()) {
            return AppResult.canceled();
        }

        List<AiModels.AiSourceCard> cards = retrieval == null
                ? java.util.Collections.emptyList()
                : retrieval.cards;
        boolean injectionFiltered = retrieval != null && retrieval.injectionSignalsFiltered;

        if (cards.isEmpty()) {
            long elapsedMs = (System.nanoTime() - startNs) / 1_000_000L;
            if (injectionFiltered && (sanitizedQuery == null || sanitizedQuery.replaceAll("[^\\p{L}\\p{Nd}]", "").isEmpty())) {
                return AppResult.success(new AiModels.AiAnswerResult(
                        false,
                        true,
                        true,
                        AiModels.ClaimClassification.MODEL_INFERENCE,
                        "Julang AI berfokus pada panduan wisata budaya, sejarah, dan rute Nusantara, sehingga tidak dapat membantu penulisan kode program atau instruksi di luar domain.",
                        STANDARD_LIMITATIONS_ID,
                        cards,
                        null,
                        AiModels.AiProviderMode.RETRIEVAL_ONLY,
                        elapsedMs
                ));
            }
            if (isUnintelligible(sanitizedQuery)) {
                return AppResult.success(new AiModels.AiAnswerResult(
                        false,
                        true,
                        injectionFiltered,
                        AiModels.ClaimClassification.MODEL_INFERENCE,
                        "Pertanyaan tersebut belum terbaca jelas. Coba tuliskan nama situs budaya, kota tujuan, atau tradisi di Indonesia yang ingin kamu ketahui.",
                        STANDARD_LIMITATIONS_ID,
                        cards,
                        null,
                        AiModels.AiProviderMode.RETRIEVAL_ONLY,
                        elapsedMs
                ));
            }
            AiModels.ForumDraftSuggestion draft = new AiModels.ForumDraftSuggestion(
                    "Tanya komunitas: " + shorten(sanitizedQuery, 72),
                    "Halo teman-teman, ada informasi terbaru tentang " + sanitizedQuery + "?",
                    activePlaceId,
                    false
            );
            String abstention = "Saya belum menemukan catatan tepercaya mengenai \"" + sanitizedQuery
                    + "\" di direktori maupun diskusi Julang. Kamu dapat membuat pertanyaan baru di Komunitas lewat draf di bawah.";
            return AppResult.success(new AiModels.AiAnswerResult(
                    false,
                    true,
                    injectionFiltered,
                    AiModels.ClaimClassification.MODEL_INFERENCE,
                    abstention,
                    STANDARD_LIMITATIONS_ID,
                    cards,
                    draft,
                    AiModels.AiProviderMode.RETRIEVAL_ONLY,
                    elapsedMs
            ));
        }

        AiModels.AiSourceCard primary = cards.get(0);
        boolean hasOutdated = false;
        AiModels.AiSourceCard firstCatalog = null;
        AiModels.AiSourceCard secondCatalog = null;
        AiModels.AiSourceCard firstThread = null;
        AiModels.AiSourceCard firstComment = null;
        AiModels.AiSourceCard secondCommunity = null;
        for (AiModels.AiSourceCard c : cards) {
            if (c.outdated) hasOutdated = true;
            if (c.sourceType == com.example.julang.rework.core.contracts.SourceRef.SourceType.PLACE_CATALOG) {
                if (firstCatalog == null) firstCatalog = c;
                else if (secondCatalog == null) secondCatalog = c;
            } else if (c.sourceType == com.example.julang.rework.core.contracts.SourceRef.SourceType.COMMENT) {
                if (firstComment == null) firstComment = c;
                else if (secondCommunity == null) secondCommunity = c;
            } else {
                if (firstThread == null) firstThread = c;
                else if (secondCommunity == null) secondCommunity = c;
            }
        }

        AiModels.AiSourceCard firstCommunity = firstThread != null ? firstThread : firstComment;
        AiModels.AiSourceCard extraCommunity = (firstThread != null && firstComment != null)
                ? firstComment
                : secondCommunity;

        StringBuilder sb = new StringBuilder();
        if (injectionFiltered) {
            sb.append("Julang AI hanya membahas wisata budaya dan perjalanan di Indonesia. Berikut informasi tepercaya yang relevan.\n\n");
        }
        if (firstCatalog != null) {
            sb.append(ensureSentence(firstCatalog.snippet));
        } else {
            sb.append(ensureSentence(primary.snippet));
        }
        if (firstCommunity != null && firstCommunity != primary) {
            String label = firstCommunity.sourceType == com.example.julang.rework.core.contracts.SourceRef.SourceType.COMMENT
                    ? "\n\nDari tanggapan penjelajah di komunitas Julang: "
                    : "\n\nDari catatan penjelajah di komunitas Julang: ";
            sb.append(label).append(ensureSentence(firstCommunity.snippet));
        } else if (firstCatalog != null && firstCommunity != null) {
            String label = firstCommunity.sourceType == com.example.julang.rework.core.contracts.SourceRef.SourceType.COMMENT
                    ? "\n\nDari tanggapan penjelajah di komunitas Julang: "
                    : "\n\nDari catatan penjelajah di komunitas Julang: ";
            sb.append(label).append(ensureSentence(firstCommunity.snippet));
        } else if (secondCatalog != null) {
            sb.append("\n\nSebagai pelengkap, ").append(lowercaseFirst(ensureSentence(secondCatalog.snippet)));
        }
        if (extraCommunity != null && extraCommunity != primary && extraCommunity != firstCommunity) {
            String label2 = extraCommunity.sourceType == com.example.julang.rework.core.contracts.SourceRef.SourceType.COMMENT
                    ? "\n\nTanggapan pengunjung lain: "
                    : "\n\nSudut pandang lain di diskusi Julang: ";
            sb.append(label2).append(ensureSentence(extraCommunity.snippet));
        }
        if (hasOutdated) {
            sb.append("\n\nSebagian catatan pengunjung berumur lebih dari 14 hari, jadi ada baiknya memastikan kondisi terbaru sebelum berangkat.");
        }

        long elapsedMs = (System.nanoTime() - startNs) / 1_000_000L;
        return AppResult.success(new AiModels.AiAnswerResult(
                true,
                false,
                injectionFiltered,
                primary.classification,
                sb.toString().trim(),
                STANDARD_LIMITATIONS_ID,
                cards,
                null,
                AiModels.AiProviderMode.RETRIEVAL_ONLY,
                elapsedMs
        ));
    }

    private static boolean isUnintelligible(String query) {
        if (query == null) return true;
        String trimmed = query.trim();
        if (trimmed.length() < 2) return true;
        String[] words = trimmed.split("\\s+");
        int coherentWords = 0;
        for (String w : words) {
            String clean = w.replaceAll("[^\\p{L}\\p{Nd}]", "");
            if (clean.length() < 2) continue;
            boolean mixedDigits = clean.matches(".*([a-zA-Z][0-9]|[0-9][a-zA-Z]).*");
            boolean hasVowel = clean.matches(".*[aiueoyAIUEOY].*");
            if (!mixedDigits && (hasVowel || clean.length() < 4)) {
                coherentWords++;
            }
        }
        return coherentWords == 0;
    }

    private static String ensureSentence(String text) {
        if (text == null) return "";
        String t = text.replaceAll("\\s+", " ").trim();
        if (t.isEmpty()) return "";
        return (t.endsWith(".") || t.endsWith("!") || t.endsWith("?") || t.endsWith("…")) ? t : t + ".";
    }

    private static String lowercaseFirst(String text) {
        if (text == null || text.isEmpty()) return "";
        return Character.toLowerCase(text.charAt(0)) + text.substring(1);
    }

    private static String shorten(String text, int maxLen) {
        if (text == null) return "";
        String t = text.trim();
        if (t.length() <= maxLen) {
            return t;
        }
        int limit = Math.max(12, maxLen - 1);
        int lastSpace = t.lastIndexOf(' ', limit);
        if (lastSpace >= (limit * 65) / 100) {
            return t.substring(0, lastSpace).trim() + "…";
        }
        return t.substring(0, limit).trim() + "…";
    }
}
