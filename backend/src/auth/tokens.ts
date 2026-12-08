import crypto from "node:crypto";
import type { AppConfig } from "../config/env";
import { AppError } from "../core/errors";
import { signAccessToken } from "./jwt";
import {
  type AuthStore,
  generateSessionFamilyId,
  type StoredUser,
} from "./store";

export interface IssuedSessionTokens {
  accessToken: string;
  refreshToken: string;
  expiresInSec: number;
  sessionContextId: string;
}

export function hashOpaqueToken(rawToken: string): string {
  return crypto.createHash("sha256").update(rawToken, "utf8").digest("hex");
}

export function generateOpaqueToken(): string {
  return crypto.randomBytes(32).toString("base64url");
}

export async function issueNewSession(
  config: AppConfig,
  store: AuthStore,
  user: StoredUser,
  existingFamilyId?: string
): Promise<IssuedSessionTokens> {
  const sessionFamilyId = existingFamilyId ?? generateSessionFamilyId();
  const { token: accessToken, jti } = signAccessToken(config, {
    userId: user.userId,
    role: user.role,
    sessionId: sessionFamilyId,
  });
  await store.registerFamilyJti(sessionFamilyId, jti);

  const refreshToken = generateOpaqueToken();
  const now = Date.now();
  await store.saveRefreshToken({
    tokenHash: hashOpaqueToken(refreshToken),
    sessionFamilyId,
    userId: user.userId,
    issuedAtEpochMs: now,
    expiresAtEpochMs: now + config.refreshTokenTtlSec * 1000,
    usedAtEpochMs: null,
    revokedAtEpochMs: null,
  });

  return {
    accessToken,
    refreshToken,
    expiresInSec: config.accessTokenTtlSec,
    sessionContextId: sessionFamilyId,
  };
}

export async function rotateRefreshSession(
  config: AppConfig,
  store: AuthStore,
  rawRefreshToken: string
): Promise<{ user: StoredUser; tokens: IssuedSessionTokens }> {
  const tokenHash = hashOpaqueToken(rawRefreshToken);
  const record = await store.findRefreshToken(tokenHash);
  if (!record) {
    throw new AppError(401, "UNAUTHORIZED", "Refresh token tidak valid");
  }

  const now = Date.now();
  // Replay detection: any reuse of an already-rotated or revoked token revokes the entire session family.
  if (record.usedAtEpochMs !== null || record.revokedAtEpochMs !== null) {
    await store.revokeSessionFamily(record.sessionFamilyId, now);
    throw new AppError(
      401,
      "UNAUTHORIZED",
      "Sesi dicabut karena terdeteksi penggunaan ulang token"
    );
  }

  if (await store.isSessionFamilyRevoked(record.sessionFamilyId)) {
    throw new AppError(401, "UNAUTHORIZED", "Sesi telah dicabut");
  }

  if (record.expiresAtEpochMs <= now) {
    await store.revokeSessionFamily(record.sessionFamilyId, now);
    throw new AppError(401, "UNAUTHORIZED", "Refresh token sudah kedaluwarsa");
  }

  const user = await store.findActiveUserById(record.userId);
  if (!user) {
    await store.revokeSessionFamily(record.sessionFamilyId, now);
    throw new AppError(401, "UNAUTHORIZED", "Akun tidak lagi aktif");
  }

  if (!await store.markRefreshTokenUsed(tokenHash, Date.now())) {
    await store.revokeSessionFamily(record.sessionFamilyId, now);
    throw new AppError(401, "UNAUTHORIZED", "Sesi dicabut karena terdeteksi penggunaan ulang token");
  }
  const tokens = await issueNewSession(config, store, user, record.sessionFamilyId);
  return { user, tokens };
}
