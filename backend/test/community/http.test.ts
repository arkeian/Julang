import { SqliteAuthStore } from "../../src/auth/sqliteStore";
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { randomBytes } from 'node:crypto';
import http from 'node:http';
import { createApp } from '../../src/app';
import { loadConfig } from '../../src/config/env';
import { signAccessToken } from '../../src/auth/jwt';
import { createStructuredLogger } from '../../src/core/logger';
import { CommunityStore } from '../../src/community/store';
import { createCommunityRouter } from '../../src/community/routes';
test('real localhost HTTP: W03 identities, community registrar, authz, bounds and deletion', async () => {
    const config = loadConfig({ PORT: '0', NODE_ENV: 'test', JWT_SECRET: randomBytes(48).toString('base64'), JWT_ISSUER: 'https://synthetic.test', JWT_AUDIENCE: 'w06-test', CORS_ALLOWED_ORIGINS: 'https://synthetic.test' });
    const authStore = new SqliteAuthStore(":memory:"), store = new CommunityStore(':memory:');
    const users = [];
    for (const name of ['alice', 'bob'])
        users.push(await authStore.createUser({ username: name, email: name + '@example.invalid', displayName: name, role: 'MEMBER', badge: null, avatarUrl: null, bio: '', interests: [], language: 'id', privacy: { profileVisibility: 'PUBLIC', remoteAiConsent: false }, authProvider: 'PASSWORD', googleSub: null, passwordHash: 'not-a-password-fixture' }));
    const tokens = users.map(u => signAccessToken(config, { userId: u.userId, role: u.role, sessionId: 'sess_' + u.username }).token);
    const { app } = createApp({ config, authStore, logger: createStructuredLogger(() => { }), routers: { "/api/v1/community": createCommunityRouter({ config, authStore, store }) } });
    const server = http.createServer(app);
    await new Promise<void>((resolve, reject) => { server.once('error', reject); server.listen(0, '127.0.0.1', resolve); });
    try {
        const base = `http://127.0.0.1:${(server.address() as {
            port: number;
        }).port}/api/v1/community`;
        const send = async (method: string, path: string, body?: unknown, account = 0, key = 'op_http') => {
            const response = await fetch(base + path, { method, headers: { 'Content-Type': 'application/json', Authorization: 'Bearer ' + (tokens[account] || 'invalid'), 'Idempotency-Key': key }, body: body === undefined ? undefined : JSON.stringify(body) });
            return { status: response.status, cache: response.headers.get('cache-control'), body: await response.json() as any };
        };
        assert.equal((await send('GET', '/threads', undefined, 9)).status, 401);
        for (let i = 0; i < 2; i++)
            assert.equal((await send('POST', '/policy', { version: 'community-v1' }, i)).status, 200);
        const create = { title: 'Pertanyaan sintetis', body: 'Tidak ada data pribadi', kind: 'QUESTION', community: 'region_test', visibility: 'PUBLIC', placeIds: [] };
        const t = await send('POST', '/threads', create);
        assert.equal(t.status, 200);
        assert.equal(t.cache, 'no-store');
        assert.equal((await send('POST', '/threads', create)).body.data.id, t.body.data.id);
        assert.equal((await send('PUT', '/content/' + t.body.data.id, { revision: 1, body: 'Diambil' }, 1, 'op_steal')).status, 403);
        assert.equal((await send('GET', '/threads?limit=999')).status, 400);
        assert.equal((await send('POST', '/threads', { ...create, body: 'x'.repeat(9000) }, 0, 'op_big')).status, 413);
        assert.equal((await send('POST', '/threads', { ...create, body: '<script>bad</script>' }, 0, 'op_html')).status, 400);
        assert.equal((await send('GET', '/sources?q=sintetis', undefined, 1)).body.data.items.length, 1);
        await authStore.deleteUser(users[0].userId);
        assert.equal((await send('GET','/threads',undefined,1)).body.data.items.length,0);
        assert.equal((await send('GET', '/threads')).status, 401);
        store.eraseAccount(users[0].userId);
        assert.equal((await send('GET', '/threads', undefined, 1)).body.data.items.length, 0);
    }
    finally {
        await new Promise<void>(resolve => server.close(() => resolve()));
        store.close();
    }
});
