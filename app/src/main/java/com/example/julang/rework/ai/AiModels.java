package com.example.julang.rework.ai;

import com.example.julang.rework.core.contracts.DataProvenance;
import com.example.julang.rework.core.contracts.SourceRef;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Typed domain models for W07 retrieval-first AI assistant, provenance distinction,
 * capability tiers, and user-confirmed community draft proposals ([AI001]-[AI026]).
 */
public final class AiModels {

    private AiModels() {}

    public enum AiProviderMode {
        OFF,
        RETRIEVAL_ONLY,
        LOCAL_PACK_READY,
        REMOTE_OPT_IN
    }

    public enum CapabilityTier {
        RETRIEVAL_ONLY("retrieval_only", false, "Pencarian Lokal (Hemat Memori)"),
        SMALL_INT4_CPU("small_int4_cpu", true, "Model Lokal Ringan (INT4 CPU)"),
        STANDARD_INT4_GPU("standard_int4_gpu", true, "Model Lokal Standar (INT4)");

        public final String id;
        public final boolean supportsGenerativePack;
        public final String labelIndonesian;

        CapabilityTier(String id, boolean supportsGenerativePack, String labelIndonesian) {
            this.id = id;
            this.supportsGenerativePack = supportsGenerativePack;
            this.labelIndonesian = labelIndonesian;
        }
    }

    public enum ClaimClassification {
        VERIFIED_METADATA("Panduan Julang"),
        CATALOG_REFERENCE("Catatan Katalog"),
        COMMUNITY_OPINION("Pengalaman Komunitas"),
        OUTDATED_REPORT("Laporan Lama (>14 hari)"),
        MODEL_INFERENCE("Ringkasan AI");

        public final String badgeIndonesian;

        ClaimClassification(String badgeIndonesian) {
            this.badgeIndonesian = badgeIndonesian;
        }
    }

    public static final class AiSourceCard {
        public final String sourceId;
        public final SourceRef.SourceType sourceType;
        public final String placeId;
        public final String snippet;
        public final long timestampEpochMs;
        public final String canonicalLink;
        public final DataProvenance provenance;
        public final ClaimClassification classification;
        public final float score;
        public final boolean outdated;

        public AiSourceCard(
                String sourceId,
                SourceRef.SourceType sourceType,
                String placeId,
                String snippet,
                long timestampEpochMs,
                String canonicalLink,
                DataProvenance provenance,
                ClaimClassification classification,
                float score,
                boolean outdated) {
            this.sourceId = sourceId;
            this.sourceType = sourceType;
            this.placeId = placeId;
            this.snippet = snippet;
            this.timestampEpochMs = timestampEpochMs;
            this.canonicalLink = canonicalLink;
            this.provenance = provenance;
            this.classification = classification;
            this.score = score;
            this.outdated = outdated;
        }
    }

    public static final class ForumDraftSuggestion {
        public final String title;
        public final String body;
        public final String placeId;
        public final boolean confirmedByUser;

        public ForumDraftSuggestion(String title, String body, String placeId, boolean confirmedByUser) {
            this.title = title;
            this.body = body;
            this.placeId = placeId;
            this.confirmedByUser = confirmedByUser;
        }
    }

    public static final class AiAnswerResult {
        public final boolean grounded;
        public final boolean abstained;
        public final boolean injectionSignalsFiltered;
        public final ClaimClassification primaryClassification;
        public final String summaryText;
        public final String limitationsNotice;
        public final List<AiSourceCard> sources;
        public final ForumDraftSuggestion forumDraft;
        public final AiProviderMode usedMode;
        public final long latencyMs;

        public AiAnswerResult(
                boolean grounded,
                boolean abstained,
                boolean injectionSignalsFiltered,
                ClaimClassification primaryClassification,
                String summaryText,
                String limitationsNotice,
                List<AiSourceCard> sources,
                ForumDraftSuggestion forumDraft,
                AiProviderMode usedMode,
                long latencyMs) {
            this.grounded = grounded;
            this.abstained = abstained;
            this.injectionSignalsFiltered = injectionSignalsFiltered;
            this.primaryClassification = primaryClassification;
            this.summaryText = summaryText;
            this.limitationsNotice = limitationsNotice;
            this.sources = sources == null
                    ? Collections.emptyList()
                    : Collections.unmodifiableList(new ArrayList<>(sources));
            this.forumDraft = forumDraft;
            this.usedMode = Objects.requireNonNull(usedMode, "usedMode");
            this.latencyMs = Math.max(0L, latencyMs);
        }
    }

    public static final class AiTurn {
        public final String turnId;
        public final String userQuery;
        public final long createdAtEpochMs;
        public final AiAnswerResult answer;

        public AiTurn(String turnId, String userQuery, long createdAtEpochMs, AiAnswerResult answer) {
            this.turnId = turnId;
            this.userQuery = userQuery;
            this.createdAtEpochMs = createdAtEpochMs;
            this.answer = answer;
        }
    }

    public static final class AiSessionSnapshot {
        public final int schemaVersion;
        public final String accountUserId;
        public final String sessionId;
        public final String activePlaceId;
        public final List<AiTurn> turns;

        public AiSessionSnapshot(
                int schemaVersion,
                String accountUserId,
                String sessionId,
                String activePlaceId,
                List<AiTurn> turns) {
            this.schemaVersion = schemaVersion;
            this.accountUserId = accountUserId;
            this.sessionId = sessionId;
            this.activePlaceId = activePlaceId;
            this.turns = turns == null
                    ? Collections.emptyList()
                    : Collections.unmodifiableList(new ArrayList<>(turns));
        }
    }
}
