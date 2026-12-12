import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { resolve } from 'node:path';
import { CommunityStore } from '../../src/community/store';
test('all 32 catalog IDs retain the original 16 and pass through lookup, tags and retrieval', () => {
    // Read the single existing catalog; this test does not create another catalog.
    const rows = JSON.parse(readFileSync(resolve(__dirname, '../../../../app/src/main/assets/culture_places.json'), 'utf8')) as {
        id: string;
    }[];
    const canonical = new Set(rows.map(p => p.id));
    assert.equal(rows.length, 32);
    assert.equal(canonical.size, 32);
    assert.deepEqual(rows.slice(0, 16).map(p => p.id), [
        'borobudur', 'prambanan', 'keraton_yogyakarta', 'gunung_padang',
        'kampung_naga', 'tana_toraja', 'danau_toba', 'rumah_gadang',
        'tirta_empul', 'wae_rebo', 'banda_neira', 'muaro_jambi',
        'istiqlal', 'kota_lama_surabaya', 'ampel', 'trowulan'
    ]);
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
