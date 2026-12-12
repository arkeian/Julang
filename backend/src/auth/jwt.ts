import crypto from "node:crypto";
import jwt from "jsonwebtoken";
import type { AppConfig } from "../config/env";
import { AppError } from "../core/errors";

export type UserRole = "MEMBER" | "MODERATOR" | "ADMIN";

export interface AccessTokenClaims {
  sub: string; role: UserRole; sid: string; jti: string;
  iss: string; aud: string; iat: number; exp: number;
}

export function signAccessToken(
  config: AppConfig,
  payload: { userId: string; role: UserRole; sessionId: string }
): { token: string; jti: string; expiresAtEpochMs: number } {
  const jti = crypto.randomUUID();
  const token = jwt.sign({ role: payload.role, sid: payload.sessionId }, config.jwtSecret, {
    algorithm: "HS256",
    issuer: config.jwtIssuer,
    audience: config.jwtAudience,
    subject: payload.userId,
    jwtid: jti,
    expiresIn: config.accessTokenTtlSec,
  });
  return { token, jti, expiresAtEpochMs: Date.now() + config.accessTokenTtlSec * 1000 };
}

export function verifyAccessToken(config: AppConfig, token: string): AccessTokenClaims {
  try {
    const decoded = jwt.verify(token, config.jwtSecret, {
      algorithms: ["HS256"],
      issuer: config.jwtIssuer,
      audience: config.jwtAudience,
    });
    if (typeof decoded !== "object" || decoded === null) throw new AppError(401, "UNAUTHORIZED", "Token sesi tidak valid");
    const c = decoded as Partial<AccessTokenClaims>;
    if (
      typeof c.sub !== "string" || !c.sub.trim() || c.sub.length > 64 ||
      typeof c.sid !== "string" || !c.sid.trim() || c.sid.length > 128 ||
      typeof c.jti !== "string" || !c.jti.trim() || c.jti.length > 128 ||
      typeof c.iat !== "number" || !Number.isSafeInteger(c.iat) || c.iat <= 0 || c.iat > Math.floor(Date.now() / 1000) ||
      typeof c.exp !== "number" || !Number.isSafeInteger(c.exp) || c.exp <= c.iat ||
      (c.role !== "MEMBER" && c.role !== "MODERATOR" && c.role !== "ADMIN")
    ) {
      throw new AppError(401, "UNAUTHORIZED", "Klaim token sesi tidak lengkap");
    }
    return c as AccessTokenClaims;
  } catch (err) {
    if (err instanceof AppError) throw err;
    throw new AppError(401, "UNAUTHORIZED", "Sesi tidak valid atau telah kedaluwarsa");
  }
}
