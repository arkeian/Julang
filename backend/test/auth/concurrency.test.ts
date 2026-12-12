import assert from "node:assert/strict";
import crypto from "node:crypto";
import http from "node:http";
import { describe, it } from "node:test";
import { createApp } from "../../src/app";
import { loadConfig } from "../../src/config/env";
import { createStructuredLogger } from "../../src/core/logger";
import { issueNewSession, rotateRefreshSession } from "../../src/auth/tokens";
import { hashPassword } from "../../src/auth/password";

function config() {
  return loadConfig({
    PORT: "0", NODE_ENV: "test", JWT_SECRET: crypto.randomBytes(48).toString("hex"),
    JWT_ISSUER: "https://api.example.invalid", JWT_AUDIENCE: "julang-concurrency-test",
    CORS_ALLOWED_ORIGINS: "https://app.example.invalid", RATE_LIMIT_MAX_IP: "100",
  });
}

async function withServer(run: (ctx: {
  baseUrl: string; bundle: ReturnType<typeof createApp>; settings: ReturnType<typeof config>;
  logs: string[]; recoveryTokens: Map<string, string>;
}) => Promise<void>) {
  const settings = config();
  const logs: string[] = [];
  const recoveryTokens = new Map<string, string>();
  const bundle = createApp({ config: settings, logger: createStructuredLogger(line => logs.push(line)),
    onRecoveryTokenIssued: (email, token) => { recoveryTokens.set(email, token); } });
  const server = http.createServer(bundle.app);
  await new Promise<void>(resolve => server.listen(0, "127.0.0.1", resolve));
  const baseUrl = `http://127.0.0.1:${(server.address() as { port: number }).port}`;
  try { await run({ baseUrl, bundle, settings, logs, recoveryTokens }); }
  finally { server.closeAllConnections(); await new Promise<void>(resolve => server.close(() => resolve())); }
}

async function post(baseUrl: string, path: string, body: unknown) {
  return fetch(baseUrl + path, { method: "POST", headers: { "Content-Type": "application/json" },
    body: JSON.stringify(body) });
}

function registration() {
  return { username: "synthetic_concurrent", email: "synthetic@example.invalid",
    password: crypto.randomBytes(16).toString("hex") + "Az1", acceptedTerms: true };
}

describe("foundation concurrency and log privacy regressions", () => {
  it("creates one account when registration requests race", async () => {
    await withServer(async ({ baseUrl }) => {
      const body = registration();
      const responses = await Promise.all(Array.from({ length: 4 }, () => post(baseUrl, "/api/v1/auth/register", body)));
      assert.deepEqual(responses.map(r => r.status).sort(), [201, 409, 409, 409]);
      const conflicts = await Promise.all(responses.filter(r => r.status === 409).map(r => r.json()));
      // Request IDs intentionally differ; the public conflict semantics must stay uniform.
      assert.equal(new Set(conflicts.map(body => JSON.stringify({ code: body.error.code,
        message: body.error.message, retryable: body.error.retryable }))).size, 1);
      assert.ok(conflicts.every(body => typeof body.error.requestId === "string"));
    });
  });

  it("atomically consumes refresh tokens and revokes the family on concurrent reuse", async () => {
    await withServer(async ({ baseUrl, bundle, settings }) => {
      const body = registration();
      assert.equal((await post(baseUrl, "/api/v1/auth/register", body)).status, 201);
      const user = await bundle.authStore.findActiveUserByEmail(body.email);
      assert.ok(user);
      const original = await issueNewSession(settings, bundle.authStore, user);
      const results = await Promise.allSettled([
        rotateRefreshSession(settings, bundle.authStore, original.refreshToken),
        rotateRefreshSession(settings, bundle.authStore, original.refreshToken),
      ]);
      assert.equal(results.filter(r => r.status === "fulfilled").length, 1);
      assert.equal(await bundle.authStore.isSessionFamilyRevoked(original.sessionContextId), true);
      for (const result of results) {
        if (result.status === "fulfilled") {
          await assert.rejects(rotateRefreshSession(settings, bundle.authStore, result.value.tokens.refreshToken));
        }
      }
    });
  });

  it("accepts a password recovery token only once when confirmations race", async () => {
    await withServer(async ({ baseUrl, recoveryTokens }) => {
      const body = registration();
      assert.equal((await post(baseUrl, "/api/v1/auth/register", body)).status, 201);
      assert.equal((await post(baseUrl, "/api/v1/auth/recovery", { email: body.email })).status, 202);
      const recoveryToken = recoveryTokens.get(body.email);
      assert.ok(recoveryToken);
      const reset = { recoveryToken, newPassword: crypto.randomBytes(16).toString("hex") + "Az1" };
      const responses = await Promise.all([
        post(baseUrl, "/api/v1/auth/recovery/confirm", reset),
        post(baseUrl, "/api/v1/auth/recovery/confirm", reset),
      ]);
      assert.deepEqual(responses.map(r => r.status).sort(), [200, 401]);
    });
  });

  it("logs route templates without queries or unmatched user-controlled paths", async () => {
    await withServer(async ({ baseUrl, logs }) => {
      await fetch(baseUrl + "/healthz?q=SYNTHETIC_PRIVATE_QUERY&latitude=-7.250445");
      await fetch(baseUrl + "/SYNTHETIC_PRIVATE_PATH");
      const serialized = logs.join("\n");
      assert.ok(logs.length >= 2);
      assert.doesNotMatch(serialized, /SYNTHETIC_PRIVATE_QUERY|-7\.250445|SYNTHETIC_PRIVATE_PATH/);
      assert.ok(logs.every(line => JSON.parse(line).requestId));
    });
  });

  it("rejects an old password when recovery completes after the login loaded its user snapshot", async () => {
    await withServer(async ({ baseUrl, bundle }) => {
      const body = registration();
      assert.equal((await post(baseUrl, "/api/v1/auth/register", body)).status, 201);
      const store = bundle.authStore, user = await store.findActiveUserByEmail(body.email); assert.ok(user);
      const newPassword = "ReplacementPassword456", newHash = await hashPassword(newPassword);
      await store.saveRecoveryToken({ tokenHash: "login_race_reset", userId: user.userId, expiresAtEpochMs: Date.now() + 60000, usedAtEpochMs: null });
      const find = store.findActiveUserByEmail.bind(store);
      let resetDuringLogin = true;
      store.findActiveUserByEmail = async email => {
        const snapshot = structuredClone(await find(email));
        if (resetDuringLogin) {
          resetDuringLogin = false;
          assert.equal(await store.confirmPasswordRecovery("login_race_reset", newHash, Date.now()), true);
        }
        return snapshot;
      };
      assert.equal((await post(baseUrl, "/api/v1/auth/login", { email: body.email, password: body.password })).status, 401);
      assert.equal((await post(baseUrl, "/api/v1/auth/login", { email: body.email, password: newPassword })).status, 200);
    });
  });
});
