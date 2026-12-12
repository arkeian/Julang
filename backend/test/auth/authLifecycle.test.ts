import assert from "node:assert/strict";
import http from "node:http";
import { describe, it } from "node:test";
import jwt from "jsonwebtoken";
import { createApp } from "../../src/app";
import {
  ClaimValidatingGoogleVerifier,
  type GoogleIdTokenVerifier,
} from "../../src/auth/googleVerifier";
import { loadConfig } from "../../src/config/env";
import { createStructuredLogger } from "../../src/core/logger";

const TEST_SECRET = "A7#nK9pW2vX5zQ8mL4bR1tY6cH3jD0sG";

function makeConfig(overrides: Record<string, string> = {}) {
  return loadConfig({
    PORT: "0",
    NODE_ENV: "test",
    JWT_SECRET: TEST_SECRET,
    JWT_ISSUER: "https://api.julang.test",
    JWT_AUDIENCE: "julang-android-test",
    CORS_ALLOWED_ORIGINS: "https://app.julang.id",
    RATE_LIMIT_WINDOW_MS: "60000",
    RATE_LIMIT_MAX_IP: "100",
    RATE_LIMIT_MAX_ACCOUNT: "50",
    ...overrides,
  });
}

async function withAuthServer(
  options: {
    configOverrides?: Record<string, string>;
    googleVerifier?: GoogleIdTokenVerifier;
    onAccountDeleted?: (userId: string) => Promise<void> | void;
  },
  fn: (baseUrl: string, recoveryTokens: Map<string, string>) => Promise<void>
): Promise<void> {
  const recoveryTokens = new Map<string, string>();
  const logger = createStructuredLogger(() => {});
  const { app } = createApp({
    config: makeConfig(options.configOverrides),
    googleVerifier: options.googleVerifier,
    logger,
    onAccountDeleted: options.onAccountDeleted,
    onRecoveryTokenIssued: (email, token) => {
      recoveryTokens.set(email, token);
    },
  });

  const server = http.createServer(app);
  await new Promise<void>((resolve) => server.listen(0, "127.0.0.1", resolve));
  const addr = server.address() as { port: number };
  const baseUrl = `http://127.0.0.1:${addr.port}`;

  try {
    await fn(baseUrl, recoveryTokens);
  } finally {
    await new Promise<void>((resolve, reject) =>
      server.close((err) => (err ? reject(err) : resolve()))
    );
  }
}

async function postJson(baseUrl: string, path: string, body: unknown, token?: string) {
  const headers: Record<string, string> = { "Content-Type": "application/json" };
  if (token) {
    headers.Authorization = `Bearer ${token}`;
  }
  const res = await fetch(`${baseUrl}${path}`, {
    method: "POST",
    headers,
    body: JSON.stringify(body),
  });
  return { status: res.status, headers: res.headers, json: (await res.json()) as any };
}

describe("auth & account lifecycle API", () => {
  it("keeps account deletion retryable when domain cleanup temporarily fails", async () => {
    let attempts = 0;
    await withAuthServer({ onAccountDeleted() { if (++attempts === 1) throw new Error("synthetic cleanup outage"); } }, async baseUrl => {
      const input = { username: "delete_retry", email: "delete_retry@example.invalid", password: "DeleteRetryPassword123", acceptedTerms: true };
      const created = await postJson(baseUrl, "/api/v1/auth/register", input);
      assert.equal(created.status, 201);
      const remove = (token: string) => fetch(`${baseUrl}/api/v1/users/me`, { method: "DELETE",
        headers: { "Content-Type": "application/json", Authorization: `Bearer ${token}` }, body: JSON.stringify({ password: input.password }) });
      assert.equal((await remove(created.json.data.tokens.accessToken)).status, 500);
      const retry = await postJson(baseUrl, "/api/v1/auth/login", { email: input.email, password: input.password });
      assert.equal(retry.status, 200, "cleanup failure must not permanently remove the identity needed to retry");
      assert.equal((await postJson(baseUrl, "/api/v1/auth/refresh", { refreshToken: created.json.data.tokens.refreshToken })).status, 401);
      assert.equal((await remove(retry.json.data.tokens.accessToken)).status, 200);
      assert.equal(attempts, 2);
      assert.equal((await postJson(baseUrl, "/api/v1/auth/login", { email: input.email, password: input.password })).status, 401);
    });
  });
  it("registers, logs in, protects profile projection, and prevents user enumeration", async () => {
    await withAuthServer({}, async (baseUrl) => {
      const reg = await postJson(baseUrl, "/api/v1/auth/register", {
        username: "sari_budaya",
        email: "sari@example.id",
        password: "SandiKuat123",
        displayName: "Sari Nusantara",
        acceptedTerms: true,
        remoteAiConsent: false,
      });
      assert.equal(reg.status, 201);
      assert.equal(reg.json.ok, true);
      assert.equal(reg.json.data.accountRef.role, "MEMBER");
      assert.equal(reg.json.data.accountRef.guest, false);
      assert.equal(reg.json.data.user.passwordHash, undefined);
      assert.equal(reg.json.data.user.email, "sari@example.id");

      // Duplicate email and duplicate username return uniform 409 message (no enumeration).
      const dupEmail = await postJson(baseUrl, "/api/v1/auth/register", {
        username: "lain_orang",
        email: "sari@example.id",
        password: "SandiKuat123",
        acceptedTerms: true,
      });
      const dupUsername = await postJson(baseUrl, "/api/v1/auth/register", {
        username: "sari_budaya",
        email: "lain@example.id",
        password: "SandiKuat123",
        acceptedTerms: true,
      });
      assert.equal(dupEmail.status, 409);
      assert.equal(dupUsername.status, 409);
      assert.equal(dupEmail.json.error.message, dupUsername.json.error.message);

      // Login failure on missing email vs wrong password returns identical 401 message.
      const wrongPass = await postJson(baseUrl, "/api/v1/auth/login", {
        email: "sari@example.id",
        password: "SalahPassword123",
      });
      const missingUser = await postJson(baseUrl, "/api/v1/auth/login", {
        email: "tidakada@example.id",
        password: "SalahPassword123",
      });
      assert.equal(wrongPass.status, 401);
      assert.equal(missingUser.status, 401);
      assert.equal(wrongPass.json.error.message, missingUser.json.error.message);

      const login = await postJson(baseUrl, "/api/v1/auth/login", {
        email: "sari@example.id",
        password: "SandiKuat123",
      });
      assert.equal(login.status, 200);
      assert.ok(login.json.data.tokens.accessToken);
      assert.ok(login.json.data.tokens.refreshToken);
    });
  });

  it("rejects role/badge elevation, unsafe avatar URLs, and enforces cross-account privacy", async () => {
    await withAuthServer({}, async (baseUrl) => {
      const u1 = await postJson(baseUrl, "/api/v1/auth/register", {
        username: "pengguna_satu",
        email: "u1@example.id",
        password: "SandiKuat123",
        acceptedTerms: true,
      });
      const u2 = await postJson(baseUrl, "/api/v1/auth/register", {
        username: "pengguna_dua",
        email: "u2@example.id",
        password: "SandiKuat123",
        acceptedTerms: true,
      });
      const t1 = u1.json.data.tokens.accessToken as string;
      const t2 = u2.json.data.tokens.accessToken as string;
      const id1 = u1.json.data.user.userId as string;

      // Privilege elevation attempts rejected
      const rolePatch = await fetch(`${baseUrl}/api/v1/users/me`, {
        method: "PATCH",
        headers: {
          "Content-Type": "application/json",
          Authorization: `Bearer ${t1}`,
        },
        body: JSON.stringify({ role: "ADMIN" }),
      });
      assert.equal(rolePatch.status, 403);

      const badgePatch = await fetch(`${baseUrl}/api/v1/users/me`, {
        method: "PATCH",
        headers: {
          "Content-Type": "application/json",
          Authorization: `Bearer ${t1}`,
        },
        body: JSON.stringify({ badge: "Official Moderator" }),
      });
      assert.equal(badgePatch.status, 403);

      // Unsafe avatar URI rejected
      const unsafeAvatar = await fetch(`${baseUrl}/api/v1/users/me`, {
        method: "PATCH",
        headers: {
          "Content-Type": "application/json",
          Authorization: `Bearer ${t1}`,
        },
        body: JSON.stringify({ avatarUrl: "javascript:alert(1)" }),
      });
      assert.equal(unsafeAvatar.status, 400);

      // Valid profile update + setting profile PRIVATE
      const validPatch = await fetch(`${baseUrl}/api/v1/users/me`, {
        method: "PATCH",
        headers: {
          "Content-Type": "application/json",
          Authorization: `Bearer ${t1}`,
        },
        body: JSON.stringify({
          displayName: "Sari Updated",
          bio: "Penjelajah candi",
          privacy: { profileVisibility: "PRIVATE", remoteAiConsent: true },
        }),
      });
      assert.equal(validPatch.status, 200);
      const patched = (await validPatch.json()) as any;
      assert.equal(patched.data.user.displayName, "Sari Updated");
      assert.equal(patched.data.user.passwordHash, undefined);

      // Cross-account read of PRIVATE profile blocked (IDOR prevention)
      const crossRead = await fetch(`${baseUrl}/api/v1/users/${id1}`, {
        headers: { Authorization: `Bearer ${t2}` },
      });
      assert.equal(crossRead.status, 403);

      // Self read succeeds
      const selfRead = await fetch(`${baseUrl}/api/v1/users/${id1}`, {
        headers: { Authorization: `Bearer ${t1}` },
      });
      assert.equal(selfRead.status, 200);
      const pubJson = (await selfRead.json()) as any;
      assert.equal(pubJson.data.user.email, undefined);
      assert.equal(pubJson.data.user.passwordHash, undefined);
    });
  });

  it("rotates refresh tokens, detects replay to revoke family, and revokes on logout/delete", async () => {
    await withAuthServer({}, async (baseUrl) => {
      const reg = await postJson(baseUrl, "/api/v1/auth/register", {
        username: "rotasi_user",
        email: "rotasi@example.id",
        password: "SandiKuat123",
        acceptedTerms: true,
      });
      const access1 = reg.json.data.tokens.accessToken as string;
      const refresh1 = reg.json.data.tokens.refreshToken as string;

      // Rotate refresh1 -> refresh2
      const refRes = await postJson(baseUrl, "/api/v1/auth/refresh", {
        refreshToken: refresh1,
      });
      assert.equal(refRes.status, 200);
      const access2 = refRes.json.data.tokens.accessToken as string;
      const refresh2 = refRes.json.data.tokens.refreshToken as string;
      assert.notEqual(refresh1, refresh2);

      // Replay refresh1 -> must fail AND revoke the whole session family
      const replayRes = await postJson(baseUrl, "/api/v1/auth/refresh", {
        refreshToken: refresh1,
      });
      assert.equal(replayRes.status, 401);

      // Now refresh2 AND access2 (same family) are revoked!
      const afterReplayRefresh = await postJson(baseUrl, "/api/v1/auth/refresh", {
        refreshToken: refresh2,
      });
      assert.equal(afterReplayRefresh.status, 401);

      const meAfterReplay = await fetch(`${baseUrl}/api/v1/users/me`, {
        headers: { Authorization: `Bearer ${access2}` },
      });
      assert.equal(meAfterReplay.status, 401);

      // Login again, verify logout revokes access token immediately
      const login2 = await postJson(baseUrl, "/api/v1/auth/login", {
        email: "rotasi@example.id",
        password: "SandiKuat123",
      });
      const access3 = login2.json.data.tokens.accessToken as string;
      const logoutRes = await postJson(baseUrl, "/api/v1/auth/logout", {}, access3);
      assert.equal(logoutRes.status, 200);

      const meAfterLogout = await fetch(`${baseUrl}/api/v1/users/me`, {
        headers: { Authorization: `Bearer ${access3}` },
      });
      assert.equal(meAfterLogout.status, 401);

      // Login again, verify DELETE /users/me requires password and invalidates tokens
      const login3 = await postJson(baseUrl, "/api/v1/auth/login", {
        email: "rotasi@example.id",
        password: "SandiKuat123",
      });
      const access4 = login3.json.data.tokens.accessToken as string;
      const refresh4 = login3.json.data.tokens.refreshToken as string;

      const badDelete = await fetch(`${baseUrl}/api/v1/users/me`, {
        method: "DELETE",
        headers: {
          "Content-Type": "application/json",
          Authorization: `Bearer ${access4}`,
        },
        body: JSON.stringify({ password: "WrongPassword1" }),
      });
      assert.equal(badDelete.status, 401);

      const goodDelete = await fetch(`${baseUrl}/api/v1/users/me`, {
        method: "DELETE",
        headers: {
          "Content-Type": "application/json",
          Authorization: `Bearer ${access4}`,
        },
        body: JSON.stringify({ password: "SandiKuat123" }),
      });
      assert.equal(goodDelete.status, 200);

      const meAfterDelete = await fetch(`${baseUrl}/api/v1/users/me`, {
        headers: { Authorization: `Bearer ${access4}` },
      });
      assert.equal(meAfterDelete.status, 401);
      const refreshAfterDelete = await postJson(baseUrl, "/api/v1/auth/refresh", {
        refreshToken: refresh4,
      });
      assert.equal(refreshAfterDelete.status, 401);
      void access1;
    });
  });

  it("rejects invalid/expired/wrong-issuer JWTs and handles recovery without enumeration", async () => {
    await withAuthServer({}, async (baseUrl, recoveryTokens) => {
      const reg = await postJson(baseUrl, "/api/v1/auth/register", {
        username: "pulih_user",
        email: "pulih@example.id",
        password: "SandiAwal123",
        acceptedTerms: true,
      });
      const validAccess = reg.json.data.tokens.accessToken as string;

      const expiredJwt = jwt.sign(
        { role: "MEMBER", sid: "sess_test" },
        TEST_SECRET,
        {
          algorithm: "HS256",
          issuer: "https://api.julang.test",
          audience: "julang-android-test",
          subject: reg.json.data.user.userId,
          jwtid: "jti_exp",
          expiresIn: -10,
        }
      );
      const expiredRes = await fetch(`${baseUrl}/api/v1/users/me`, {
        headers: { Authorization: `Bearer ${expiredJwt}` },
      });
      assert.equal(expiredRes.status, 401);

      const wrongIssuerJwt = jwt.sign(
        { role: "MEMBER", sid: "sess_test" },
        TEST_SECRET,
        {
          algorithm: "HS256",
          issuer: "https://attacker.example",
          audience: "julang-android-test",
          subject: reg.json.data.user.userId,
          jwtid: "jti_iss",
          expiresIn: 300,
        }
      );
      const wrongIssRes = await fetch(`${baseUrl}/api/v1/users/me`, {
        headers: { Authorization: `Bearer ${wrongIssuerJwt}` },
      });
      assert.equal(wrongIssRes.status, 401);

      // Recovery returns 202 identically for known and unknown emails
      const recKnown = await postJson(baseUrl, "/api/v1/auth/recovery", {
        email: "pulih@example.id",
      });
      const recUnknown = await postJson(baseUrl, "/api/v1/auth/recovery", {
        email: "unknown@example.id",
      });
      assert.equal(recKnown.status, 202);
      assert.equal(recUnknown.status, 202);
      assert.equal(recKnown.json.data.message, recUnknown.json.data.message);

      const rawToken = recoveryTokens.get("pulih@example.id");
      assert.ok(rawToken);
      const confirm = await postJson(baseUrl, "/api/v1/auth/recovery/confirm", {
        recoveryToken: rawToken,
        newPassword: "SandiBaru456",
      });
      assert.equal(confirm.status, 200);

      // Old session revoked after password recovery
      const oldSessionCheck = await fetch(`${baseUrl}/api/v1/users/me`, {
        headers: { Authorization: `Bearer ${validAccess}` },
      });
      assert.equal(oldSessionCheck.status, 401);

      const loginNew = await postJson(baseUrl, "/api/v1/auth/login", {
        email: "pulih@example.id",
        password: "SandiBaru456",
      });
      assert.equal(loginNew.status, 200);
    });
  });

  it("rate-limits auth endpoints with 429 and Retry-After header", async () => {
    await withAuthServer({ configOverrides: { RATE_LIMIT_MAX_IP: "3" } }, async (baseUrl) => {
      for (let i = 0; i < 3; i += 1) {
        const res = await postJson(baseUrl, "/api/v1/auth/login", {
          email: "nope@example.id",
          password: "Sandi123",
        });
        assert.equal(res.status, 401);
      }
      const limited = await postJson(baseUrl, "/api/v1/auth/login", {
        email: "nope@example.id",
        password: "Sandi123",
      });
      assert.equal(limited.status, 429);
      assert.equal(limited.json.error.code, "RATE_LIMITED");
      assert.equal(limited.json.error.retryable, true);
      assert.ok(Number.parseInt(limited.headers.get("retry-after") || "0", 10) >= 1);
    });
  });

  it("returns 503 when Google OAuth is unconfigured, and validates verified Google claims when configured", async () => {
    await withAuthServer({}, async (baseUrl) => {
      const unconf = await postJson(baseUrl, "/api/v1/auth/google", {
        idToken: "fake.google.token.value",
      });
      assert.equal(unconf.status, 503);
      assert.equal(unconf.json.error.code, "UNAVAILABLE");
    });

    const verifier = new ClaimValidatingGoogleVerifier(
      "julang-web-client-123.apps.googleusercontent.com",
      async (token) => {
        if (token === "valid-google-token") {
          return {
            iss: "https://accounts.google.com",
            aud: "julang-web-client-123.apps.googleusercontent.com",
            sub: "google-sub-998877",
            email: "budaya@gmail.com",
            email_verified: true,
            name: "Budi Nusantara",
            picture: "https://lh3.googleusercontent.com/a/avatar",
            exp: Math.floor(Date.now() / 1000) + 3600,
            nonce: "nonce-abc-123",
          };
        }
        if (token === "unverified-email-token") {
          return {
            iss: "https://accounts.google.com",
            aud: "julang-web-client-123.apps.googleusercontent.com",
            sub: "google-sub-112233",
            email: "unverified@gmail.com",
            email_verified: false,
            exp: Math.floor(Date.now() / 1000) + 3600,
          };
        }
        return {
          iss: "https://evil.example",
          aud: "wrong-client",
          sub: "x",
          email: "x@gmail.com",
          email_verified: true,
          exp: Math.floor(Date.now() / 1000) + 3600,
        };
      }
    );

    await withAuthServer({ googleVerifier: verifier }, async (baseUrl) => {
      const badIssuer = await postJson(baseUrl, "/api/v1/auth/google", {
        idToken: "bad-issuer-token",
      });
      assert.equal(badIssuer.status, 401);

      const unverified = await postJson(baseUrl, "/api/v1/auth/google", {
        idToken: "unverified-email-token",
      });
      assert.equal(unverified.status, 403);

      const missingConsent = await postJson(baseUrl, "/api/v1/auth/google", {
        idToken: "valid-google-token",
        nonce: "nonce-abc-123",
      });
      assert.equal(missingConsent.status, 400);

      const ok = await postJson(baseUrl, "/api/v1/auth/google", {
        idToken: "valid-google-token",
        nonce: "nonce-abc-123",
        acceptedTerms: true,
      });
      assert.equal(ok.status, 200);
      assert.equal(ok.json.data.user.authProvider, "GOOGLE");
      assert.equal(ok.json.data.accountRef.role, "MEMBER");

      // Delete Google account with confirmation phrase
      const del = await fetch(`${baseUrl}/api/v1/users/me`, {
        method: "DELETE",
        headers: {
          "Content-Type": "application/json",
          Authorization: `Bearer ${ok.json.data.tokens.accessToken}`,
        },
        body: JSON.stringify({ confirmDelete: "HAPUS AKUN" }),
      });
      assert.equal(del.status, 200);
    });
  });
});
