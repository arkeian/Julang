import assert from 'node:assert/strict';
import { mkdtempSync, rmSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { DatabaseSync } from 'node:sqlite';
import { test } from 'node:test';
import { Worker } from 'node:worker_threads';
import { AppError } from '../../src/core/errors';
import { CommunityStore } from '../../src/community/store';
import type { CommunityMediaLimits } from '../../src/config/env';
import { encodePng } from '../../src/places/png';

const alice = { userId: 'u_alice_quota', role: 'MEMBER' as const };
const bob = { userId: 'u_bob_quota', role: 'MEMBER' as const };
const image = (value: number) => encodePng(1, 1, Buffer.from([value, 20, 30, 255]));
const quotaError = (error: unknown) => error instanceof AppError && error.statusCode === 503 &&
  error.code === 'UNAVAILABLE' && error.retryable && error.retryAfterSec === 60;

test('owner and aggregate quotas count existing bytes, deduplicate within owner, and never partially insert', () => {
  const dir = mkdtempSync(join(tmpdir(), 'julang-media-quota-')), file = join(dir, 'community.sqlite');
  const first = image(1), second = image(2), third = image(3);
  let store = new CommunityStore(file, undefined, undefined, { maxOwnerBytes: first.length, maxTotalBytes: first.length * 2 });
  try {
    const saved = store.saveMedia(alice, 'image/png', first);
    assert.deepEqual(store.saveMedia(alice, 'image/png', first), saved, 'retry must not spend storage twice');
    assert.throws(() => store.saveMedia(alice, 'image/png', second), quotaError);
    const other = store.saveMedia(bob, 'image/png', first);
    assert.notEqual(other.id, saved.id, 'deduplication must not reveal or reuse another owner media ID');
    assert.throws(() => store.saveMedia({ userId: 'u_carol_quota', role: 'MEMBER' }, 'image/png', third), quotaError);
    const db = new DatabaseSync(file);
    try {
      assert.deepEqual({ ...db.prepare('SELECT count(*) n, sum(length(bytes)) bytes FROM community_media').get() }, { n: 2, bytes: first.length * 2 });
    } finally { db.close(); }
    store.close();
    store = new CommunityStore(file, undefined, undefined, { maxOwnerBytes: 1, maxTotalBytes: 1 });
    assert.deepEqual(store.getMedia(saved.id)?.bytes, first, 'lower limits must not remove or hide existing media');
    assert.deepEqual(store.getMedia(other.id)?.bytes, first);
    assert.equal(store.saveMedia(alice, 'image/png', first).id, saved.id, 'existing duplicate remains usable above lowered limits');
    assert.throws(() => store.saveMedia(alice, 'image/png', second), quotaError);
  } finally { store.close(); rmSync(dir, { recursive: true, force: true }); }
});

test('quota configuration cannot be disabled or exceeded through direct store construction', () => {
  for (const limits of [
    { maxOwnerBytes: 0, maxTotalBytes: 10 }, { maxOwnerBytes: 11, maxTotalBytes: 10 },
    { maxOwnerBytes: Number.NaN, maxTotalBytes: 10 }, { maxOwnerBytes: 1, maxTotalBytes: Number.POSITIVE_INFINITY },
  ]) assert.throws(() => new CommunityStore(':memory:', undefined, undefined, limits), /storage limits/);
});

async function raceUploads(file: string, limits: CommunityMediaLimits, owners: string[], images: Buffer[]) {
  const workers: Worker[] = [];
  try {
    const ready = owners.map((owner, index) => {
      const worker = new Worker(`
        const { parentPort, workerData } = require('node:worker_threads');
        const { CommunityStore } = require(workerData.module);
        const store = new CommunityStore(workerData.file, undefined, undefined, workerData.limits);
        parentPort.postMessage('ready');
        parentPort.once('message', () => {
          try {
            const media = store.saveMedia({ userId: workerData.owner, role: 'MEMBER' }, 'image/png', Buffer.from(workerData.bytes));
            parentPort.postMessage({ status: 201, id: media.id });
          } catch (error) {
            parentPort.postMessage({ status: error.statusCode || 500, retryable: error.retryable, code: error.code });
          } finally { store.close(); }
        });
      `, { eval: true, workerData: { module: require.resolve('../../src/community/store'), file, limits, owner, bytes: images[index] } });
      workers.push(worker);
      return new Promise<void>((resolve, reject) => { worker.once('error', reject); worker.once('message', () => resolve()); });
    });
    await Promise.all(ready);
    const results = workers.map(worker => new Promise<{ status: number; id?: string; retryable?: boolean; code?: string }>((resolve, reject) => {
      worker.once('error', reject); worker.once('message', resolve);
    }));
    workers.forEach(worker => worker.postMessage('upload'));
    return await Promise.all(results);
  } finally { await Promise.all(workers.map(worker => worker.terminate())); }
}

test('independent SQLite upload connections atomically enforce owner/global caps and concurrent deduplication', { timeout: 15000 }, async () => {
  const first = image(1), second = image(2);
  for (const scenario of ['owner', 'global', 'duplicate']) {
    const dir = mkdtempSync(join(tmpdir(), 'julang-media-race-')), file = join(dir, 'community.sqlite');
    const limits = { maxOwnerBytes: first.length, maxTotalBytes: first.length * (scenario === 'owner' ? 2 : 1) };
    const store = new CommunityStore(file, undefined, undefined, limits);
    try {
      const results = await raceUploads(file, limits, [alice.userId, scenario === 'global' ? bob.userId : alice.userId],
        [first, scenario === 'duplicate' ? first : second]);
      assert.equal(results.filter(result => result.status === 201).length, scenario === 'duplicate' ? 2 : 1, scenario);
      if (scenario === 'duplicate') assert.equal(results[0].id, results[1].id);
      else {
        const rejected = results.find(result => result.status !== 201)!;
        assert.equal(rejected.status, 503, scenario); assert.equal(rejected.retryable, true); assert.equal(rejected.code, 'UNAVAILABLE');
      }
      const db = new DatabaseSync(file);
      try {
        const usage = db.prepare('SELECT count(*) n, sum(length(bytes)) bytes FROM community_media').get()!;
        assert.equal(usage.n, 1, scenario); assert.ok(Number(usage.bytes) <= first.length, scenario);
      } finally { db.close(); }
    } finally { store.close(); rmSync(dir, { recursive: true, force: true }); }
  }
});
