import assert from 'node:assert/strict';
import { randomBytes } from 'node:crypto';
import { mkdtempSync, rmSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { test } from 'node:test';
import jwt from 'jsonwebtoken';
import { verifyAccessToken } from '../../src/auth/jwt';
import { createOptionalAuth } from '../../src/auth/middleware';
import { SqliteAuthStore } from '../../src/auth/sqliteStore';
import type { AuthStore } from "../../src/auth/store";
import { hashOpaqueToken, issueNewSession } from '../../src/auth/tokens';
import { loadConfig } from '../../src/config/env';

const config = () => loadConfig({ NODE_ENV: 'test', PORT: '0', JWT_SECRET: randomBytes(48).toString('base64'),
  JWT_ISSUER: 'https://julang.invalid', JWT_AUDIENCE: 'session-integrity', CORS_ALLOWED_ORIGINS: 'https://julang.invalid' });
const input = (name: string) => ({ username: name, email: `${name}@example.invalid`, displayName: name, role: 'MEMBER' as const,
  badge: null, avatarUrl: null, bio: '', interests: [], language: 'id', privacy: { profileVisibility: 'PUBLIC' as const, remoteAiConsent: false },
  authProvider: 'PASSWORD' as const, googleSub: null, passwordHash: 'old_credential_hash' });

test('password recovery rejects stale login snapshots and permits only the new credential to create sessions', async () => {
  const directory = mkdtempSync(join(tmpdir(), 'julang-session-integrity-')), durable = new SqliteAuthStore(join(directory, 'auth.sqlite'));
  try {
    for (const store of [new SqliteAuthStore(":memory:"), durable]) {
      const c = config(), user = await store.createUser(input('reset_race'));
      const stale = structuredClone(user);
      await store.saveRecoveryToken({ tokenHash: 'reset_fixture', userId: user.userId, expiresAtEpochMs: Date.now() + 60000, usedAtEpochMs: null });
      assert.equal(await store.confirmPasswordRecovery('reset_fixture', 'new_credential_hash', Date.now()), true);
      await assert.rejects(issueNewSession(c, store, stale), error => (error as { statusCode: number }).statusCode === 401);
      const current = await store.findActiveUserById(user.userId); assert.ok(current);
      const valid = await issueNewSession(c, store, current);
      assert.equal(await store.isSessionFamilyRevoked(valid.sessionContextId), false);
      assert.ok(await store.findRefreshToken(hashOpaqueToken(valid.refreshToken)));
      await store.deleteUser(user.userId);
      await assert.rejects(issueNewSession(c, store, current), error => (error as { statusCode: number }).statusCode === 401);
    }
  } finally { durable.close(); rmSync(directory, { recursive: true, force: true }); }
});

async function optionalResult(store: AuthStore, header?: string, c = config()) {
  const req = { header: () => header };
  let result: unknown;
  await createOptionalAuth(c, store)(req as never, {} as never, error => { result = error; });
  return result;
}

test('optional auth allows omitted credentials and rejects malformed supplied credentials', async () => {
  const store = new SqliteAuthStore(":memory:");
  assert.equal(await optionalResult(store), undefined);
  for (const header of ['', 'Basic fixture', 'Bearer', 'Bearer invalid']) {
    assert.equal((await optionalResult(store, header) as { statusCode?: number })?.statusCode, 401);
  }
});

test('optional auth rejects revoked/deleted sessions and preserves storage failure classification', async () => {
  const c = config(), store = new SqliteAuthStore(":memory:"), user = await store.createUser(input('optional_lifecycle'));
  const active = await issueNewSession(c, store, user);
  assert.equal(await optionalResult(store, `Bearer ${active.accessToken}`, c), undefined);
  await store.revokeSessionFamily(active.sessionContextId, Date.now());
  assert.equal((await optionalResult(store, `Bearer ${active.accessToken}`, c) as { statusCode: number }).statusCode, 401);
  const next = await issueNewSession(c, store, user);
  await store.deleteUser(user.userId);
  assert.equal((await optionalResult(store, `Bearer ${next.accessToken}`, c) as { statusCode: number }).statusCode, 401);
  const failure = new Error('synthetic storage outage');
  store.isJtiRevoked = async () => { throw failure; };
  assert.equal(await optionalResult(store, `Bearer ${next.accessToken}`, c), failure);
});

test('signed access tokens require bounded identifiers and explicit coherent expiry claims', () => {
  const c = config(), now = Math.floor(Date.now() / 1000);
  const base = { sub: 'u_fixture_user', sid: 'sess_fixture', jti: 'jti_fixture', role: 'MEMBER', iat: now, exp: now + 60 };
  const sign = (claims: Record<string, unknown>) => jwt.sign(Object.fromEntries(Object.entries(claims).filter(([, value]) => value !== undefined)), c.jwtSecret,
    { algorithm: 'HS256', issuer: c.jwtIssuer, audience: c.jwtAudience, noTimestamp: claims.iat === undefined });
  assert.equal(verifyAccessToken(c, sign(base)).sub, base.sub);
  for (const changes of [{ exp: undefined }, { iat: undefined }, { exp: now - 1 }, { iat: now + 60 }, { iat: now + 10 }, { sub: '' }, { sid: '' }, { jti: '' },
    { sub: 'u'.repeat(65) }, { sid: 's'.repeat(129) }, { jti: 'j'.repeat(129) }]) {
    const token = sign({ ...base, ...changes });
    assert.throws(() => verifyAccessToken(c, token), error => (error as { statusCode: number }).statusCode === 401);
  }
});
