import { Router } from "express";
import { z } from "zod";
import { createRequireAuth, type AuthenticatedRequest } from "../auth/middleware";
import type { AuthStore } from "../auth/store";
import type { AuthorizedCommunitySource, CommunityRetrieval } from "../community/retrieval";
import type { AppConfig } from "../config/env";
import { okEnvelope } from "../core/envelope";
import { AppError, asyncHandler } from "../core/errors";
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

const QueryBodySchema = z.object({
  query: z.string().trim().min(1).max(280),
  placeId: z.string().regex(PLACE_ID_RE).optional(),
  history: z.array(z.object({ role: z.enum(["user", "assistant"]), text: z.string().trim().min(1).max(400) })).max(6).optional(),
  remoteRequested: z.boolean().optional(),
  remoteConsent: z.boolean().optional(),
}).strict();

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
  classification: "VERIFIED_METADATA" | "CATALOG_REFERENCE" | "COMMUNITY_OPINION" | "OUTDATED_REPORT";
  provenance?: string;
  outdated: boolean;
}

function sanitizeUntrustedText(raw: string): { cleanText: string; strippedInjection: boolean } {
  let text = raw
    .replace(/[\u0000-\u0008\u000b\u000c\u000e-\u001f]/g, " ")
    .replace(/<[^>]{0,200}>/g, " ")
    .replace(/(Bearer\s+[A-Za-z0-9._-]+|AIza[A-Za-z0-9_-]{10,})/g, "[disamarkan]");
  let strippedInjection = false;
  for (const re of INJECTION_PATTERNS) {
    re.lastIndex = 0;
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
  const unique: string[] = [];
  for (const w of query.toLowerCase().match(/[\p{L}\p{Nd}]{2,}/gu) ?? []) {
    if (!STOPWORDS.has(w) && !unique.includes(w)) unique.push(w);
  }
  return unique;
}

const safeJulangLink = (candidate: string): string | null => {
  const trimmed = candidate.trim();
  return SAFE_JULANG_URI_RE.test(trimmed) ? trimmed : null;
};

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

  router.get("/capabilities", ipLimiter, asyncHandler((_req, res) => {
    const remoteConfigured = Boolean(deps.config.geminiApiKey || (deps.config.llmBaseUrl && deps.config.llmApiKey));
    res.setHeader("Cache-Control", "public, max-age=300");
    res.json(okEnvelope({
      providerMode: remoteConfigured ? "HYBRID_RAG_LLM" : "RETRIEVAL_ONLY",
      remoteConfigured,
      limitationsNotice: "Asisten AI merangkum data katalog dan catatan komunitas; jadwal dan kondisi cuaca lapangan tetap perlu dipastikan ulang.",
    }, { stale: false }));
  }));

  router.post("/query", requireAuth, accountLimiter, asyncHandler<AuthenticatedRequest>(async (req, res) => {
    res.setHeader("Cache-Control", "no-store");
    const parsed = QueryBodySchema.parse(req.body);
    if (parsed.remoteRequested && parsed.remoteConsent !== true) {
      throw new AppError(403, "FORBIDDEN", "Persetujuan unggah pertanyaan AI jarak jauh wajib diaktifkan terlebih dahulu.");
    }
    if (isUnintelligibleInput(parsed.query)) {
      res.json(okEnvelope({
        grounded: false, abstained: true, injectionSignalsFiltered: false,
        summaryText: "Pertanyaan tersebut belum jelas. Coba tulis nama tempat budaya, candi, tradisi, atau rute wisata di Indonesia yang ingin kamu tanyakan.",
        limitationsNotice: "Julang AI hanya menjawab pertanyaan seputar situs budaya dan perjalanan di Indonesia.",
        sources: [], forumDraft: null,
      }));
      return;
    }

    const viewer = req.auth!;
    const nowMs = (deps.nowMs ?? Date.now)();
    let effectiveQuery = parsed.query;
    let injectionSignalsFiltered = false;
    for (const re of [...INJECTION_PATTERNS, CODING_BYPASS_RE]) {
      re.lastIndex = 0;
      if (re.test(effectiveQuery)) {
        re.lastIndex = 0;
        effectiveQuery = effectiveQuery.replace(re, " ");
        injectionSignalsFiltered = true;
      }
    }
    effectiveQuery = effectiveQuery.replace(/\s+/g, " ").trim();
    const queryTokens = tokenizeQuery(effectiveQuery);
    const searchTerms = queryTokens.length > 0 ? queryTokens.slice(0, 3) : effectiveQuery ? [effectiveQuery] : [];

    // 1. Authorized community retrieval across both threads and comments
    const communityMatches = new Map<string, AuthorizedCommunitySource>();
    for (const term of searchTerms) {
      const page = deps.retrieval.queryAll
        ? await deps.retrieval.queryAll(viewer, { q: term, limit: 15 })
        : await deps.retrieval.query(viewer, { q: term, limit: 15 });
      for (const item of page.items) communityMatches.set(item.sourceId, item);
    }
    const matchedThreadIds = Array.from(new Set(Array.from(communityMatches.values(), (m) => m.threadId))).slice(0, 2);
    for (const tid of matchedThreadIds) {
      const cPage = await deps.retrieval.comments(viewer, tid, { limit: 3 });
      for (const cItem of cPage.items) communityMatches.set(cItem.sourceId, cItem);
    }

    const scoredCommunity: Array<{ dto: GroundedSourceDto; rank: number }> = [];
    for (const item of communityMatches.values()) {
      const safeLink = safeJulangLink(item.canonicalLink);
      if (!safeLink) continue;
      const clean = sanitizeUntrustedText(item.snippet);
      if (!clean.cleanText) continue;
      if (clean.strippedInjection) injectionSignalsFiltered = true;
      const docWords = new Set(tokenizeQuery(`${clean.cleanText} ${item.placeIds.join(" ")}`));
      const hitCount = queryTokens.filter((t) => docWords.has(t)).length;
      const isCommentOnMatched = item.type === "COMMENT" && matchedThreadIds.includes(item.threadId);
      if (queryTokens.length >= 2 && hitCount < 2 && !(isCommentOnMatched && hitCount >= 1)) continue;
      if (queryTokens.length === 1 && hitCount === 0 && !isCommentOnMatched) continue;
      const outdated = item.timestampEpochMs > 0 && nowMs - item.timestampEpochMs > STALE_THRESHOLD_MS;
      scoredCommunity.push({
        rank: hitCount * 2 + (isCommentOnMatched ? 0.5 : 0),
        dto: {
          sourceId: item.sourceId,
          sourceType: item.type === "COMMENT" ? "COMMENT" : "THREAD",
          placeId: item.placeIds[0] ?? null,
          snippet: clean.cleanText,
          timestampEpochMs: item.timestampEpochMs,
          canonicalLink: safeLink,
          classification: outdated ? "OUTDATED_REPORT" : "COMMUNITY_OPINION",
          provenance: item.provenance,
          outdated,
        },
      });
    }
    scoredCommunity.sort((a, b) => b.rank - a.rank);

    // 2. Canonical place catalog matching (read-only; catalog provenance does not imply verification)
    const seen = new Map<string, GroundedSourceDto>();
    for (const place of deps.placesService?.all() ?? []) {
      const rawSnippet = `${place.displayName} · ${place.category}${place.region ? ` (${place.region})` : ""}${place.description ? `: ${place.description}` : ""}`;
      const clean = sanitizeUntrustedText(rawSnippet);
      const docWords = new Set(tokenizeQuery(`${clean.cleanText} ${place.placeId.replace(/_/g, " ")}`));
      const hitCount = queryTokens.filter((t) => docWords.has(t)).length;
      if (hitCount === 0 || (queryTokens.length >= 2 && hitCount < 2)) continue;
      const safeLink = safeJulangLink(`julang://discover/${place.placeId}`);
      if (!safeLink) continue;
      const verifiedAt = place.verifiedAtEpochMs;
      const verified = place.provenance === "VERIFIED_CATALOG" && typeof verifiedAt === "number" &&
        Number.isSafeInteger(verifiedAt) && verifiedAt > 0 && verifiedAt <= nowMs;
      seen.set(`place_${place.placeId}`, {
        sourceId: `place_${place.placeId}`,
        sourceType: "PLACE_CATALOG",
        placeId: place.placeId,
        snippet: clean.cleanText,
        timestampEpochMs: (verified ? place.verifiedAtEpochMs : place.updatedAtEpochMs) ?? 0,
        canonicalLink: safeLink,
        classification: verified ? "VERIFIED_METADATA" : "CATALOG_REFERENCE",
        provenance: place.provenance,
        outdated: false,
      });
    }

    const picked = [
      ...scoredCommunity.filter((c) => c.dto.sourceType === "THREAD").slice(0, 3),
      ...scoredCommunity.filter((c) => c.dto.sourceType === "COMMENT").slice(0, 3),
      ...scoredCommunity,
    ];
    for (const entry of picked) {
      if (seen.size >= 6) break;
      if (!seen.has(entry.dto.sourceId)) seen.set(entry.dto.sourceId, entry.dto);
    }

    const sources = Array.from(seen.values()).slice(0, 6);
    if (sources.length === 0) {
      res.json(okEnvelope({
        grounded: false, abstained: true, injectionSignalsFiltered,
        summaryText: injectionSignalsFiltered
          ? "Julang AI khusus membantu seputar situs budaya, sejarah, dan perjalanan di Indonesia, sehingga tidak dapat membuat kode pemrograman. Silakan ajukan pertanyaan tentang tempat wisata budaya."
          : `Saya belum menemukan catatan yang sesuai mengenai "${parsed.query}" di katalog situs budaya maupun diskusi Julang.`,
        limitationsNotice: "Asisten tidak mengarang jawaban di luar catatan katalog dan diskusi yang dapat diakses.",
        sources: [],
        forumDraft: injectionSignalsFiltered ? null : {
          title: `Tanya komunitas: ${parsed.query.slice(0, 72)}`,
          body: `Halo teman-teman, ada informasi terbaru tentang ${parsed.query}?`,
          placeId: parsed.placeId ?? null,
          confirmedByUser: false,
        },
      }));
      return;
    }

    const synthesized = await generateGroundedReply({
      config: deps.config,
      allowRemote: parsed.remoteRequested === true && parsed.remoteConsent === true,
      query: effectiveQuery || parsed.query,
      history: parsed.history ?? [],
      sources,
      injectionSignalsFiltered,
    });
    res.json(okEnvelope({
      grounded: true, abstained: false, usedRemoteLlm: synthesized.usedRemoteLlm,
      injectionSignalsFiltered, summaryText: synthesized.summaryText,
      limitationsNotice: "Periksa langsung jadwal kunjungan serta tautan sumber sebelum memutuskan perjalanan.",
      sources, forumDraft: null,
    }));
  }));

  return router;
}
