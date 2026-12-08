import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { resolve } from 'node:path';
import { CommunityStore } from '../../src/community/store';
test('all 16 existing canonical IDs pass unchanged through the injected lookup, tags and retrieval', () => {
    // Read the single existing catalog; this test does not create another catalog.
    const rows = JSON.parse(readFileSync(resolve(__dirname, '../../../../app/src/main/assets/culture_places.json'), 'utf8')) as {
        id: string;
    }[];
    const canonical = new Set(rows.map(p => p.id));
    assert.equal(rows.length, 16);
    assert.equal(canonical.size, 16);
    let now = Date.now();
    const s = new CommunityStore(':memory:', { placeAllowed: id => canonical.has(id), mediaAllowed: () => false }, () => now += 60001);
    const a = { userId: 'u_fixture_places', role: 'MEMBER' as const };
    s.acknowledge(a, 'community-v1');
    try {
        for (const p of rows) {
            const t = s.create(a, 'op_' + p.id, { title: 'Tag kanonis sintetis', body: 'Hanya uji identitas tempat, bukan ulasan.', kind: 'DISCUSSION', community: 'topic_test', visibility: 'PUBLIC', placeIds: [p.id] });
            assert.equal(s.retrieve(a, { placeId: p.id }).items[0].placeIds[0], p.id);
            assert.equal(s.get(a, t.id).placeIds[0], p.id);
        }
    }
    finally {
        s.close();
    }
});
