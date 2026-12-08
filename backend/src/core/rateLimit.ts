import type { NextFunction, Request, Response } from "express";
import { AppError } from "./errors";

export interface RateLimitOptions {
  windowMs: number;
  maxRequests: number;
  keyExtractor: (req: Request) => string | null;
  now?: () => number;
}

export class SlidingWindowRateLimiter {
  private readonly hits = new Map<string, number[]>();
  private readonly windowMs: number;
  private readonly maxRequests: number;
  private readonly now: () => number;

  constructor(windowMs: number, maxRequests: number, now: () => number = () => Date.now()) {
    this.windowMs = windowMs;
    this.maxRequests = maxRequests;
    this.now = now;
  }

  private pruneExpired(cutoff: number): void {
    for (const [k, timestamps] of this.hits.entries()) {
      const latest = timestamps[timestamps.length - 1];
      if (latest === undefined || latest <= cutoff) {
        this.hits.delete(k);
      }
    }
  }

  consume(key: string): { allowed: boolean; retryAfterSec: number; remaining: number } {
    const currentNow = this.now();
    const cutoff = currentNow - this.windowMs;
    if (this.hits.size >= 1000) {
      this.pruneExpired(cutoff);
    }
    const prev = this.hits.get(key) ?? [];
    const active = prev.filter((ts) => ts > cutoff);

    if (active.length >= this.maxRequests) {
      const oldest = active[0];
      const waitMs = Math.max(1000, oldest + this.windowMs - currentNow);
      const retryAfterSec = Math.ceil(waitMs / 1000);
      this.hits.set(key, active);
      return { allowed: false, retryAfterSec, remaining: 0 };
    }

    active.push(currentNow);
    this.hits.set(key, active);
    return {
      allowed: true,
      retryAfterSec: 0,
      remaining: Math.max(0, this.maxRequests - active.length),
    };
  }
}

export function createRateLimitMiddleware(options: RateLimitOptions) {
  const limiter = new SlidingWindowRateLimiter(
    options.windowMs,
    options.maxRequests,
    options.now
  );

  return (req: Request, _res: Response, next: NextFunction): void => {
    const key = options.keyExtractor(req);
    if (!key) {
      next();
      return;
    }
    const verdict = limiter.consume(key);
    if (!verdict.allowed) {
      next(
        new AppError(
          429,
          "RATE_LIMITED",
          "Terlalu banyak permintaan. Coba lagi beberapa saat lagi.",
          { retryable: true, retryAfterSec: verdict.retryAfterSec }
        )
      );
      return;
    }
    next();
  };
}
