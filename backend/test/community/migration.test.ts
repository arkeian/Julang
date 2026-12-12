import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync, mkdtempSync, rmSync } from 'node:fs';
import { resolve, join } from 'node:path';
import { DatabaseSync } from 'node:sqlite';
import { dryRunSynthetic, applySynthetic, rollbackSynthetic } from '../../src/community/migration';
const fixture = JSON.parse(readFileSync(resolve(__dirname, '../../../../fixtures/community/legacy-synthetic.json'), 'utf8'));
const adapters = { placeAllowed: (id: string) => id === 'indomaret_synthetic', mediaAllowed: () => false };
test('synthetic legacy counts, votes, tags, replies, bookmarks and reversible durable import', () => {
    const dry = dryRunSynthetic(fixture, adapters);
    assert.deepEqual(dry.before, { threads: 0, comments: 0, votes: 0 });
    assert.deepEqual(dry.after, { threads: 3, comments: 2, votes: 2 });
    assert.deepEqual(dry.after, dry.expected);
    assert.equal(dry.legacyCredentialsImported, 0);
    const dir = mkdtempSync('/tmp/w06-community-'), file = join(dir, 'synthetic.sqlite');
    try {
        const applied = applySynthetic(file, fixture, adapters);
        const db = new DatabaseSync(file);
        assert.equal((db.prepare('SELECT count(*) n FROM saves').get() as {
            n: number;
        }).n, 1);
        assert.equal((db.prepare("SELECT count(*) n FROM content WHERE approval='PENDING'").get() as {
            n: number;
        }).n, 1);
        assert.equal((db.prepare('SELECT place FROM tags').get() as {
            place: string;
        }).place, 'indomaret_synthetic');
        assert.equal((db.prepare('SELECT parent FROM content WHERE id=?').get(applied.map.legacy_5) as {
            parent: string;
        }).parent, applied.map.legacy_4);
        db.close();
        assert.deepEqual(rollbackSynthetic(file), dry.before);
        assert.deepEqual(rollbackSynthetic(file), dry.before);
    }
    finally {
        rmSync(dir, { recursive: true });
    }
});
test('migration rejects real provenance, unsafe content, cross-root ancestry and overwrite; rollback refuses changes', () => {
    assert.throws(() => dryRunSynthetic({ ...fixture, provenance: 'PRIVATE_EXPORT' }, adapters));
    const bad = structuredClone(fixture);
    bad.comments[0].content = '<script>bad</script>';
    assert.throws(() => dryRunSynthetic(bad, adapters));
    const cross = structuredClone(fixture);
    cross.comments[1].threadId = 'legacy_2';
    assert.throws(() => dryRunSynthetic(cross, adapters));
    const dir = mkdtempSync('/tmp/w06-community-'), file = join(dir, 'synthetic.sqlite');
    try {
        applySynthetic(file, fixture, adapters);
        assert.throws(() => applySynthetic(file, fixture, adapters), /exist/);
        const db = new DatabaseSync(file);
        db.exec("UPDATE content SET body='Changed after migration' WHERE root IS NULL");
        db.close();
        assert.throws(() => rollbackSynthetic(file), /checksum/);
    }
    finally {
        rmSync(dir, { recursive: true });
    }
});

test('rollback refuses later media, hidden records, and mention changes', () => {
    for (const change of ['media', 'hide', 'mention']) {
        const dir = mkdtempSync('/tmp/w06-community-'), file = join(dir, 'synthetic.sqlite');
        try {
            const applied = applySynthetic(file, fixture, adapters);
            const db = new DatabaseSync(file);
            try {
                if (change === 'media') db.prepare('INSERT INTO community_media VALUES(?,?,?,?,?)').run('m_fixture', 'u_fixture_alice', 'image/png', Buffer.from('fixture'), Date.now());
                if (change === 'hide') db.prepare('INSERT INTO community_hides VALUES(?,?)').run(applied.map.legacy_1, 'u_fixture_alice');
                if (change === 'mention') db.prepare('INSERT INTO community_mentions VALUES(?,?)').run(applied.map.legacy_1, 'fixture_alice');
            } finally { db.close(); }
            assert.throws(() => rollbackSynthetic(file), /checksum/, change);
        } finally { rmSync(dir, { recursive: true }); }
    }
});
