import express, { Router, type Request } from "express";
import { z } from "zod";
import type { AppConfig } from "../config/env";
import type { AuthStore } from "../auth/store";
import { createOptionalAuth, createRequireAuth, requireRoles, type AuthenticatedRequest } from "../auth/middleware";
import { createRateLimitMiddleware } from "../core/rateLimit";
import { okEnvelope } from "../core/envelope";
import { AppError, asyncHandler } from "../core/errors";
import { PlacesService } from "./service";

const key = (req: Request): string => req.header("Idempotency-Key") ?? "";
const param = (req: Request, k: string): string => String(req.params[k] ?? "");

function page<T>(items: readonly T[], req: Request, scope: string, id: (x: T) => string) {
  const raw = req.query.limit ?? "20";
  if (typeof raw !== "string" || !/^\d{1,2}$/.test(raw) || Number(raw) < 1 || Number(raw) > 50) {
    throw new AppError(400, "VALIDATION_ERROR", "Limit harus 1–50");
  }
  let after = "";
  if (req.query.cursor !== undefined) {
    try {
      if (typeof req.query.cursor !== "string" || req.query.cursor.length > 1024 || !/^[A-Za-z0-9_-]+$/.test(req.query.cursor)) throw new Error();
      const c = JSON.parse(Buffer.from(req.query.cursor, "base64url").toString());
      if (c.v !== 1 || c.s !== scope || typeof c.a !== "string") throw new Error();
      after = c.a;
    } catch { throw new AppError(400, "VALIDATION_ERROR", "Cursor tidak valid untuk daftar ini"); }
  }
  const sorted = [...items].sort((a, b) => (id(a) < id(b) ? -1 : id(a) > id(b) ? 1 : 0)).filter((x) => id(x) > after);
  const limit = Number(raw), slice = sorted.slice(0, limit);
  const next = sorted.length > limit ? Buffer.from(JSON.stringify({ v: 1, s: scope, a: id(slice[slice.length - 1]) })).toString("base64url") : null;
  return { items: slice, nextCursor: next };
}

export function createPlacesRouter({ config, authStore, service: s }: { config: AppConfig; authStore: AuthStore; service: PlacesService }): Router {
  const r = Router(), auth = createRequireAuth(config, authStore), optional = createOptionalAuth(config, authStore);
  r.use(createRateLimitMiddleware({ windowMs: config.rateLimitWindowMs, maxRequests: config.rateLimitMaxIp, keyExtractor: (req) => "places-ip:" + req.ip }));
  const accountLimit = createRateLimitMiddleware({ windowMs: config.rateLimitWindowMs, maxRequests: config.rateLimitMaxAccount, keyExtractor: (req) => "places-account:" + (req as AuthenticatedRequest).auth!.userId });
  const owner = (req: AuthenticatedRequest) => req.auth!.userId;
  const wrap = asyncHandler<AuthenticatedRequest>;

  r.get("/", wrap((req, res) => {
    const q = z.string().max(120).optional().parse(req.query.q)?.trim().toLocaleLowerCase() ?? "";
    const category = z.string().max(80).optional().parse(req.query.category);
    const all = s.all().filter((p) => (!category || p.category === category) && `${p.displayName} ${p.region ?? ""} ${p.category}`.toLocaleLowerCase().includes(q));
    const p = page(all, req, "places:" + q + ":" + (category ?? ""), (x) => x.placeId);
    res.json(okEnvelope({ places: p.items }, { nextCursor: p.nextCursor, stale: true }));
  }));
  r.get("/moderation", auth, requireRoles("MODERATOR", "ADMIN"), wrap((req, res) => {
    const items = [...s.reports().map((x) => ({ ...x, queueId: x.id })), ...s.corrections().map((x) => ({ ...x, queueId: x.id })), ...s.pendingPhotos().map((x) => ({ ...x, kind: "photo", queueId: x.mediaId })), ...s.heldReviews().map((x) => ({ ...x, kind: "review", queueId: x.reviewId }))];
    const p = page(items, req, "moderation", (x) => x.queueId);
    res.setHeader("Cache-Control", "no-store");
    res.json(okEnvelope({ items: p.items }, { nextCursor: p.nextCursor }));
  }));
  r.patch("/moderation/:kind/:id", auth, accountLimit, requireRoles("MODERATOR", "ADMIN"), wrap((req, res) => {
    const kind = z.enum(["review", "photo"]).parse(req.params.kind);
    const body = z.object({ status: z.enum(["ACTIVE", "HIDDEN"]) }).strict().parse(req.body);
    s.moderate(kind, param(req, "id"), body.status, owner(req), key(req));
    res.json(okEnvelope({ updated: true }));
  }));
  r.get("/media/:id/:variant", optional, wrap(async (req, res) => {
    const variant = z.enum(["image", "thumbnail"]).parse(req.params.variant);
    const id = param(req, "id"), mediaOwner = s.photoOwner(id);
    if (!(await authStore.findActiveUserById(mediaOwner))) throw new AppError(404, "NOT_FOUND", "Foto tidak ditemukan");
    const bytes = s.photoBytes(id, req.auth?.userId ?? null, variant === "thumbnail", req.auth?.role === "MODERATOR" || req.auth?.role === "ADMIN");
    res.setHeader("Cache-Control", "private, no-store");
    res.setHeader("X-Content-Type-Options", "nosniff");
    res.type("image/png").send(bytes);
  }));
  r.delete("/media/:id", auth, accountLimit, wrap((req, res) => res.json(okEnvelope(s.deletePhoto(param(req, "id"), owner(req), key(req))))));
  r.get("/:placeId/reviews/mine", auth, wrap((req, res) => {
    res.setHeader("Cache-Control", "no-store");
    res.json(okEnvelope({ review: s.mine(param(req, "placeId"), owner(req)) }));
  }));
  r.get("/:placeId/reviews", wrap(async (req, res) => {
    const id = param(req, "placeId"), rows = [];
    for (const review of s.reviews(id)) if (await authStore.findActiveUserById(review.authorUserId)) rows.push(review);
    const p = page(rows, req, "reviews:" + id, (x) => x.reviewId);
    const aggregate = { reviewCount: rows.length, averageRating: rows.length ? Math.round((rows.reduce((n, x) => n + x.rating, 0) / rows.length) * 10) / 10 : null };
    res.setHeader("Cache-Control", "no-store");
    res.json(okEnvelope({ reviews: p.items, aggregate }, { nextCursor: p.nextCursor }));
  }));
  r.put("/:placeId/reviews/mine", auth, accountLimit, wrap((req, res) => {
    const b = z.object({ rating: z.number().int().min(1).max(5), comment: z.string().max(2000).default("") }).strict().parse(req.body);
    res.json(okEnvelope({ review: s.putReview(param(req, "placeId"), owner(req), b.rating, b.comment, key(req)) }));
  }));
  r.delete("/:placeId/reviews/:id", auth, accountLimit, wrap((req, res) => res.json(okEnvelope(s.deleteReview(param(req, "placeId"), owner(req), param(req, "id"), key(req))))));
  r.post("/reports/:kind/:id", auth, accountLimit, wrap((req, res) => {
    const kind = z.enum(["review", "photo"]).parse(req.params.kind);
    const body = z.object({ reason: z.string().min(1).max(500) }).strict().parse(req.body);
    res.status(202).json(okEnvelope(s.report(owner(req), kind, param(req, "id"), body.reason, key(req))));
  }));
  r.post("/:placeId/corrections", auth, accountLimit, wrap((req, res) => {
    const b = z.object({ kind: z.enum(["duplicate", "correction"]), duplicateOf: z.string().nullable().default(null), details: z.string().min(1).max(1000) }).strict().parse(req.body);
    res.status(202).json(okEnvelope(s.correct(param(req, "placeId"), owner(req), b.kind, b.duplicateOf, b.details, key(req))));
  }));
  r.get("/:placeId/photos", optional, wrap(async (req, res) => {
    const rows = [];
    for (const p of s.photos(param(req, "placeId"), req.auth?.userId ?? null)) if (await authStore.findActiveUserById(p.ownerUserId)) rows.push(p);
    const p = page(rows, req, "photos:" + param(req, "placeId") + ":" + (req.auth?.userId ?? "guest"), (x) => x.mediaId);
    res.setHeader("Cache-Control", "private, no-store");
    res.json(okEnvelope({ photos: p.items }, { nextCursor: p.nextCursor }));
  }));
  r.post("/:placeId/photos", auth, accountLimit, express.raw({ type: () => true, limit: "2mb" }), wrap(async (req, res) => {
    let decoded: string;
    try { decoded = decodeURIComponent((req.header("X-Photo-Description") ?? "").replace(/\+/g, " ")); }
    catch { throw new AppError(400, "VALIDATION_ERROR", "Deskripsi foto tidak valid"); }
    const alt = z.string().min(1).max(200).parse(decoded);
    const license = z.enum(["CC0-1.0", "CC-BY-4.0"]).parse(req.header("X-Photo-License"));
    if (!Buffer.isBuffer(req.body)) throw new AppError(400, "VALIDATION_ERROR", "Konten foto tidak valid");
    const author = await authStore.findActiveUserById(owner(req));
    if (!author) throw new AppError(401, "UNAUTHORIZED", "Akun tidak tersedia");
    res.status(201).json(okEnvelope({ photo: s.addPhoto(param(req, "placeId"), owner(req), req.body, req.header("Content-Type") ?? "", alt, license, key(req), author.displayName) }));
  }));
  r.get("/:placeId", wrap((req, res) => res.json(okEnvelope({ place: s.place(param(req, "placeId")) }, { stale: true }))));
  return r;
}
