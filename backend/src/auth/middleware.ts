import type { NextFunction, Request, Response } from "express";
import type { AppConfig } from "../config/env";
import { AppError } from "../core/errors";
import { verifyAccessToken, type UserRole } from "./jwt";
import type { AuthStore } from "./store";

export interface AuthenticatedContext {
  userId: string;
  role: UserRole;
  sessionId: string;
  jti: string;
}

export interface AuthenticatedRequest extends Request {
  auth?: AuthenticatedContext;
  requestId?: string;
}

function extractBearer(header: string | undefined): string | null {
  if (!header) {
    return null;
  }
  const match = /^Bearer\s+([A-Za-z0-9._~+/=-]+)$/i.exec(header.trim());
  return match ? match[1] : null;
}

export function createRequireAuth(config: AppConfig, store: AuthStore) {
  return async (
    req: AuthenticatedRequest,
    _res: Response,
    next: NextFunction
  ): Promise<void> => {
    try {
      const token = extractBearer(req.header("Authorization"));
      if (!token) {
        next(new AppError(401, "UNAUTHORIZED", "Autentikasi diperlukan"));
        return;
      }

      const claims = verifyAccessToken(config, token);
      if (
        (await store.isJtiRevoked(claims.jti)) ||
        (await store.isSessionFamilyRevoked(claims.sid))
      ) {
        next(new AppError(401, "UNAUTHORIZED", "Sesi telah dicabut. Silakan masuk kembali."));
        return;
      }

      const user = await store.findActiveUserById(claims.sub);
      if (!user) {
        next(new AppError(401, "UNAUTHORIZED", "Akun tidak ditemukan atau telah dihapus"));
        return;
      }

      req.auth = {
        userId: user.userId,
        role: user.role,
        sessionId: claims.sid,
        jti: claims.jti,
      };
      next();
    } catch (err) {
      next(err);
    }
  };
}

export function createOptionalAuth(config: AppConfig, store: AuthStore) {
  return async (
    req: AuthenticatedRequest,
    _res: Response,
    next: NextFunction
  ): Promise<void> => {
    const token = extractBearer(req.header("Authorization"));
    if (!token) {
      next();
      return;
    }
    try {
      const claims = verifyAccessToken(config, token);
      if (
        !(await store.isJtiRevoked(claims.jti)) &&
        !(await store.isSessionFamilyRevoked(claims.sid))
      ) {
        const user = await store.findActiveUserById(claims.sub);
        if (user) {
          req.auth = {
            userId: user.userId,
            role: user.role,
            sessionId: claims.sid,
            jti: claims.jti,
          };
        }
      }
      next();
    } catch {
      next(new AppError(401, "UNAUTHORIZED", "Token sesi tidak valid"));
    }
  };
}

export function requireRoles(...allowed: UserRole[]) {
  const allowedSet = new Set<UserRole>(allowed);
  return (req: AuthenticatedRequest, _res: Response, next: NextFunction): void => {
    if (!req.auth) {
      next(new AppError(401, "UNAUTHORIZED", "Autentikasi diperlukan"));
      return;
    }
    if (!allowedSet.has(req.auth.role)) {
      next(new AppError(403, "FORBIDDEN", "Anda tidak memiliki izin untuk tindakan ini"));
      return;
    }
    next();
  };
}
