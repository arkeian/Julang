import crypto from "node:crypto";
import jwt from "jsonwebtoken";
import type { AppConfig } from "../config/env";
import { AppError } from "../core/errors";

export type UserRole = "MEMBER" | "MODERATOR" | "ADMIN";

export interface AccessTokenClaims {
  sub: string;
  role: UserRole;
  sid: string;
  jti: string;
  iss: string;
  aud: string;
  iat: number;
  exp: number;
}

export function signAccessToken(
  config: AppConfig,
  payload: { userId: string; role: UserRole; sessionId: string }
): { token: string; jti: string; expiresAtEpochMs: number } {
  const jti = crypto.randomUUID();
  const token = jwt.sign(
    {
      role: payload.role,
      sid: payload.sessionId,
    },
    config.jwtSecret,
    {
      algorithm: "HS256",
      issuer: config.jwtIssuer,
      audience: config.jwtAudience,
      subject: payload.userId,
      jwtid: jti,
      expiresIn: config.accessTokenTtlSec,
    }
  );
  const expiresAtEpochMs = Date.now() + config.accessTokenTtlSec * 1000;
  return { token, jti, expiresAtEpochMs };
}

export function verifyAccessToken(config: AppConfig, token: string): AccessTokenClaims {
  try {
    const decoded = jwt.verify(token, config.jwtSecret, {
      algorithms: ["HS256"],
      issuer: config.jwtIssuer,
      audience: config.jwtAudience,
    });

    if (typeof decoded !== "object" || decoded === null) {
      throw new AppError(401, "UNAUTHORIZED", "Token sesi tidak valid");
    }

    const claims = decoded as Partial<AccessTokenClaims>;
    if (
      typeof claims.sub !== "string" ||
      typeof claims.sid !== "string" ||
      typeof claims.jti !== "string" ||
      (claims.role !== "MEMBER" && claims.role !== "MODERATOR" && claims.role !== "ADMIN")
    ) {
      throw new AppError(401, "UNAUTHORIZED", "Klaim token sesi tidak lengkap");
    }
    return claims as AccessTokenClaims;
  } catch (err) {
    if (err instanceof AppError) {
      throw err;
    }
    throw new AppError(401, "UNAUTHORIZED", "Sesi tidak valid atau telah kedaluwarsa");
  }
}
