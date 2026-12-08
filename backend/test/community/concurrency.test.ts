import { test } from 'node:test';
import assert from 'node:assert/strict';
import { Worker } from 'node:worker_threads';
import { mkdtempSync, rmSync } from 'node:fs';
import { join } from 'node:path';
import { CommunityStore } from '../../src/community/store';
test('independent SQLite connections concurrently replace per-account votes without duplicates', { timeout: 15000 }, async () => {
    const dir = mkdtempSync('/tmp/w06-vote-workers-'), file = join(dir, 'test.sqlite');
    const store = new CommunityStore(file);
    const actor = { userId: 'u_fixture_alice', role: 'MEMBER' as const };
    store.acknowledge(actor, 'community-v1');
    const t = store.create(actor, 'op_thread', { title: 'Test sintetik', body: 'Uji transaksi', kind: 'QUESTION', community: 'topic_test', visibility: 'PUBLIC', placeIds: [] });
    const workers: Worker[] = [];
    try {
        const ready: Promise<unknown>[] = [];
        for (let n = 0; n < 4; n++) {
            const w = new Worker(`const {parentPort,workerData}=require('node:worker_threads');const {CommunityStore}=require(workerData.module);const s=new CommunityStore(workerData.file);parentPort.postMessage('ready');parentPort.once('message',()=>{try{for(let i=0;i<5;i++)s.setVote({userId:'u_fixture_alice',role:'MEMBER'},'op_worker_'+workerData.n+'_'+i,workerData.id,(i+workerData.n)%2?1:-1);s.close();parentPort.postMessage('done');}catch(e){parentPort.postMessage({error:e.message});s.close();}});`, { eval: true, workerData: { module: require.resolve('../../src/community/store'), file, id: t.id, n } });
            workers.push(w);
            ready.push(new Promise((resolve, reject) => { w.once('error', reject); w.once('message', resolve); }));
        }
        await Promise.all(ready);
        const done = workers.map(w => new Promise((resolve, reject) => { w.once('error', reject); w.once('message', m => m === 'done' ? resolve(m) : reject(new Error(JSON.stringify(m)))); }));
        workers.forEach(w => w.postMessage('go'));
        await Promise.all(done);
        assert.equal(store.counts().votes, 1);
        assert.equal(Math.abs(store.get(actor, t.id).score), 1);
    }
    finally {
        await Promise.all(workers.map(w => w.terminate()));
        store.close();
        rmSync(dir, { recursive: true });
    }
});
