import assert from "node:assert/strict";
import http from "node:http";
import { describe, it } from "node:test";
import { Router } from "express";
import { createApp } from "../../src/app";
import { loadConfig } from "../../src/config/env";
import { okEnvelope } from "../../src/core/envelope";
import type { JulangModuleRegistrar } from "../../src/core/extensionPoints";
import { createIdempotencyMiddleware } from "../../src/core/idempotency";
import { createStructuredLogger } from "../../src/core/logger";
import { paginateArray, parseCursorPagination } from "../../src/core/pagination";

function testConfig() {
  return loadConfig({
    PORT: "0",
    NODE_ENV: "test",
    JWT_SECRET: "9F#kL2pW8vX4zQ1mN6bR3tY7cH5jD0sG",
    JWT_ISSUER: "https://api.julang.test",
    JWT_AUDIENCE: "julang-android-test",
    CORS_ALLOWED_ORIGINS: "https://app.julang.id",
  });
}

async function withServer(
  registrars: JulangModuleRegistrar[],
  fn: (baseUrl: string, logs: string[]) => Promise<void>
): Promise<void> {
  const logs: string[] = [];
  const logger = createStructuredLogger((line) => logs.push(line));
  const { app } = createApp({
    config: testConfig(),
    logger,
    registrars,
  });

  const server = http.createServer(app);
  await new Promise<void>((resolve) => server.listen(0, "127.0.0.1", resolve));
  const addr = server.address() as { port: number };
  const baseUrl = `http://127.0.0.1:${addr.port}`;

  try {
    await fn(baseUrl, logs);
  } finally {
    await new Promise<void>((resolve, reject) =>
      server.close((err) => (err ? reject(err) : resolve()))
    );
  }
}

describe("core middleware, envelopes, pagination, idempotency, and extension points", () => {
  it("serves healthz/readyz with ApiEnvelope v1 and helmet security headers", async () => {
    const placesRegistrar: JulangModuleRegistrar = {
      mountPrefix: "/api/v1/places",
      register(registry) {
        const r = Router();
        r.get("/ping", (_req, res) => res.json(okEnvelope({ module: "places" })));
        registry.mount("/api/v1/places", r);
      },
    };

    await withServer([placesRegistrar], async (baseUrl) => {
      const res = await fetch(`${baseUrl}/readyz`);
      assert.equal(res.status, 200);
      assert.equal(res.headers.get("x-content-type-options"), "nosniff");
      assert.equal(res.headers.get("x-powered-by"), null);

      const body = (await res.json()) as {
        ok: boolean;
        contractVersion: string;
        data: { ready: boolean; modules: string[] };
        meta: { timestampEpochMs: number };
      };
      assert.equal(body.ok, true);
      assert.equal(body.contractVersion, "v1");
      assert.equal(body.data.ready, true);
      assert.deepEqual(body.data.modules, ["/api/v1/places"]);
      assert.ok(body.meta.timestampEpochMs > 0);
    });
  });

  it("enforces strict CORS origin allowlist and returns envelope on rejection", async () => {
    await withServer([], async (baseUrl) => {
      const allowed = await fetch(`${baseUrl}/healthz`, {
        headers: { Origin: "https://app.julang.id" },
      });
      assert.equal(allowed.status, 200);
      assert.equal(allowed.headers.get("access-control-allow-origin"), "https://app.julang.id");

      const denied = await fetch(`${baseUrl}/healthz`, {
        headers: { Origin: "https://evil.example" },
      });
      assert.equal(denied.status, 403);
      const errBody = (await denied.json()) as {
        ok: boolean;
        error: { code: string };
      };
      assert.equal(errBody.ok, false);
      assert.equal(errBody.error.code, "FORBIDDEN");
    });
  });

  it("rejects request bodies larger than 64kb", async () => {
    await withServer([], async (baseUrl) => {
      const oversized = JSON.stringify({ junk: "a".repeat(70 * 1024) });
      const res = await fetch(`${baseUrl}/api/v1/auth/login`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: oversized,
      });
      assert.equal(res.status, 413);
      const body = (await res.json()) as { ok: boolean; error: { code: string } };
      assert.equal(body.ok, false);
      assert.equal(body.error.code, "VALIDATION_ERROR");
    });
  });

  it("redacts sensitive keys and Bearer/JWT values in structured JSON logs", () => {
    const lines: string[] = [];
    const logger = createStructuredLogger((l) => lines.push(l));
    logger.info("auth_probe", {
      authorization: "Bearer eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiJ1XzEifQ.sig",
      password: "SuperSecretPassword123",
      refreshToken: "raw-refresh-token-value",
      idToken: "raw-google-id-token",
      nested: { secret: "top-secret", note: "Bearer abc.def.ghi" },
    });

    assert.equal(lines.length, 1);
    const parsed = JSON.parse(lines[0]) as Record<string, unknown>;
    assert.equal(parsed.authorization, "[REDACTED]");
    assert.equal(parsed.password, "[REDACTED]");
    assert.equal(parsed.refreshToken, "[REDACTED]");
    assert.equal(parsed.idToken, "[REDACTED]");
    assert.equal((parsed.nested as Record<string, unknown>).secret, "[REDACTED]");
    assert.equal((parsed.nested as Record<string, unknown>).note, "Bearer [REDACTED]");
  });

  it("enforces cursor pagination limit <= 50 and iterates pages deterministically", () => {
    assert.throws(() => parseCursorPagination({ limit: "51" }));
    assert.throws(() => parseCursorPagination({ limit: "0" }));
    assert.throws(() => parseCursorPagination({ cursor: "not-valid-base64" }));

    const all = Array.from({ length: 5 }, (_, i) => `item_${i + 1}`);
    const p1 = paginateArray(all, parseCursorPagination({ limit: "2" }));
    assert.deepEqual(p1.items, ["item_1", "item_2"]);
    assert.ok(p1.nextCursor);

    const p2 = paginateArray(all, parseCursorPagination({ limit: "2", cursor: p1.nextCursor! }));
    assert.deepEqual(p2.items, ["item_3", "item_4"]);
    assert.ok(p2.nextCursor);

    const p3 = paginateArray(all, parseCursorPagination({ limit: "2", cursor: p2.nextCursor! }));
    assert.deepEqual(p3.items, ["item_5"]);
    assert.equal(p3.nextCursor, null);
  });

  it("supports Idempotency-Key replay and rejects key reuse with mismatched body", async () => {
    const communityRegistrar: JulangModuleRegistrar = {
      mountPrefix: "/api/v1/community",
      register(registry) {
        const r = Router();
        let count = 0;
        r.post("/threads", createIdempotencyMiddleware(), (req, res) => {
          count += 1;
          res.status(201).json(okEnvelope({ createdCount: count, title: req.body.title }));
        });
        registry.mount("/api/v1/community", r);
      },
    };

    await withServer([communityRegistrar], async (baseUrl) => {
      const first = await fetch(`${baseUrl}/api/v1/community/threads`, {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          "Idempotency-Key": "idem-thread-001",
        },
        body: JSON.stringify({ title: "Prambanan" }),
      });
      assert.equal(first.status, 201);
      const b1 = (await first.json()) as { data: { createdCount: number } };
      assert.equal(b1.data.createdCount, 1);

      const replay = await fetch(`${baseUrl}/api/v1/community/threads`, {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          "Idempotency-Key": "idem-thread-001",
        },
        body: JSON.stringify({ title: "Prambanan" }),
      });
      assert.equal(replay.status, 201);
      assert.equal(replay.headers.get("idempotency-replayed"), "true");
      const b2 = (await replay.json()) as { data: { createdCount: number } };
      assert.equal(b2.data.createdCount, 1);

      const conflict = await fetch(`${baseUrl}/api/v1/community/threads`, {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          "Idempotency-Key": "idem-thread-001",
        },
        body: JSON.stringify({ title: "Borobudur" }),
      });
      assert.equal(conflict.status, 409);
      const b3 = (await conflict.json()) as { error: { code: string } };
      assert.equal(b3.error.code, "CONFLICT");
    });
  });

  it("rejects duplicate or disallowed module registrar mounts", () => {
    const dup: JulangModuleRegistrar = {
      mountPrefix: "/api/v1/places",
      register(registry) {
        registry.mount("/api/v1/places", Router());
      },
    };
    assert.throws(() =>
      createApp({ config: testConfig(), registrars: [dup, dup] })
    );

    const invalid = {
      mountPrefix: "/api/v1/evil" as JulangModuleRegistrar["mountPrefix"],
      register(registry: { mount: (p: JulangModuleRegistrar["mountPrefix"], r: Router) => void }) {
        registry.mount("/api/v1/evil" as JulangModuleRegistrar["mountPrefix"], Router());
      },
    };
    assert.throws(() =>
      createApp({ config: testConfig(), registrars: [invalid] })
    );
  });
});
