import crypto from "node:crypto";
import type { NextFunction, Request, Response } from "express";
import { AppError } from "./errors";

export interface IdempotencyRecord {
  requestHash: string;
  statusCode: number;
  body: unknown;
  expiresAtEpochMs: number;
}

export interface IdempotencyStore {
  get(compositeKey: string, nowEpochMs: number): IdempotencyRecord | null;
  set(compositeKey: string, record: IdempotencyRecord): void;
}

export class InMemoryIdempotencyStore implements IdempotencyStore {
  private readonly records = new Map<string, IdempotencyRecord>();

  get(compositeKey: string, nowEpochMs: number): IdempotencyRecord | null {
    const rec = this.records.get(compositeKey);
    if (!rec) {
      return null;
    }
    if (rec.expiresAtEpochMs <= nowEpochMs) {
      this.records.delete(compositeKey);
      return null;
    }
    return rec;
  }

  set(compositeKey: string, record: IdempotencyRecord): void {
    this.records.set(compositeKey, record);
  }
}

const KEY_PATTERN = /^[A-Za-z0-9_.:-]{1,128}$/;

function stableBodyHash(body: unknown): string {
  const serialized = JSON.stringify(body ?? null) ?? "null";
  return crypto.createHash("sha256").update(serialized, "utf8").digest("hex");
}

export function createIdempotencyMiddleware(
  store: IdempotencyStore = new InMemoryIdempotencyStore(),
  ttlMs = 24 * 60 * 60 * 1000
) {
  return (req: Request, res: Response, next: NextFunction): void => {
    const rawKey = req.header("Idempotency-Key");
    if (rawKey === undefined) {
      next();
      return;
    }
    const key = rawKey.trim();
    if (!KEY_PATTERN.test(key)) {
      next(
        new AppError(
          400,
          "VALIDATION_ERROR",
          "Header Idempotency-Key tidak valid (1-128 karakter alfanumerik/.-_:)"
        )
      );
      return;
    }

    const authUser = (req as { auth?: { userId?: string } }).auth?.userId ?? "anon";
    const compositeKey = `${req.method}:${req.baseUrl}${req.path}:${authUser}:${key}`;
    const bodyHash = stableBodyHash(req.body);
    const now = Date.now();

    const existing = store.get(compositeKey, now);
    if (existing) {
      if (existing.requestHash !== bodyHash) {
        next(
          new AppError(
            409,
            "CONFLICT",
            "Idempotency-Key sudah digunakan untuk payload berbeda"
          )
        );
        return;
      }
      res.setHeader("Idempotency-Replayed", "true");
      res.status(existing.statusCode).json(existing.body);
      return;
    }

    const origJson = res.json.bind(res);
    res.json = ((payload: unknown) => {
      if (res.statusCode >= 200 && res.statusCode < 500) {
        store.set(compositeKey, {
          requestHash: bodyHash,
          statusCode: res.statusCode,
          body: payload,
          expiresAtEpochMs: Date.now() + ttlMs,
        });
      }
      return origJson(payload);
    }) as Response["json"];

    next();
  };
}
