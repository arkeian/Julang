import assert from "node:assert/strict";
import http from "node:http";
import { describe, it } from "node:test";
import { Router } from "express";
import { type CreateAppOptions, createApp } from "../../src/app";
import { loadConfig } from "../../src/config/env";
import { okEnvelope } from "../../src/core/envelope";
import { createStructuredLogger } from "../../src/core/logger";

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
  routers: CreateAppOptions["routers"],
  fn: (baseUrl: string, logs: string[]) => Promise<void>
): Promise<void> {
  const logs: string[] = [];
  const logger = createStructuredLogger((line) => logs.push(line));
  const { app } = createApp({
    config: testConfig(),
    logger,
    routers,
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

describe("core middleware, envelopes, and router composition", () => {
  it("serves healthz/readyz with ApiEnvelope v1 and helmet security headers", async () => {
    const places = Router();
    places.get("/ping", (_req, res) => res.json(okEnvelope({ module: "places" })));
    await withServer({ "/api/v1/places": places }, async (baseUrl) => {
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
    await withServer({}, async (baseUrl) => {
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
    await withServer({}, async (baseUrl) => {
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

  it("mounts only supported router prefixes and reports their actual routes", async () => {
    const places = Router();
    places.get("/ping", (_req, res) => res.json(okEnvelope({ module: "places" })));
    await withServer({ "/api/v1/places": places }, async (baseUrl) => {
      const response = await fetch(`${baseUrl}/api/v1/places/ping`);
      assert.equal(response.status, 200);
      assert.equal(((await response.json()) as { data: { module: string } }).data.module, "places");
    });
    assert.throws(() => createApp({ config: testConfig(), routers: { "/api/v1/evil": Router() } as CreateAppOptions["routers"] }), /Disallowed module mountPrefix/);
  });
});
