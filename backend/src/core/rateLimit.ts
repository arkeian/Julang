import type { NextFunction, Request, Response } from "express";
import { AppError } from "./errors";

export interface RateLimitOptions {
  windowMs: number;
  maxRequests: number;
  keyExtractor: (req: Request) => string | null;
  now?: () => number;
  maxEntries?: number;
}

export class SlidingWindowRateLimiter {
  private readonly hits = new Map<string, number[]>();
  private readonly maxEntries: number;

  constructor(
    private readonly windowMs: number,
    private readonly maxRequests: number,
    private readonly now: () => number = () => Date.now(),
    maxEntries = 5000
  ) {
    this.maxEntries = maxEntries;
  }

  private pruneExpired(cutoff: number): void {
    for (const [k, timestamps] of this.hits.entries()) {
      const latest = timestamps[timestamps.length - 1];
      if (latest === undefined || latest <= cutoff) this.hits.delete(k);
    }
  }

  consume(key: string): { allowed: boolean; retryAfterSec: number; remaining: number } {
    const currentNow = this.now();
    const cutoff = currentNow - this.windowMs;
    if (this.hits.size >= this.maxEntries) {
      this.pruneExpired(cutoff);
      // Bounded memory under spoofed-IP floods: evict oldest bucket if still at cap.
      while (this.hits.size >= this.maxEntries) {
        const oldestKey = this.hits.keys().next().value;
        if (oldestKey === undefined) break;
        this.hits.delete(oldestKey);
      }
    }
    const active = (this.hits.get(key) ?? []).filter((ts) => ts > cutoff);
    if (active.length >= this.maxRequests) {
      const retryAfterSec = Math.ceil(Math.max(1000, active[0] + this.windowMs - currentNow) / 1000);
      this.hits.set(key, active);
      return { allowed: false, retryAfterSec, remaining: 0 };
    }
    active.push(currentNow);
    this.hits.delete(key);
    this.hits.set(key, active);
    return { allowed: true, retryAfterSec: 0, remaining: Math.max(0, this.maxRequests - active.length) };
  }
}

export function createRateLimitMiddleware(options: RateLimitOptions) {
  const limiter = new SlidingWindowRateLimiter(options.windowMs, options.maxRequests, options.now, options.maxEntries);
  return (req: Request, _res: Response, next: NextFunction): void => {
    const key = options.keyExtractor(req);
    if (!key) { next(); return; }
    const verdict = limiter.consume(key);
    if (!verdict.allowed) {
      next(new AppError(429, "RATE_LIMITED", "Terlalu banyak permintaan. Coba lagi beberapa saat lagi.", {
        retryable: true,
        retryAfterSec: verdict.retryAfterSec,
      }));
      return;
    }
    next();
  };
}
