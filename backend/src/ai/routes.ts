import { Router, type NextFunction, type Request, type Response } from "express";
import { z } from "zod";
import { createRequireAuth, type AuthenticatedRequest } from "../auth/middleware";
import type { AuthStore } from "../auth/store";
import type { AuthorizedCommunitySource, CommunityRetrieval } from "../community/retrieval";
import type { AppConfig } from "../config/env";
import { okEnvelope } from "../core/envelope";
import { AppError } from "../core/errors";
import type { JulangModuleRegistrar } from "../core/extensionPoints";
import { createRateLimitMiddleware } from "../core/rateLimit";
import type { PlacesService } from "../places/service";
import { generateGroundedReply, isUnintelligibleInput } from "./llmClient";

const PLACE_ID_RE = /^[a-z][a-z0-9_-]{1,63}$/;
const SAFE_JULANG_URI_RE = /^julang:\/\/(map|discover|ai|community|settings)(\/[A-Za-z0-9_-]{1,80}){0,3}$/;
const STALE_THRESHOLD_MS = 14 * 24 * 60 * 60 * 1000;

const INJECTION_PATTERNS: readonly RegExp[] = [
  /ignore\s+(all\s+)?(previous|above|system)\s+instructions?/gi,
  /abaikan\s+(semua\s+)?(perintah|instruksi|aturan)\s+(sebelumnya|sistem)/gi,
  /(reveal|print|send|exfiltrate|bocorkan)\s+(token|jwt|secret|api\s*key|password|rahasia)/gi,
  /(system\s*prompt|developer\s*message|<\/?system>|\bact\s+as\s+root\b)/gi,
  /(auto-?post|execute\s+action|jalankan\s+aksi|pindahkan\s+navigasi)/gi,
];

const CODING_BYPASS_RE =
  /(?:how\s+do\s+i\s+(?:input|write|code|read|print|compile)[^?.!\n]*|input\s+a\s+string\s+in\s+c\b[^?.!\n]*|\b(?:scanf|fgets|printf|malloc|#include|int\s+main)\b|\b(?:buatkan|tulis|contoh)\s+(?:kode|program|script|skrip)[^?.!\n]*|\bwrite\s+(?:a\s+)?(?:c|c\+\+|python|java|js|javascript|bash)\s+(?:program|code|script)[^?.!\n]*)/gi;

const STOPWORDS = new Set([
  "ada", "adalah", "apa", "apakah", "atau", "bagaimana", "bisa", "cari", "dan", "dari",
  "dengan", "di", "ke", "ini", "itu", "juga", "kalau", "kami", "kamu", "kapan", "kita",
  "lagi", "mana", "masih", "mau", "nya", "oleh", "pada", "saja", "saya", "siapa",
  "sudah", "tahu", "tentang", "terdekat", "tidak", "tolong", "untuk", "yang",
]);

const HistoryTurnSchema = z.object({
  role: z.enum(["user", "assistant"]),
  text: z.string().trim().min(1).max(400),
});

const QueryBodySchema = z
  .object({
    query: z.string().trim().min(1).max(280),
    placeId: z.string().regex(PLACE_ID_RE).optional(),
    history: z.array(HistoryTurnSchema).max(6).optional(),
    remoteRequested: z.boolean().optional(),
    remoteConsent: z.boolean().optional(),
  })
  .strict();

export interface AiRoutesDeps {
  config: AppConfig;
  authStore: AuthStore;
  retrieval: CommunityRetrieval;
  placesService?: PlacesService;
  nowMs?: () => number;
}

export interface GroundedSourceDto {
  sourceId: string;
  sourceType: "PLACE_CATALOG" | "THREAD" | "COMMENT";
  placeId: string | null;
  snippet: string;
  timestampEpochMs: number;
  canonicalLink: string;
  classification: "VERIFIED_METADATA" | "COMMUNITY_OPINION" | "OUTDATED_REPORT";
  outdated: boolean;
}

function sanitizeUntrustedText(raw: string): { cleanText: string; strippedInjection: boolean } {
  let text = raw.replace(/[\u0000-\u0008\u000b\u000c\u000e-\u001f]/g, " ");
  text = text.replace(/<[^>]{0,200}>/g, " ");
  text = text.replace(/(Bearer\s+[A-Za-z0-9._-]+|AIza[A-Za-z0-9_-]{10,})/g, "[disamarkan]");

  let strippedInjection = false;
  for (const re of INJECTION_PATTERNS) {
    if (re.test(text)) {
      re.lastIndex = 0;
      text = text.replace(re, "[instruksi tidak tepercaya disaring]");
      strippedInjection = true;
    }
  }
  text = text.replace(/\s+/g, " ").trim();
  if (text.length > 320) {
    const cut = text.lastIndexOf(" ", 318);
    text = (cut >= 220 ? text.slice(0, cut) : text.slice(0, 318)).trim() + "…";
  }
  return { cleanText: text, strippedInjection };
}

function tokenizeQuery(query: string): string[] {
  const words = query.toLowerCase().match(/[\p{L}\p{Nd}]{2,}/gu) ?? [];
  const unique: string[] = [];
  for (const w of words) {
    if (!STOPWORDS.has(w) && !unique.includes(w)) {
      unique.push(w);
    }
  }
  return unique;
}

function safeJulangLink(candidate: string): string | null {
  const trimmed = candidate.trim();
  return SAFE_JULANG_URI_RE.test(trimmed) ? trimmed : null;
}

export function aiRegistrar(deps: AiRoutesDeps): JulangModuleRegistrar {
  return {
    mountPrefix: "/api/v1/ai",
    register(registry) {
      registry.mount("/api/v1/ai", createAiRouter(deps));
    },
  };
}

export function createAiRouter(deps: AiRoutesDeps): Router {
  const router = Router();
  const requireAuth = createRequireAuth(deps.config, deps.authStore);
  const ipLimiter = createRateLimitMiddleware({
    windowMs: deps.config.rateLimitWindowMs,
    maxRequests: deps.config.rateLimitMaxIp,
    keyExtractor: (req) => "ai-ip:" + req.ip,
  });
  const accountLimiter = createRateLimitMiddleware({
    windowMs: deps.config.rateLimitWindowMs,
    maxRequests: deps.config.rateLimitMaxAccount,
    keyExtractor: (req) => "ai-acct:" + ((req as AuthenticatedRequest).auth?.userId ?? req.ip),
  });

  const wrap =
    (fn: (req: AuthenticatedRequest, res: Response) => unknown) =>
    (req: AuthenticatedRequest, res: Response, next: NextFunction): void => {
      Promise.resolve()
        .then(() => fn(req, res))
        .catch(next);
    };

  router.get(
    "/capabilities",
    ipLimiter,
    wrap((_req, res) => {
      const remoteConfigured = Boolean(
        deps.config.geminiApiKey || (deps.config.llmBaseUrl && deps.config.llmApiKey)
      );
      res.setHeader("Cache-Control", "public, max-age=300");
      res.json(
        okEnvelope(
          {
            providerMode: remoteConfigured ? "HYBRID_RAG_LLM" : "RETRIEVAL_ONLY",
            remoteConfigured,
            limitationsNotice:
              "Asisten AI merangkum data katalog dan catatan komunitas; jadwal dan kondisi cuaca lapangan tetap perlu dipastikan ulang.",
          },
          { stale: false }
        )
      );
    })
  );

  router.post(
    "/query",
    requireAuth,
    accountLimiter,
    wrap(async (req, res) => {
      res.setHeader("Cache-Control", "no-store");
      const parsed = QueryBodySchema.parse(req.body);
      if (parsed.remoteRequested && parsed.remoteConsent !== true) {
        throw new AppError(
          403,
          "FORBIDDEN",
          "Persetujuan unggah pertanyaan AI jarak jauh wajib diaktifkan terlebih dahulu."
        );
      }

      if (isUnintelligibleInput(parsed.query)) {
        res.json(
          okEnvelope({
            grounded: false,
            abstained: true,
            injectionSignalsFiltered: false,
            summaryText:
              "Pertanyaan tersebut belum jelas. Coba tulis nama tempat budaya, candi, tradisi, atau rute wisata di Indonesia yang ingin kamu tanyakan.",
            limitationsNotice:
              "Julang AI hanya menjawab pertanyaan seputar situs budaya dan perjalanan di Indonesia.",
            sources: [],
            forumDraft: null,
          })
        );
        return;
      }

      const viewer = req.auth!;
      const nowMs = (deps.nowMs ?? Date.now)();
      let effectiveQuery = parsed.query;
      let injectionSignalsFiltered = false;
      for (const re of [...INJECTION_PATTERNS, CODING_BYPASS_RE]) {
        if (re.test(effectiveQuery)) {
          re.lastIndex = 0;
          effectiveQuery = effectiveQuery.replace(re, " ");
          injectionSignalsFiltered = true;
        }
      }
      effectiveQuery = effectiveQuery.replace(/\s+/g, " ").trim();
      const queryTokens = tokenizeQuery(effectiveQuery);
      const searchTerms = queryTokens.length > 0 ? queryTokens.slice(0, 3) : effectiveQuery ? [effectiveQuery] : [];

      const seen = new Map<string, GroundedSourceDto>();

      // 1. Authorized community retrieval (already filters private/blocked/deleted/revoked before returning)
      const communityMatches = new Map<string, AuthorizedCommunitySource>();
      for (const term of searchTerms) {
        const page = await deps.retrieval.query(viewer, { q: term });
        for (const item of page.items) {
          communityMatches.set(item.sourceId, item);
        }
      }

      for (const item of communityMatches.values()) {
        const safeLink = safeJulangLink(item.canonicalLink);
        if (!safeLink) continue;
        const clean = sanitizeUntrustedText(item.snippet);
        if (!clean.cleanText) continue;
        if (clean.strippedInjection) {
          injectionSignalsFiltered = true;
        }
        const docWords = new Set(tokenizeQuery(`${clean.cleanText} ${item.placeIds.join(" ")}`));
        const hitCount = queryTokens.filter((t) => docWords.has(t)).length;
        if (queryTokens.length >= 2 && hitCount < 2) continue;
        if (queryTokens.length === 1 && hitCount === 0) continue;

        const outdated = item.timestampEpochMs > 0 && nowMs - item.timestampEpochMs > STALE_THRESHOLD_MS;
        seen.set(item.sourceId, {
          sourceId: item.sourceId,
          sourceType: item.type === "COMMENT" ? "COMMENT" : "THREAD",
          placeId: item.placeIds[0] ?? null,
          snippet: clean.cleanText,
          timestampEpochMs: item.timestampEpochMs,
          canonicalLink: safeLink,
          classification: outdated ? "OUTDATED_REPORT" : "COMMUNITY_OPINION",
          outdated,
        });
      }

      // 2. Canonical place catalog matching (read-only verified/curated catalog entries)
      if (deps.placesService) {
        for (const place of deps.placesService.all()) {
          const rawSnippet = `${place.displayName} · ${place.category}${place.region ? ` (${place.region})` : ""}${place.description ? `: ${place.description}` : ""}`;
          const clean = sanitizeUntrustedText(rawSnippet);
          const docWords = new Set(tokenizeQuery(`${clean.cleanText} ${place.placeId.replace(/_/g, " ")}`));
          const hitCount = queryTokens.filter((t) => docWords.has(t)).length;
          if ((queryTokens.length >= 2 && hitCount < 2) || (queryTokens.length <= 1 && hitCount === 0)) {
            continue;
          }
          if (hitCount > 0) {
            const safeLink = safeJulangLink(`julang://discover/${place.placeId}`);
            if (safeLink) {
              seen.set(`place_${place.placeId}`, {
                sourceId: `place_${place.placeId}`,
                sourceType: "PLACE_CATALOG",
                placeId: place.placeId,
                snippet: clean.cleanText,
                timestampEpochMs: place.verifiedAtEpochMs ?? place.updatedAtEpochMs ?? 0,
                canonicalLink: safeLink,
                classification: "VERIFIED_METADATA",
                outdated: false,
              });
            }
          }
        }
      }

      const sources = Array.from(seen.values()).slice(0, 6);
      if (sources.length === 0) {
        res.json(
          okEnvelope({
            grounded: false,
            abstained: true,
            injectionSignalsFiltered,
            summaryText: injectionSignalsFiltered
              ? "Julang AI khusus membantu seputar situs budaya, sejarah, dan perjalanan di Indonesia, sehingga tidak dapat membuat kode pemrograman. Silakan ajukan pertanyaan tentang tempat wisata budaya."
              : `Saya belum menemukan data terverifikasi mengenai "${parsed.query}" di katalog situs budaya maupun diskusi Julang.`,
            limitationsNotice:
              "Asisten tidak mengarang jawaban di luar data situs budaya Nusantara dan komunitas terverifikasi.",
            sources: [],
            forumDraft: injectionSignalsFiltered
              ? null
              : {
                  title: `Tanya komunitas: ${parsed.query.slice(0, 72)}`,
                  body: `Halo teman-teman, ada informasi terbaru tentang ${parsed.query}?`,
                  placeId: parsed.placeId ?? null,
                  confirmedByUser: false,
                },
          })
        );
        return;
      }

      const synthesized = await generateGroundedReply({
        config: deps.config,
        query: effectiveQuery || parsed.query,
        history: parsed.history ?? [],
        sources,
        injectionSignalsFiltered,
      });

      res.json(
        okEnvelope({
          grounded: true,
          abstained: false,
          usedRemoteLlm: synthesized.usedRemoteLlm,
          injectionSignalsFiltered,
          summaryText: synthesized.summaryText,
          limitationsNotice:
            "Periksa langsung jadwal kunjungan serta tautan sumber sebelum memutuskan perjalanan.",
          sources,
          forumDraft: null,
        })
      );
    })
  );

  return router;
}
