import { Router } from "express";
import { z } from "zod";
import type { AppConfig } from "../config/env";
import { okEnvelope } from "../core/envelope";
import { AppError, asyncHandler } from "../core/errors";
import type { StructuredLogger } from "../core/logger";
import { createRateLimitMiddleware } from "../core/rateLimit";
import type { GoogleIdTokenVerifier } from "./googleVerifier";
import { type AuthenticatedRequest, createOptionalAuth, createRequireAuth } from "./middleware";
import { constantTimeDummyPasswordCheck, hashPassword, verifyPassword } from "./password";
import { type AuthStore, type StoredUser, toAccountRef, toPublicUser, toSelfUser } from "./store";
import { generateOpaqueToken, hashOpaqueToken, type IssuedSessionTokens, issueNewSession, rotateRefreshSession } from "./tokens";

const CONTRACT_ID_REGEX = /^[a-z][a-z0-9_-]{1,63}$/;
const USERNAME_REGEX = /^[a-zA-Z0-9_.-]{3,32}$/;
const emailSchema = z.string().trim().email("Format email tidak valid").max(254);
const strongPasswordSchema = z
  .string()
  .min(8, "Kata sandi minimal 8 karakter")
  .max(128)
  .refine((v) => /[a-z]/.test(v) && /[A-Z]/.test(v) && /\d/.test(v), "Kata sandi harus memuat huruf besar, huruf kecil, dan angka");

const registerSchema = z.object({
  username: z.string().trim().regex(USERNAME_REGEX, "Username 3-32 karakter alfanumerik/._-"),
  email: emailSchema,
  password: strongPasswordSchema,
  displayName: z.string().trim().min(1).max(64).optional(),
  acceptedTerms: z.literal(true, { error: "Persetujuan ketentuan layanan dan aturan komunitas wajib dicentang" }),
  remoteAiConsent: z.boolean().optional(),
}).strict();

const loginSchema = z.object({ email: emailSchema, password: z.string().min(1, "Kata sandi wajib diisi").max(128) }).strict();
const googleSchema = z.object({
  idToken: z.string().trim().min(10, "idToken wajib diisi").max(8192),
  nonce: z.string().trim().min(4).max(256).optional(),
  acceptedTerms: z.boolean().optional(),
  remoteAiConsent: z.boolean().optional(),
}).strict();
const refreshSchema = z.object({ refreshToken: z.string().trim().min(16).max(512) }).strict();
const logoutSchema = z.object({ refreshToken: z.string().trim().min(16).max(512).optional() }).strict();
const recoveryRequestSchema = z.object({ email: emailSchema }).strict();
const recoveryConfirmSchema = z.object({ recoveryToken: z.string().trim().min(16).max(512), newPassword: strongPasswordSchema }).strict();

const safeHttpsUrlSchema = z.string().trim().max(512).refine((val) => {
  if (/^\/api\/v1\/community\/media\/m_[a-f0-9]{24}$/.test(val)) return true;
  try {
    const parsed = new URL(val);
    return parsed.protocol === "https:" && !parsed.username && !parsed.password;
  } catch { return false; }
}, "URL avatar harus menggunakan https:// atau media Julang yang valid");

const updateProfileSchema = z.object({
  displayName: z.string().trim().min(1).max(64).optional(),
  bio: z.string().trim().max(500).optional(),
  avatarUrl: safeHttpsUrlSchema.nullable().optional(),
  interests: z.array(z.string().trim().min(1).max(32)).max(12).optional(),
  language: z.enum(["id", "en", "ms", "es", "fr", "nl"]).optional(),
  privacy: z.object({
    profileVisibility: z.enum(["PUBLIC", "AUTHENTICATED", "PRIVATE"]).optional(),
    remoteAiConsent: z.boolean().optional(),
  }).strict().optional(),
}).strict();

const deleteSelfSchema = z.object({
  password: z.string().min(1).max(128).optional(),
  confirmDelete: z.string().trim().optional(),
}).strict();

const sessionPayload = (user: StoredUser, tokens: IssuedSessionTokens) => ({
  accountRef: toAccountRef(user, tokens.sessionContextId),
  user: toSelfUser(user),
  tokens,
});

export interface AuthRouterDependencies {
  config: AppConfig;
  store: AuthStore;
  googleVerifier: GoogleIdTokenVerifier;
  logger: StructuredLogger;
  onRecoveryTokenIssued?: (email: string, rawToken: string) => void;
}

export function createAuthRouter(deps: AuthRouterDependencies): Router {
  const router = Router();
  const optionalAuth = createOptionalAuth(deps.config, deps.store);

  router.use(createRateLimitMiddleware({
    windowMs: deps.config.rateLimitWindowMs,
    maxRequests: deps.config.rateLimitMaxIp,
    keyExtractor: (req) => `auth_ip:${req.ip || "unknown"}`,
  }));

  router.post("/register", asyncHandler<AuthenticatedRequest>(async (req, res) => {
    const body = registerSchema.parse(req.body);
    const [existingEmail, existingUsername] = await Promise.all([
      deps.store.findActiveUserByEmail(body.email),
      deps.store.findActiveUserByUsername(body.username),
    ]);
    // Anti-enumeration: uniform conflict message regardless of whether email or username matched.
    if (existingEmail || existingUsername) {
      throw new AppError(409, "CONFLICT", "Pendaftaran tidak dapat diproses dengan kredensial tersebut");
    }
    const passwordHash = await hashPassword(body.password);
    const user = await deps.store.createUser({
      username: body.username.toLowerCase(),
      email: body.email.toLowerCase(),
      displayName: body.displayName ?? body.username,
      role: "MEMBER",
      badge: null,
      avatarUrl: null,
      bio: "",
      interests: [],
      language: "id",
      privacy: { profileVisibility: "PUBLIC", remoteAiConsent: body.remoteAiConsent ?? false },
      authProvider: "PASSWORD",
      googleSub: null,
      passwordHash,
    });
    const tokens = await issueNewSession(deps.config, deps.store, user);
    deps.logger.info("auth_registered", { requestId: req.requestId, userId: user.userId, provider: "PASSWORD" });
    res.status(201).json(okEnvelope(sessionPayload(user, tokens)));
  }));

  router.post("/login", asyncHandler<AuthenticatedRequest>(async (req, res) => {
    const body = loginSchema.parse(req.body);
    const user = await deps.store.findActiveUserByEmail(body.email);
    if (!user || !user.passwordHash) {
      await constantTimeDummyPasswordCheck(body.password);
      throw new AppError(401, "UNAUTHORIZED", "Email atau kata sandi tidak valid");
    }
    const passwordHash = user.passwordHash;
    if (!(await verifyPassword(body.password, passwordHash))) {
      throw new AppError(401, "UNAUTHORIZED", "Email atau kata sandi tidak valid");
    }
    const tokens = await issueNewSession(deps.config, deps.store, { ...user, passwordHash });
    deps.logger.info("auth_login", { requestId: req.requestId, userId: user.userId, provider: "PASSWORD" });
    res.json(okEnvelope(sessionPayload(user, tokens)));
  }));

  router.post("/google", asyncHandler<AuthenticatedRequest>(async (req, res) => {
    const body = googleSchema.parse(req.body);
    const verified = await deps.googleVerifier.verify(body.idToken, body.nonce);
    let user = await deps.store.findActiveUserByGoogleSub(verified.sub);
    if (!user) {
      if (await deps.store.findActiveUserByEmail(verified.email)) {
        throw new AppError(409, "CONFLICT", "Akun dengan email ini sudah terdaftar dengan metode masuk lain");
      }
      if (body.acceptedTerms !== true) {
        throw new AppError(400, "VALIDATION_ERROR", "Persetujuan ketentuan layanan diperlukan untuk akun baru");
      }
      const safeBase = verified.email.split("@")[0].replace(/[^a-zA-Z0-9_.-]/g, "_").slice(0, 20) || "pengguna";
      let candidateUsername = safeBase.toLowerCase();
      if (await deps.store.findActiveUserByUsername(candidateUsername)) {
        candidateUsername = `${candidateUsername}_${verified.sub.slice(-6).replace(/[^a-z0-9]/gi, "0")}`;
      }
      user = await deps.store.createUser({
        username: candidateUsername,
        email: verified.email,
        displayName: verified.name,
        role: "MEMBER",
        badge: null,
        avatarUrl: verified.picture,
        bio: "",
        interests: [],
        language: "id",
        privacy: { profileVisibility: "PUBLIC", remoteAiConsent: body.remoteAiConsent ?? false },
        authProvider: "GOOGLE",
        googleSub: verified.sub,
        passwordHash: null,
      });
    }
    const tokens = await issueNewSession(deps.config, deps.store, user);
    deps.logger.info("auth_login", { requestId: req.requestId, userId: user.userId, provider: "GOOGLE" });
    res.json(okEnvelope(sessionPayload(user, tokens)));
  }));

  router.post("/refresh", asyncHandler<AuthenticatedRequest>(async (req, res) => {
    const body = refreshSchema.parse(req.body);
    const { user, tokens } = await rotateRefreshSession(deps.config, deps.store, body.refreshToken);
    res.json(okEnvelope(sessionPayload(user, tokens)));
  }));

  router.post("/logout", optionalAuth, asyncHandler<AuthenticatedRequest>(async (req, res) => {
    const body = logoutSchema.parse(req.body ?? {});
    const now = Date.now();
    if (req.auth) {
      await deps.store.revokeJti(req.auth.jti);
      await deps.store.revokeSessionFamily(req.auth.sessionId, now);
    }
    if (body.refreshToken) {
      const rec = await deps.store.findRefreshToken(hashOpaqueToken(body.refreshToken));
      if (rec) await deps.store.revokeSessionFamily(rec.sessionFamilyId, now);
    }
    if (!req.auth && !body.refreshToken) throw new AppError(401, "UNAUTHORIZED", "Token sesi diperlukan untuk keluar");
    res.json(okEnvelope({ loggedOut: true }));
  }));

  router.post("/recovery", asyncHandler<AuthenticatedRequest>(async (req, res) => {
    const body = recoveryRequestSchema.parse(req.body);
    const user = await deps.store.findActiveUserByEmail(body.email);
    if (user && user.authProvider === "PASSWORD") {
      const rawRecoveryToken = generateOpaqueToken();
      await deps.store.saveRecoveryToken({
        tokenHash: hashOpaqueToken(rawRecoveryToken),
        userId: user.userId,
        expiresAtEpochMs: Date.now() + 15 * 60 * 1000,
        usedAtEpochMs: null,
      });
      deps.onRecoveryTokenIssued?.(user.email, rawRecoveryToken);
    }
    // Uniform response regardless of account presence to prevent enumeration ([U018]).
    res.status(202).json(okEnvelope({
      accepted: true,
      message: "Jika alamat email terdaftar untuk masuk kata sandi, instruksi pemulihan telah disiapkan.",
    }));
  }));

  router.post("/recovery/confirm", asyncHandler<AuthenticatedRequest>(async (req, res) => {
    const body = recoveryConfirmSchema.parse(req.body);
    const tokenHash = hashOpaqueToken(body.recoveryToken);
    const rec = await deps.store.findRecoveryToken(tokenHash);
    if (!rec || rec.usedAtEpochMs !== null || rec.expiresAtEpochMs <= Date.now()) {
      throw new AppError(401, "UNAUTHORIZED", "Token pemulihan tidak valid atau kedaluwarsa");
    }
    const newHash = await hashPassword(body.newPassword);
    if (!(await deps.store.confirmPasswordRecovery(tokenHash, newHash, Date.now()))) {
      throw new AppError(401, "UNAUTHORIZED", "Token pemulihan tidak valid atau kedaluwarsa");
    }
    res.json(okEnvelope({ passwordUpdated: true }));
  }));

  return router;
}

export function createUsersRouter(deps: {
  config: AppConfig;
  store: AuthStore;
  logger: StructuredLogger;
  onAccountDeleted?: (userId: string) => Promise<void> | void;
}): Router {
  const router = Router();
  const requireAuth = createRequireAuth(deps.config, deps.store);
  const optionalAuth = createOptionalAuth(deps.config, deps.store);

  router.use(createRateLimitMiddleware({
    windowMs: deps.config.rateLimitWindowMs,
    maxRequests: deps.config.rateLimitMaxIp,
    keyExtractor: (req) => `users_ip:${req.ip || "unknown"}`,
  }));

  const accountWriteLimit = createRateLimitMiddleware({
    windowMs: deps.config.rateLimitWindowMs,
    maxRequests: deps.config.rateLimitMaxAccount,
    keyExtractor: (req) => {
      const authReq = req as AuthenticatedRequest;
      return authReq.auth ? `acct:${authReq.auth.userId}` : `ip:${req.ip || "unknown"}`;
    },
  });

  router.get("/me", requireAuth, asyncHandler<AuthenticatedRequest>(async (req, res) => {
    const user = await deps.store.findActiveUserById(req.auth!.userId);
    if (!user) throw new AppError(401, "UNAUTHORIZED", "Akun tidak ditemukan");
    res.json(okEnvelope({ user: toSelfUser(user) }));
  }));

  const updateMeHandler = asyncHandler<AuthenticatedRequest>(async (req, res) => {
    const raw = req.body as Record<string, unknown> | undefined;
    if (raw && typeof raw === "object" && ("role" in raw || "badge" in raw || "userId" in raw || "passwordHash" in raw)) {
      throw new AppError(403, "FORBIDDEN", "Perubahan peran, lencana, atau identitas akun tidak diizinkan");
    }
    const body = updateProfileSchema.parse(req.body);
    const current = await deps.store.findActiveUserById(req.auth!.userId);
    if (!current) throw new AppError(401, "UNAUTHORIZED", "Akun tidak ditemukan");
    const updated = await deps.store.updateUserProfile(current.userId, {
      displayName: body.displayName,
      bio: body.bio,
      avatarUrl: body.avatarUrl,
      interests: body.interests,
      language: body.language,
      privacy: body.privacy ? {
        profileVisibility: body.privacy.profileVisibility ?? current.privacy.profileVisibility,
        remoteAiConsent: body.privacy.remoteAiConsent ?? current.privacy.remoteAiConsent,
      } : undefined,
    });
    if (!updated) throw new AppError(404, "NOT_FOUND", "Akun tidak ditemukan");
    res.json(okEnvelope({ user: toSelfUser(updated) }));
  });

  router.patch("/me", requireAuth, accountWriteLimit, updateMeHandler);
  router.put("/me", requireAuth, accountWriteLimit, updateMeHandler);

  router.delete("/me", requireAuth, accountWriteLimit, asyncHandler<AuthenticatedRequest>(async (req, res) => {
    const body = deleteSelfSchema.parse(req.body ?? {});
    const user = await deps.store.findActiveUserById(req.auth!.userId);
    if (!user) throw new AppError(404, "NOT_FOUND", "Akun tidak ditemukan");

    if (user.authProvider === "PASSWORD") {
      if (!body.password || !user.passwordHash) {
        throw new AppError(400, "VALIDATION_ERROR", "Konfirmasi kata sandi diperlukan untuk menghapus akun");
      }
      if (!(await verifyPassword(body.password, user.passwordHash))) {
        throw new AppError(401, "UNAUTHORIZED", "Kata sandi konfirmasi tidak sesuai");
      }
    } else if (body.confirmDelete !== "HAPUS AKUN") {
      throw new AppError(400, "VALIDATION_ERROR", "Ketik 'HAPUS AKUN' untuk mengonfirmasi penghapusan akun");
    }

    await deps.store.revokeJti(req.auth!.jti);
    await deps.store.revokeAllUserSessions(user.userId, Date.now());
    // Keep identity available for a fresh sign-in and retry if domain cleanup fails.
    if (deps.onAccountDeleted) await deps.onAccountDeleted(user.userId);
    await deps.store.deleteUser(user.userId);
    deps.logger.info("account_deleted", { requestId: req.requestId, userId: user.userId });
    res.json(okEnvelope({ deleted: true, userId: user.userId }));
  }));

  router.get("/:id", optionalAuth, asyncHandler<AuthenticatedRequest>(async (req, res) => {
    const targetId = String(req.params.id || "");
    if (!CONTRACT_ID_REGEX.test(targetId)) throw new AppError(400, "VALIDATION_ERROR", "Format ID pengguna tidak valid");
    const user = await deps.store.findActiveUserById(targetId);
    if (!user) throw new AppError(404, "NOT_FOUND", "Pengguna tidak ditemukan");

    const isSelf = req.auth?.userId === user.userId;
    const isStaff = req.auth?.role === "MODERATOR" || req.auth?.role === "ADMIN";
    if (user.privacy.profileVisibility === "PRIVATE" && !isSelf && !isStaff) {
      throw new AppError(403, "FORBIDDEN", "Profil ini bersifat pribadi");
    }
    if (user.privacy.profileVisibility === "AUTHENTICATED" && !req.auth) {
      throw new AppError(401, "UNAUTHORIZED", "Masuk diperlukan untuk melihat profil ini");
    }
    res.json(okEnvelope({ user: toPublicUser(user) }));
  }));

  return router;
}
