import { SqliteAuthStore } from "../../src/auth/sqliteStore";
import assert from 'node:assert/strict';
import { randomBytes } from 'node:crypto';
import { chmodSync, mkdtempSync, rmSync, statSync, symlinkSync, writeFileSync } from 'node:fs';
import { IncomingMessage, ServerResponse } from 'node:http';
import type { Socket } from 'node:net';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { Duplex } from 'node:stream';
import { test } from 'node:test';
import type { Express } from 'express';
import sharp from 'sharp';
import { createApp } from '../../src/app';
import { createAiRouter } from '../../src/ai/routes';
import { signAccessToken } from '../../src/auth/jwt';
import { createCommunityRouter } from '../../src/community/routes';
import { sanitizeCommunityImage } from '../../src/community/images';
import { CommunityStore } from '../../src/community/store';
import { loadConfig } from '../../src/config/env';
import { createStructuredLogger } from '../../src/core/logger';
import { encodePng } from '../../src/places/png';
import { loadLegacyCatalog, PlacesService } from '../../src/places/service';

// Exercise the real Express pipeline without opening sockets or calling external services.
async function dispatch(app: Express, path: string, token?: string, body?: unknown, headers: Record<string, string> = {}) {
  const bytes = Buffer.isBuffer(body) ? body : body === undefined ? Buffer.alloc(0) : Buffer.from(JSON.stringify(body));
  const chunks: Buffer[] = [];
  const socket = new Duplex({ read() {}, write(chunk, _encoding, done) { chunks.push(Buffer.from(chunk)); done(); } }) as Socket;
  Object.defineProperty(socket, 'remoteAddress', { value: '127.0.0.1' });
  const req = new IncomingMessage(socket);
  req.method = body === undefined ? 'GET' : 'POST';
  req.url = path;
  req.headers = { host: 'localhost', connection: 'close', 'content-type': 'application/json',
    'content-length': String(bytes.length), ...(token ? { authorization: `Bearer ${token}` } : {}), ...headers };
  req.httpVersion = '1.1'; req.httpVersionMajor = 1; req.httpVersionMinor = 1; req.complete = true;
  const res = new ServerResponse(req); res.assignSocket(socket);
  const finished = new Promise<void>((resolve, reject) => {
    const timer = setTimeout(() => reject(new Error(`Timeout dispatching ${path}`)), 3000);
    res.once('finish', () => { clearTimeout(timer); resolve(); });
    res.once('error', err => { clearTimeout(timer); reject(err); });
  });
  req.push(bytes); req.push(null); app(req, res); await finished;
  const raw = Buffer.concat(chunks), payload = raw.subarray(raw.indexOf('\r\n\r\n') + 4);
  socket.destroy();
  return { status: res.statusCode, headers: res.getHeaders(),
    json: String(res.getHeader('Content-Type')).includes('application/json') ? JSON.parse(payload.toString()) : null };
}

function config(extra: Record<string, string> = {}) {
  return loadConfig({ NODE_ENV: 'test', PORT: '0', JWT_SECRET: randomBytes(48).toString('base64'),
    JWT_ISSUER: 'https://julang.test', JWT_AUDIENCE: 'privacy-test', CORS_ALLOWED_ORIGINS: 'https://julang.test',
    RATE_LIMIT_MAX_IP: '1000', RATE_LIMIT_MAX_ACCOUNT: '1000', ...extra });
}
async function user(store: SqliteAuthStore, username: string) {
  return store.createUser({ username, email: `${username}@example.invalid`, displayName: username, role: 'MEMBER',
    badge: null, avatarUrl: null, bio: '', interests: [], language: 'id',
    privacy: { profileVisibility: 'PUBLIC', remoteAiConsent: false }, authProvider: 'PASSWORD', googleSub: null, passwordHash: null });
}

test('configured AI providers receive data only after explicit per-request remote consent', async () => {
  const c = config({ GEMINI_API_KEY: 'fixture-provider-key', LLM_BASE_URL: 'https://provider.invalid', LLM_API_KEY: 'fixture-key' });
  const auth = new SqliteAuthStore(":memory:"), alice = await user(auth, 'alice_ai_consent');
  const token = signAccessToken(c, { userId: alice.userId, role: alice.role, sessionId: 'sess_privacy' }).token;
  const { app } = createApp({ config: c, authStore: auth, logger: createStructuredLogger(() => {}), routers: { "/api/v1/ai": createAiRouter({ config: c, authStore: auth, placesService: new PlacesService(loadLegacyCatalog('../app/src/main/assets/culture_places.json')),
      retrieval: { async query() { return { items: [], nextCursor: null }; }, async comments() { return { items: [], nextCursor: null }; } } }) } });
  const originalFetch = globalThis.fetch, calls: RequestInit[] = [];
  globalThis.fetch = (async (_url, init) => {
    calls.push(init!);
    return new Response(JSON.stringify({ candidates: [{ content: { parts: [{ text: 'Ringkasan dari sumber.' }] } }] }), { status: 200 });
  }) as typeof fetch;
  try {
    for (const flags of [{}, { remoteConsent: true }, { remoteRequested: false, remoteConsent: true }, { remoteRequested: false, remoteConsent: false }]) {
      const response = await dispatch(app, '/api/v1/ai/query', token, { query: 'Borobudur', ...flags });
      assert.equal(response.status, 200);
      assert.equal(response.json.data.grounded, true);
      assert.equal(response.json.data.usedRemoteLlm, false);
    }
    for (const remoteConsent of [undefined, false]) {
      assert.equal((await dispatch(app, '/api/v1/ai/query', token, { query: 'Borobudur', remoteRequested: true, remoteConsent })).status, 403);
    }
    const oversizedHistory = await dispatch(app, '/api/v1/ai/query', token, {
      query: 'Borobudur', history: Array.from({ length: 1000 }, () => ({ role: 'user', text: 'x' })),
    });
    assert.equal(oversizedHistory.status, 400);
    assert.equal(oversizedHistory.json.error.code, 'VALIDATION_ERROR');
    assert.equal(calls.length, 0, 'no query/history/source data may leave the server without consent');
    const allowed = await dispatch(app, '/api/v1/ai/query', token, { query: 'Borobudur', remoteRequested: true, remoteConsent: true });
    assert.equal(allowed.json.data.usedRemoteLlm, true);
    assert.equal(calls.length, 1);
    assert.equal(calls[0].redirect, 'error');
    const sent = JSON.parse(String(calls[0].body));
    const sourceData = JSON.parse(sent.contents[0].parts[0].text);
    assert.equal(sourceData.query, 'Borobudur');
    assert.ok(sourceData.sources.length > 0);
  } finally { globalThis.fetch = originalFetch; }
});

test('private account responses forbid caching while public metadata may explicitly opt in', async () => {
  const c = config(), auth = new SqliteAuthStore(":memory:"), alice = await user(auth, 'alice_cache');
  const token = signAccessToken(c, { userId: alice.userId, role: alice.role, sessionId: 'sess_cache' }).token;
  const { app } = createApp({ config: c, authStore: auth, logger: createStructuredLogger(() => {}) });
  const self = await dispatch(app, '/api/v1/users/me', token);
  assert.equal(self.status, 200);
  assert.equal(self.headers['cache-control'], 'no-store');
  const error = await dispatch(app, '/api/v1/users/me', 'invalid-session-token');
  assert.equal(error.status, 401);
  assert.equal(error.headers['cache-control'], 'no-store');
});

test('AI preserves catalog provenance and verifies only catalog records with a real verification date', async () => {
  const c = config(), auth = new SqliteAuthStore(":memory:"), alice = await user(auth, 'alice_catalog');
  const token = signAccessToken(c, { userId: alice.userId, role: alice.role, sessionId: 'sess_catalog' }).token;
  const now = Date.now(), original = loadLegacyCatalog('../app/src/main/assets/culture_places.json').find(place => place.placeId === 'borobudur')!;
  const places = new PlacesService([
    original,
    { ...original, placeId: 'catalog_cached', provenance: 'PROVIDER_CACHED', updatedAtEpochMs: now - 2000, verifiedAtEpochMs: now - 1000 },
    { ...original, placeId: 'catalog_verified', provenance: 'VERIFIED_CATALOG', updatedAtEpochMs: now - 500, verifiedAtEpochMs: now - 1000 },
    { ...original, placeId: 'catalog_missing_date', provenance: 'VERIFIED_CATALOG', updatedAtEpochMs: now - 500 },
    { ...original, placeId: 'catalog_future_date', provenance: 'VERIFIED_CATALOG', updatedAtEpochMs: now - 500, verifiedAtEpochMs: now + 1000 },
  ]);
  const { app } = createApp({ config: c, authStore: auth, logger: createStructuredLogger(() => {}), routers: { "/api/v1/ai": createAiRouter({ config: c, authStore: auth, placesService: places, nowMs: () => now,
      retrieval: { async query() { return { items: [], nextCursor: null }; }, async comments() { return { items: [], nextCursor: null }; } } }) } });
  const response = await dispatch(app, '/api/v1/ai/query', token, { query: 'Borobudur' });
  assert.equal(response.status, 200);
  const sources = new Map<string, { classification: string; provenance: string; timestampEpochMs: number }>(
    response.json.data.sources.map((source: { placeId: string }) => [source.placeId, source]));
  assert.equal(sources.size, 5);
  assert.equal(sources.get('borobudur')!.classification, 'CATALOG_REFERENCE');
  assert.equal(sources.get('borobudur')!.provenance, 'PROVIDER_CACHED');
  assert.equal(sources.get('borobudur')!.timestampEpochMs, 0);
  assert.equal(sources.get('catalog_cached')!.classification, 'CATALOG_REFERENCE');
  assert.equal(sources.get('catalog_cached')!.provenance, 'PROVIDER_CACHED');
  assert.equal(sources.get('catalog_cached')!.timestampEpochMs, now - 2000);
  assert.equal(sources.get('catalog_verified')!.classification, 'VERIFIED_METADATA');
  assert.equal(sources.get('catalog_verified')!.provenance, 'VERIFIED_CATALOG');
  assert.equal(sources.get('catalog_verified')!.timestampEpochMs, now - 1000);
  assert.equal(sources.get('catalog_missing_date')!.classification, 'CATALOG_REFERENCE');
  assert.equal(sources.get('catalog_future_date')!.classification, 'CATALOG_REFERENCE');
  assert.equal(places.place('borobudur').verifiedAtEpochMs, null, 'retrieval must not manufacture catalog verification');
});

test('community storage creates private SQLite files and rejects shared files and symlinks', () => {
  const directory = mkdtempSync(join(tmpdir(), 'julang-community-private-'));
  try {
    const file = join(directory, 'community.sqlite'), store = new CommunityStore(file);
    try {
      assert.equal(statSync(file).mode & 0o077, 0);
      assert.equal(statSync(`${file}-wal`).mode & 0o077, 0);
      assert.equal(statSync(`${file}-shm`).mode & 0o077, 0);
    } finally { store.close(); }
    chmodSync(file, 0o644);
    assert.throws(() => new CommunityStore(file), /private permissions/);
    chmodSync(file, 0o600);
    const linked = join(directory, 'linked.sqlite'); symlinkSync(file, linked);
    assert.throws(() => new CommunityStore(linked), /symlink/);
    const placeFile = join(directory, 'places.json');
    writeFileSync(placeFile, '{}', { mode: 0o644 });
    assert.throws(() => new PlacesService([], placeFile), /private permissions/);
  } finally { rmSync(directory, { recursive: true, force: true }); }
});

test('community media enforces ownership, visibility, blocks, moderation, deletion and avatar privacy', async () => {
  const c = config(), auth = new SqliteAuthStore(":memory:");
  const alice = await user(auth, 'alice_media'), bob = await user(auth, 'bob_media');
  const a = { userId: alice.userId, role: alice.role }, b = { userId: bob.userId, role: bob.role };
  const aToken = signAccessToken(c, { ...a, sessionId: 'sess_alice_media' }).token;
  const bToken = signAccessToken(c, { ...b, sessionId: 'sess_bob_media' }).token;
  const store = new CommunityStore(':memory:', { placeAllowed: () => true, mediaAllowed: () => true });
  const { app } = createApp({ config: c, authStore: auth, logger: createStructuredLogger(() => {}),
    routers: { "/api/v1/community": createCommunityRouter({ config: c, authStore: auth, store }) } });
  const image = encodePng(1, 1, Buffer.from([10, 20, 30, 255]));
  const command = { title: 'Foto perjalanan', body: 'Catatan perjalanan budaya', kind: 'DISCUSSION', community: 'topic_budaya', placeIds: [] };
  let uploadIndex = 0;
  const upload = () => store.saveMedia(a, 'image/png', encodePng(1, 1, Buffer.from([++uploadIndex, 20, 30, 255])));
  try {
    store.acknowledge(a, 'community-v1'); store.acknowledge(b, 'community-v1');
    const jpeg = await sharp(image).withExif({ IFD0: { Artist: 'PRIVATE GPS EXIF FIXTURE' } }).jpeg().toBuffer();
    const uploaded = await dispatch(app, '/api/v1/community/media', aToken, jpeg, { 'content-type': 'image/jpeg' });
    assert.equal(uploaded.status, 201);
    const stored = store.getMedia(uploaded.json.data.id)!;
    assert.equal((await sharp(stored.bytes).metadata()).exif, undefined);
    assert.equal((await dispatch(app, '/api/v1/community/media', aToken, Buffer.from([255, 216, 255]), { 'content-type': 'image/jpeg' })).status, 400);
    const pending = upload();
    assert.equal((await dispatch(app, '/api/v1/community/media', aToken, Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]), { 'content-type': 'image/png' })).status, 400);
    assert.equal((await dispatch(app, pending.url)).status, 404);
    assert.equal((await dispatch(app, pending.url, bToken)).status, 404);
    assert.equal((await dispatch(app, pending.url, aToken)).status, 200);
    assert.throws(() => store.create(b, 'op_steal', { ...command, visibility: 'PUBLIC', mediaIds: [pending.id] }), /Media/);

    const privatePhoto = upload();
    store.create(a, 'op_private', { ...command, visibility: 'PRIVATE', mediaIds: [privatePhoto.id] });
    assert.equal((await dispatch(app, privatePhoto.url)).status, 404);
    assert.equal((await dispatch(app, privatePhoto.url, bToken)).status, 404);
    assert.equal((await dispatch(app, privatePhoto.url, aToken)).status, 200);

    const authPhoto = upload();
    store.create(a, 'op_authenticated', { ...command, visibility: 'AUTHENTICATED', mediaIds: [authPhoto.id] });
    assert.equal((await dispatch(app, authPhoto.url)).status, 404);
    assert.equal((await dispatch(app, authPhoto.url, bToken)).status, 200);

    const publicPhoto = upload();
    const thread = store.create(a, 'op_public', { ...command, visibility: 'PUBLIC', mediaIds: [publicPhoto.id] });
    const publicResponse = await dispatch(app, publicPhoto.url);
    assert.equal(publicResponse.status, 200);
    assert.equal(publicResponse.headers['cache-control'], 'private, no-store');
    store.setBlocked(b, 'op_block', a.userId, true);
    assert.equal((await dispatch(app, publicPhoto.url, bToken)).status, 404);
    store.setBlocked(b, 'op_unblock', a.userId, false);
    store.moderate({ userId: 'admin_fixture', role: 'ADMIN' }, 'op_hide', thread.id, 'HIDE', 'Konten ditinjau');
    assert.equal((await dispatch(app, publicPhoto.url)).status, 404);
    store.remove(a, 'op_delete', thread.id, store.status(a, thread.id).revision);
    assert.equal((await dispatch(app, publicPhoto.url)).status, 404);

    await auth.updateUserProfile(alice.userId, { avatarUrl: pending.url });
    assert.equal((await dispatch(app, pending.url)).status, 200);
    await auth.updateUserProfile(alice.userId, { privacy: { profileVisibility: 'PRIVATE', remoteAiConsent: false } });
    assert.equal((await dispatch(app, pending.url)).status, 404);
    assert.equal((await dispatch(app, pending.url, bToken)).status, 404);
    await auth.deleteUser(alice.userId);
    assert.equal((await dispatch(app, privatePhoto.url, bToken)).status, 404);
  } finally { store.close(); }
});

test('community JPEG decoding rejects truncated, forged, oversized and mismatched uploads and removes metadata', async () => {
  const image = await sharp({ create: { width: 8, height: 6, channels: 3, background: '#34af55' } })
    .withExif({ IFD0: { Artist: 'PRIVATE CAMERA FIXTURE' } }).jpeg().toBuffer();
  const clean = await sanitizeCommunityImage('image/jpeg', image);
  const metadata = await sharp(clean).metadata();
  assert.equal(metadata.width, 8); assert.equal(metadata.height, 6);
  assert.equal(metadata.exif, undefined); assert.equal(metadata.icc, undefined);
  assert.equal(clean.includes(Buffer.from('PRIVATE CAMERA FIXTURE')), false);
  for (const bytes of [Buffer.from([255, 216, 255]), image.subarray(0, 20), image.subarray(0, image.length - 2)])
    await assert.rejects(sanitizeCommunityImage('image/jpeg', bytes), /JPEG/);
  await assert.rejects(sanitizeCommunityImage('image/png', image), /PNG/);
  await assert.rejects(sanitizeCommunityImage('image/jpeg', Buffer.alloc(2 * 1024 * 1024 + 1)), /2 MB/);
  const wide = await sharp({ create: { width: 2049, height: 1, channels: 3, background: 'white' } }).jpeg().toBuffer();
  await assert.rejects(sanitizeCommunityImage('image/jpeg', wide), /2048/);
  const results = await Promise.allSettled(Array.from({ length: 5 }, () => sanitizeCommunityImage('image/jpeg', image)));
  assert.equal(results.filter(r => r.status === 'fulfilled').length, 4);
  const rejected = results.find(r => r.status === 'rejected') as PromiseRejectedResult;
  assert.equal(rejected.reason.statusCode, 429);
  assert.ok((await sanitizeCommunityImage('image/jpeg', image)).length > 0, 'transform slots recover after work finishes');
});

test('HTTP uploads return explicit retryable storage errors without affecting existing media or another owner quota', async () => {
  const first = encodePng(1, 1, Buffer.from([1, 20, 30, 255]));
  const second = encodePng(1, 1, Buffer.from([2, 20, 30, 255]));
  const c = config({ COMMUNITY_MEDIA_MAX_OWNER_BYTES: String(first.length), COMMUNITY_MEDIA_MAX_TOTAL_BYTES: String(first.length * 2) });
  const auth = new SqliteAuthStore(":memory:"), alice = await user(auth, 'alice_http_quota'), bob = await user(auth, 'bob_http_quota'), carol = await user(auth, 'carol_http_quota');
  const token = (owner: typeof alice) => signAccessToken(c, { userId: owner.userId, role: owner.role, sessionId: `sess_${owner.username}` }).token;
  const store = new CommunityStore(':memory:', undefined, undefined, { maxOwnerBytes: c.communityMediaMaxOwnerBytes, maxTotalBytes: c.communityMediaMaxTotalBytes });
  const { app } = createApp({ config: c, authStore: auth, logger: createStructuredLogger(() => {}),
    routers: { "/api/v1/community": createCommunityRouter({ config: c, authStore: auth, store }) } });
  const upload = (owner: typeof alice, bytes: Buffer) => dispatch(app, '/api/v1/community/media', token(owner), bytes, { 'content-type': 'image/png' });
  try {
    const saved = await upload(alice, first); assert.equal(saved.status, 201);
    const duplicate = await upload(alice, first); assert.equal(duplicate.status, 201);
    assert.equal(duplicate.json.data.id, saved.json.data.id);
    const fullOwner = await upload(alice, second);
    assert.equal(fullOwner.status, 503); assert.equal(fullOwner.json.error.code, 'UNAVAILABLE');
    assert.equal(fullOwner.json.error.retryable, true); assert.equal(fullOwner.headers['retry-after'], '60');
    const other = await upload(bob, first); assert.equal(other.status, 201);
    assert.notEqual(other.json.data.id, saved.json.data.id);
    const fullServer = await upload(carol, first);
    assert.equal(fullServer.status, 503); assert.equal(fullServer.json.error.code, 'UNAVAILABLE');
    assert.equal(fullServer.json.error.retryable, true); assert.equal(fullServer.headers['retry-after'], '60');
    assert.equal((await dispatch(app, saved.json.data.url, token(alice))).status, 200);
  } finally { store.close(); }
});
