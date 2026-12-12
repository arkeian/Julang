/** Synthetic-only migration rehearsal. Live legacy exports are deliberately rejected. */
import { z } from 'zod';
import { DatabaseSync } from 'node:sqlite';
import { openSync, closeSync, realpathSync } from 'node:fs';
import { dirname, basename } from 'node:path';
import { createHash } from 'node:crypto';
import { CommunityStore, type Actor, type CommunityAdapters } from './store';
import { text, places, parse } from './validation';
import { ensurePrivateFile } from '../core/privateFile';
const account = z.string().regex(/^u_fixture_[a-z]{1,16}$/), legacy = z.string().regex(/^legacy_[0-9]{1,4}$/);
const fields = { _id: legacy, user: account, content: text(4000), placeIds: places, upvotes: z.array(account).max(10), downvotes: z.array(account).max(10), createdAtEpochMs: z.number().int().min(0).max(2000000000000) };
const thread = z.object({ ...fields, title: text(160), kind: z.enum(['DISCUSSION', 'QUESTION', 'RECOMMENDATION', 'BROADCAST']), community: z.string().regex(/^(region|city|place|topic)_[a-z0-9_-]{1,50}$/) }).strict();
const comment = z.object({ ...fields, threadId: legacy, parentId: legacy.nullable() }).strict();
const dataset = z.object({ provenance: z.literal('SYNTHETIC'), accounts: z.array(account).min(1).max(10), threads: z.array(thread).max(20), broadcasts: z.array(thread).max(5), comments: z.array(comment).max(20), bookmarks: z.array(z.object({ user: account, threadId: legacy }).strict()).max(10) }).strict();
const tables = ['content', 'tags', 'votes', 'saves', 'blocks', 'policy', 'grants', 'operations', 'limits', 'reports', 'audit', 'appeals', 'community_media', 'community_hides', 'community_mentions'];
function digest(db: DatabaseSync) { return createHash('sha256').update(JSON.stringify(tables.map(t => db.prepare(`SELECT * FROM ${t} ORDER BY rowid`).all()))).digest('hex'); }
function pathCheck(file: string) { if (basename(file) !== 'synthetic.sqlite' || !/^\/tmp\/w06-community-[a-zA-Z0-9_-]+$/.test(realpathSync(dirname(file))))
    throw new Error('Only a new /tmp/w06-community-*/synthetic.sqlite fixture is allowed'); }
function migrate(file: string, input: unknown, adapters: CommunityAdapters) {
    const data = parse(dataset, input), all = [...data.threads, ...data.broadcasts, ...data.comments];
    if (new Set(all.map(r => r._id)).size !== all.length || new Set(data.accounts).size !== data.accounts.length)
        throw new Error('Duplicate synthetic identity');
    for (const r of all) {
        if (!data.accounts.includes(r.user) || [...r.upvotes, ...r.downvotes].some(a => !data.accounts.includes(a)) || new Set([...r.upvotes, ...r.downvotes]).size !== r.upvotes.length + r.downvotes.length)
            throw new Error('Invalid vote or author mapping');
    }
    if (data.threads.some(t => t.kind === 'BROADCAST') || data.broadcasts.some(t => t.kind !== 'BROADCAST'))
        throw new Error('Invalid legacy collection kind');
    let clock = 1729999999999;
    const store = new CommunityStore(file, adapters, () => clock);
    const map: Record<string, string> = {};
    const actor = (userId: string): Actor => ({ userId, role: 'MEMBER' });
    const before = store.counts();
    if (before.threads || before.comments || before.votes) {
        store.close();
        throw new Error('Migration target must be empty');
    }
    try {
        for (const a of data.accounts)
            store.acknowledge(actor(a), 'community-v1');
        for (const t of [...data.threads, ...data.broadcasts]) {
            clock = t.createdAtEpochMs;
            map[t._id] = store.create(actor(t.user), 'op_import_' + t._id, { title: t.title, body: t.content, kind: t.kind, community: t.community, visibility: 'PUBLIC', placeIds: t.placeIds }).id;
        }
        const remaining = [...data.comments];
        while (remaining.length) {
            const index = remaining.findIndex(c => map[c.threadId] && (!c.parentId || map[c.parentId]));
            if (index < 0)
                throw new Error('Missing or cyclic comment ancestry');
            const c = remaining.splice(index, 1)[0];
            clock = c.createdAtEpochMs;
            map[c._id] = store.reply(actor(c.user), 'op_import_' + c._id, map[c.threadId], { body: c.content, parentId: c.parentId ? map[c.parentId] : null, placeIds: c.placeIds }).id;
        }
        for (const r of all) {
            for (const user of r.upvotes)
                store.setVote(actor(user), 'op_up_' + r._id, map[r._id], 1);
            for (const user of r.downvotes)
                store.setVote(actor(user), 'op_down_' + r._id, map[r._id], -1);
        }
        for (const b of data.bookmarks) {
            if (!data.accounts.includes(b.user) || !map[b.threadId])
                throw new Error('Invalid bookmark');
            store.setSaved(actor(b.user), 'op_save_' + b.threadId, map[b.threadId], true);
        }
        const after = store.counts();
        return { before, after, map, expected: { threads: data.threads.length + data.broadcasts.length, comments: data.comments.length, votes: all.reduce((n, r) => n + r.upvotes.length + r.downvotes.length, 0) }, pendingBroadcasts: data.broadcasts.length, legacyCredentialsImported: 0 };
    }
    finally {
        store.close();
    }
}
export function dryRunSynthetic(input: unknown, adapters: CommunityAdapters) { return migrate(':memory:', input, adapters); }
export function applySynthetic(file: string, input: unknown, adapters: CommunityAdapters) {
    // Validate full graph and payload before creating a durable destination.
    dryRunSynthetic(input, adapters);
    pathCheck(file);
    closeSync(openSync(file, 'wx', 0o600));
    const result = migrate(file, input, adapters);
    const db = new DatabaseSync(file);
    try {
        db.exec('CREATE TABLE synthetic_migration(provenance TEXT,status TEXT,digest TEXT)');
        db.prepare('INSERT INTO synthetic_migration VALUES(?,?,?)').run('W06_SYNTHETIC_ONLY', 'APPLIED', digest(db));
    }
    finally {
        db.close();
    }
    return result;
}
export function rollbackSynthetic(file: string) {
    pathCheck(file);
    ensurePrivateFile(file);
    const db = new DatabaseSync(file, { timeout: 100 });
    try {
        db.exec('PRAGMA foreign_keys=ON; BEGIN IMMEDIATE');
        try {
            const marker = db.prepare('SELECT * FROM synthetic_migration').get() as {
                provenance: string;
                status: string;
                digest: string;
            };
            if (marker?.provenance !== 'W06_SYNTHETIC_ONLY' || marker.digest !== digest(db))
                throw new Error('Refuse rollback: fixture ownership or pristine checksum differs');
            if (db.prepare("SELECT 1 FROM content WHERE owner NOT GLOB 'u_fixture_*' LIMIT 1").get())
                throw new Error('Refuse non-synthetic records');
            for (const t of tables.filter(t => t !== 'content'))
                db.exec(`DELETE FROM ${t}`);
            db.exec('DELETE FROM content');
            db.prepare("UPDATE synthetic_migration SET status='ROLLED_BACK',digest=?").run(digest(db));
            db.exec('COMMIT');
        }
        catch (e) {
            db.exec('ROLLBACK');
            throw e;
        }
        return { threads: 0, comments: 0, votes: 0 };
    }
    finally {
        db.close();
    }
}
