import { SqliteAuthStore } from "../../src/auth/sqliteStore";
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { randomBytes } from 'node:crypto';
import { CommunityStore } from '../../src/community/store';
import { createCommunityRetrieval } from '../../src/community/retrieval';
import { createCommunityRouter } from '../../src/community/routes';
import { loadConfig } from '../../src/config/env';
import type { AuthenticatedContext } from '../../src/auth/middleware';
test('W07 rechecks active accounts and revocation, filters authors even before deletion participant runs', async () => {
    const auth = new SqliteAuthStore(":memory:");
    const users = [];
    for (const name of ['alice', 'bob'])
        users.push(await auth.createUser({ username: name, email: name + '@example.invalid', displayName: name, role: 'MEMBER', badge: null, avatarUrl: null, bio: '', interests: [], language: 'id', privacy: { profileVisibility: 'PUBLIC', remoteAiConsent: false }, authProvider: 'PASSWORD', googleSub: null, passwordHash: null }));
    const [a, b] = users.map(u => ({ userId: u.userId, role: u.role }));
    const viewer: AuthenticatedContext = { ...b, sessionId: 'sess_viewer', jti: 'synthetic_jti' };
    const store = new CommunityStore(':memory:');
    store.acknowledge(a, 'community-v1');
    store.acknowledge(b, 'community-v1');
    const retrieval = createCommunityRetrieval(store, auth);
    try {
        const t = store.create(a, 'op_thread', { title: 'Sumber uji', body: 'Teks sumber sintetis', kind: 'QUESTION', community: 'topic_test', visibility: 'PUBLIC', placeIds: [] });
        const c = store.reply(b, 'op_reply', t.id, { body: 'Jawaban sintetis', parentId: null, placeIds: [] });
        const page = await retrieval.query(viewer, { q: 'Sumber' });
        assert.equal(page.items[0].sourceId, t.id);
        assert.equal(page.items[0].untrusted, true);
        assert.ok(page.items[0].snippet.length <= 400);
        assert.equal((await retrieval.comments(viewer, t.id, {})).items[0].sourceId, c.id);
        store.setBlocked(b, 'op_block', a.userId, true);
        assert.equal((await retrieval.query(viewer, {})).items.length, 0);
        store.setBlocked(b, 'op_unblock', a.userId, false);
        await auth.deleteUser(a.userId);
        assert.equal((await retrieval.query(viewer, {})).items.length, 0);
        assert.equal((await retrieval.comments(viewer, t.id, {})).items.length, 0);
        await auth.revokeJti(viewer.jti);
        await assert.rejects(() => retrieval.query(viewer, {}), /Sesi/);
    }
    finally {
        store.close();
    }
});
test('production registrar refuses unapproved policy or ephemeral identity/domain', () => {
    const config = loadConfig({ PORT: '0', NODE_ENV: 'production', JWT_SECRET: randomBytes(48).toString('base64'), JWT_ISSUER: 'https://synthetic.test', JWT_AUDIENCE: 'w06-test', CORS_ALLOWED_ORIGINS: 'https://synthetic.test' });
    const store = new CommunityStore(':memory:');
    try {
        assert.throws(() => createCommunityRouter({ config, authStore: new SqliteAuthStore(":memory:"), store, productionApproved: true }), /production gate/);
    }
    finally {
        store.close();
    }
});
