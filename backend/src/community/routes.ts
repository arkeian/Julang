import express, { Router } from "express";
import { z } from "zod";
import { createOptionalAuth, createRequireAuth, type AuthenticatedRequest } from "../auth/middleware";
import type { AuthStore } from "../auth/store";
import type { AppConfig } from "../config/env";
import { okEnvelope } from "../core/envelope";
import { AppError, asyncHandler } from "../core/errors";
import { createRateLimitMiddleware } from "../core/rateLimit";
import { sanitizeCommunityImage } from "./images";
import { createCommunityRetrieval } from "./retrieval";
import { CommunityStore } from "./store";
import { id, parse } from "./validation";

export interface CommunityDependencies {
  config: AppConfig;
  authStore: AuthStore;
  store: CommunityStore;
  productionApproved?: boolean;
}

const GUEST_ACTOR: NonNullable<AuthenticatedRequest["auth"]> = {
  userId: "guest_public_reader",
  sessionId: "guest_public_session",
  role: "MEMBER",
  jti: "guest_public_jti",
};

const POLICY_TEXT =
  "Hormati sesama. Bagikan pengalaman dengan jujur. Jangan kirim data pribadi, spam, ancaman, atau konten ilegal. Tandai tempat melalui direktori. Laporkan pelanggaran; suara turun tidak menghapus diskusi. Keputusan moderasi dapat diajukan banding.";

export function createCommunityRouter(d: CommunityDependencies): Router {
  if (d.config.nodeEnv === "production" && (!d.productionApproved || !d.store.durable || !d.authStore.durable)) {
    throw new Error("Community production gate: durable auth, durable domain, approved policy and deletion wiring required");
  }
  const r = Router();
  const retrieval = createCommunityRetrieval(d.store, d.authStore);
  const ipLimiter = createRateLimitMiddleware({ windowMs: 60000, maxRequests: 120, keyExtractor: (req) => req.ip || "ip" });
  const requireAuth = createRequireAuth(d.config, d.authStore);
  const optionalAuth = createOptionalAuth(d.config, d.authStore);
  const accountMediaLimiter = createRateLimitMiddleware({
    windowMs: d.config.rateLimitWindowMs,
    maxRequests: d.config.rateLimitMaxAccount,
    keyExtractor: (req) => `media-acct:${(req as AuthenticatedRequest).auth?.userId ?? req.ip}`,
  });

  // Binary image upload & fetch routes (validated <= 2 MB PNG/JPEG) mounted BEFORE 8 KB JSON cap.
  r.get("/media/:id", ipLimiter, optionalAuth, asyncHandler<AuthenticatedRequest>(async (req, res) => {
    res.setHeader("Cache-Control", "private, no-store");
    const mediaId = parse(id, req.params.id);
    const item = d.store.getMedia(mediaId);
    if (!item) throw new AppError(404, "NOT_FOUND", "Media tidak ditemukan");
    const activeOwner = await d.authStore.findActiveUserById(item.owner);
    if (!activeOwner) throw new AppError(404, "NOT_FOUND", "Media tidak tersedia");

    let allowed = req.auth?.userId === item.owner;
    if (!allowed && activeOwner.avatarUrl === `/api/v1/community/media/${mediaId}`) {
      allowed = activeOwner.privacy.profileVisibility === "PUBLIC" ||
        (activeOwner.privacy.profileVisibility === "AUTHENTICATED" && !!req.auth);
    }
    if (!allowed) {
      for (const ref of d.store.mediaReferences(mediaId, req.auth ?? null)) {
        const root = d.store.get(req.auth ?? GUEST_ACTOR, ref.threadId);
        if ((await d.authStore.findActiveUserById(ref.authorUserId)) && (await d.authStore.findActiveUserById(root.authorUserId))) {
          allowed = true;
          break;
        }
      }
    }
    if (!allowed) throw new AppError(404, "NOT_FOUND", "Media tidak tersedia");
    res.setHeader("Content-Type", item.mime);
    res.setHeader("X-Content-Type-Options", "nosniff");
    res.send(item.bytes);
  }));

  r.post(
    "/media",
    ipLimiter,
    requireAuth,
    accountMediaLimiter,
    express.raw({ type: ["image/png", "image/jpeg"], limit: "2mb" }),
    asyncHandler<AuthenticatedRequest>(async (req, res) => {
      const rawCt = String(req.header("Content-Type") || "").split(";")[0].trim().toLowerCase();
      if (!Buffer.isBuffer(req.body) || req.body.length === 0) {
        throw new AppError(400, "VALIDATION_ERROR", "Berkas gambar kosong atau tipe tidak didukung");
      }
      const bytes = await sanitizeCommunityImage(rawCt, req.body);
      const [owner, jtiRevoked, familyRevoked] = await Promise.all([
        d.authStore.findActiveUserById(req.auth!.userId),
        d.authStore.isJtiRevoked(req.auth!.jti),
        d.authStore.isSessionFamilyRevoked(req.auth!.sessionId),
      ]);
      if (!owner || jtiRevoked || familyRevoked) throw new AppError(401, "UNAUTHORIZED", "Sesi tidak tersedia");
      res.status(201).json(okEnvelope(d.store.saveMedia(req.auth!, rawCt, bytes)));
    })
  );

  r.use((req, _res, next) => {
    const length = Number(req.header("Content-Length") || 0);
    if (length > 8192 || Buffer.byteLength(JSON.stringify(req.body || {})) > 8192) {
      return next(new AppError(413, "VALIDATION_ERROR", "Payload komunitas terlalu besar"));
    }
    next();
  });

  async function project(value: unknown, viewer: AuthenticatedRequest["auth"]): Promise<unknown> {
    if (!value || typeof value !== "object") return value;
    const dto = value as Record<string, unknown>;
    if (typeof dto.authorUserId === "string" && typeof dto.threadId === "string") {
      const author = await d.authStore.findActiveUserById(dto.authorUserId);
      const root = dto.id === dto.threadId ? dto : d.store.get(viewer!, dto.threadId);
      if (!author || !(await d.authStore.findActiveUserById(root.authorUserId as string))) return null;
      return { ...dto, authorDisplayName: author.displayName, authorAvatarUrl: author.avatarUrl ?? null };
    }
    if (Array.isArray(dto.items)) {
      const items = [];
      for (const item of dto.items) {
        const mapped = await project(item, viewer);
        if (mapped !== null) items.push(mapped);
      }
      return { ...dto, items };
    }
    if (typeof dto.target === "string") {
      const author = await d.authStore.findActiveUserById(dto.target);
      return { ...dto, displayName: author?.displayName || null };
    }
    return value;
  }

  const target = (req: AuthenticatedRequest) => parse(id, req.params.id);
  const query = (req: AuthenticatedRequest) => {
    const q = { ...req.query } as Record<string, unknown>;
    if (q.limit !== undefined) {
      if (typeof q.limit !== "string" || !/^\d+$/.test(q.limit)) throw new AppError(400, "VALIDATION_ERROR", "Batas tidak valid");
      q.limit = Number(q.limit);
    }
    if (q.saved !== undefined) {
      if (q.saved !== "true" && q.saved !== "false") throw new AppError(400, "VALIDATION_ERROR", "Filter tidak valid");
      q.saved = q.saved === "true";
    }
    return q;
  };
  const isStrictlyPublic = (item: unknown): item is Record<string, unknown> => {
    if (!item || typeof item !== "object") return false;
    const c = item as Record<string, unknown>;
    return c.visibility === "PUBLIC" && c.state === "ACTIVE" && c.approval === "APPROVED";
  };
  const sanitizePublicDto = (value: unknown): unknown => {
    if (!value || typeof value !== "object") return value;
    const dto = value as Record<string, unknown>;
    if (Array.isArray(dto.items)) return { ...dto, items: dto.items.filter(isStrictlyPublic).map((it) => ({ ...it, myVote: 0, saved: false })) };
    return typeof dto.id === "string" ? { ...dto, myVote: 0, saved: false } : value;
  };

  const handlePublic = (fn: (req: AuthenticatedRequest) => unknown) => asyncHandler<AuthenticatedRequest>(async (req, res) => {
    res.setHeader("Cache-Control", "public, max-age=30");
    const value = await project(await fn(req), GUEST_ACTOR);
    if (value === null) throw new AppError(404, "NOT_FOUND", "Diskusi tidak tersedia");
    res.json(okEnvelope(sanitizePublicDto(value)));
  });

  // Unauthenticated read-only browsing of strictly PUBLIC + ACTIVE + APPROVED discussions
  r.get("/public/threads", ipLimiter, handlePublic((req) => d.store.listPublic(GUEST_ACTOR, { ...query(req), saved: false })));
  r.get("/public/content/:id", ipLimiter, handlePublic((req) => {
    const item = d.store.get(GUEST_ACTOR, target(req));
    if (!isStrictlyPublic(item)) throw new AppError(404, "NOT_FOUND", "Diskusi tidak tersedia");
    return item;
  }));
  r.get("/public/threads/:id/comments", ipLimiter, handlePublic((req) => {
    const tid = target(req), root = d.store.get(GUEST_ACTOR, tid);
    if (!isStrictlyPublic(root)) throw new AppError(404, "NOT_FOUND", "Diskusi tidak tersedia");
    return d.store.commentsPublic(GUEST_ACTOR, tid, query(req));
  }));

  r.use(requireAuth);
  r.use(createRateLimitMiddleware({ windowMs: 60000, maxRequests: 120, keyExtractor: (req) => (req as AuthenticatedRequest).auth?.userId || null }));
  r.use((_req, res, next) => { res.setHeader("Cache-Control", "no-store"); next(); });

  const handle = (fn: (req: AuthenticatedRequest) => unknown) => asyncHandler<AuthenticatedRequest>(async (req, res) => {
    const value = await project(await fn(req), req.auth);
    if (value === null) throw new AppError(404, "NOT_FOUND", "Diskusi tidak tersedia");
    res.json(okEnvelope(value));
  });
  const who = (req: AuthenticatedRequest) => req.auth!;
  const op = (req: AuthenticatedRequest) => parse(id, req.header("Idempotency-Key"));

  r.get("/policy", handle(() => ({ version: "community-v1", text: POLICY_TEXT })));
  r.post("/policy", handle((req) => { d.store.acknowledge(who(req), parse(z.object({ version: z.literal("community-v1") }).strict(), req.body).version); return { accepted: true }; }));
  r.get("/threads", handle((req) => d.store.list(who(req), query(req))));
  r.post("/threads", handle((req) => d.store.create(who(req), op(req), req.body)));
  r.get("/content/:id", handle((req) => d.store.get(who(req), target(req))));
  r.patch("/content/:id", handle((req) => d.store.edit(who(req), op(req), target(req), req.body)));
  // Android's platform HttpURLConnection documents PUT; keep PATCH for compatible callers.
  r.put("/content/:id", handle((req) => d.store.edit(who(req), op(req), target(req), req.body)));
  r.delete("/content/:id", handle((req) => {
    const hasBodyKeys = req.body !== undefined && req.body !== null && typeof req.body === "object" && !Array.isArray(req.body) && Object.keys(req.body).length > 0;
    const revision = hasBodyKeys
      ? parse(z.object({ revision: z.number().int().positive() }).strict(), req.body).revision
      : parse(z.number().int().positive(), typeof req.query.revision === "string" && /^\d+$/.test(req.query.revision) ? Number(req.query.revision) : undefined);
    return d.store.remove(who(req), op(req), target(req), revision);
  }));
  r.get("/threads/:id/comments", handle((req) => d.store.comments(who(req), target(req), query(req))));
  r.post("/threads/:id/comments", handle((req) => d.store.reply(who(req), op(req), target(req), req.body)));
  r.put("/content/:id/vote", handle((req) => d.store.setVote(who(req), op(req), target(req), parse(z.object({ value: z.number().int().min(-1).max(1) }).strict(), req.body).value)));
  r.put("/content/:id/saved", handle((req) => d.store.setSaved(who(req), op(req), target(req), parse(z.object({ saved: z.boolean() }).strict(), req.body).saved)));
  r.post("/content/:id/hide", handle((req) => d.store.setHidden(who(req), target(req), true)));
  r.delete("/content/:id/hide", handle((req) => d.store.setHidden(who(req), target(req), false)));
  r.put("/accounts/:id/block", handle((req) => d.store.setBlocked(who(req), op(req), target(req), parse(z.object({ blocked: z.boolean() }).strict(), req.body).blocked)));
  r.post("/content/:id/reports", handle((req) => { const b = parse(z.object({ reason: z.string(), note: z.string() }).strict(), req.body); return d.store.report(who(req), op(req), target(req), b.reason, b.note); }));
  r.get("/mine", handle((req) => d.store.owned(who(req), query(req))));
  r.get("/blocks", handle((req) => d.store.blocked(who(req), req.query)));
  r.get("/moderation", handle((req) => d.store.queue(who(req), query(req))));
  r.post("/content/:id/moderation", handle((req) => { const b = parse(z.object({ action: z.string(), reason: z.string() }).strict(), req.body); return d.store.moderate(who(req), op(req), target(req), b.action, b.reason); }));
  r.get("/content/:id/status", handle((req) => d.store.status(who(req), target(req))));
  r.post("/content/:id/appeals", handle((req) => d.store.appeal(who(req), op(req), target(req), parse(z.object({ note: z.string() }).strict(), req.body).note)));
  r.get("/sources", handle((req) => retrieval.query(who(req), query(req))));
  r.get("/threads/:id/sources", handle((req) => retrieval.comments(who(req), target(req), query(req))));
  return r;
}
