import express, { Router, type Response, type NextFunction } from 'express';
import { z } from 'zod';
import { createRequireAuth, type AuthenticatedRequest } from '../auth/middleware';
import { InMemoryAuthStore, type AuthStore } from '../auth/store';
import type { AppConfig } from '../config/env';
import type { JulangModuleRegistrar } from '../core/extensionPoints';
import { okEnvelope } from '../core/envelope';
import { AppError } from '../core/errors';
import { createRateLimitMiddleware } from '../core/rateLimit';
import { CommunityStore } from './store';
import { createCommunityRetrieval } from './retrieval';
import { parse, id } from './validation';
export interface CommunityDependencies {
    config: AppConfig;
    authStore: AuthStore;
    store: CommunityStore;
    productionApproved?: boolean;
}
export function createCommunityModule(d: CommunityDependencies): JulangModuleRegistrar {
    if (d.config.nodeEnv === 'production' && (!d.productionApproved || !d.store.durable || d.authStore instanceof InMemoryAuthStore))
        throw new Error('Community production gate: durable auth, durable domain, approved policy and deletion wiring required');
    return { mountPrefix: '/api/v1/community', register(registry) { registry.mount('/api/v1/community', createCommunityRouter(d)); } };
}
function createCommunityRouter(d: CommunityDependencies) {
    const r = Router();
    const retrieval = createCommunityRetrieval(d.store, d.authStore);
    r.use(createRequireAuth(d.config, d.authStore));
    r.use(createRateLimitMiddleware({ windowMs: 60000, maxRequests: 120, keyExtractor: req => (req as AuthenticatedRequest).auth?.userId || null }));
    r.use((req, res, next) => {
        res.setHeader('Cache-Control', 'no-store');
        const length = Number(req.header('Content-Length') || 0);
        if (length > 8192 || Buffer.byteLength(JSON.stringify(req.body || {})) > 8192)
            return next(new AppError(413, 'VALIDATION_ERROR', 'Payload komunitas terlalu besar'));
        next();
    });
    r.use(express.json({ limit: '8kb' }));
    async function project(value: unknown, viewer: AuthenticatedRequest['auth']): Promise<unknown> {
        if (!value || typeof value !== 'object') return value;
        const dto = value as Record<string, unknown>;
        if (typeof dto.authorUserId === 'string' && typeof dto.threadId === 'string') {
            const author = await d.authStore.findActiveUserById(dto.authorUserId);
            const root = dto.id === dto.threadId ? dto : d.store.get(viewer!, dto.threadId);
            if (!author || !await d.authStore.findActiveUserById(root.authorUserId as string)) return null;
            return {...dto, authorDisplayName: author.displayName};
        }
        if (Array.isArray(dto.items)) {
            const items = [];
            for (const item of dto.items) {
                const mapped = await project(item, viewer);
                if (mapped !== null) items.push(mapped);
            }
            return {...dto, items};
        }
        if (typeof dto.target === 'string') {
            const author=await d.authStore.findActiveUserById(dto.target);
            return {...dto, displayName:author?.displayName || null};
        }
        return value;
    }
    const handle = (fn: (req: AuthenticatedRequest) => unknown) => (req: AuthenticatedRequest, res: Response, next: NextFunction) => {
        try {
            Promise.resolve(fn(req)).then(value => project(value,req.auth)).then(value => {
                if(value===null) throw new AppError(404,'NOT_FOUND','Diskusi tidak tersedia');
                res.json(okEnvelope(value));
            }).catch(next);
        }
        catch (e) {
            next(e);
        }
    };
    const who = (req: AuthenticatedRequest) => req.auth!;
    const target = (req: AuthenticatedRequest) => parse(id, req.params.id);
    const op = (req: AuthenticatedRequest) => parse(id, req.header('Idempotency-Key'));
    const query = (req: AuthenticatedRequest) => {
        const q = { ...req.query } as Record<string, unknown>;
        if (q.limit !== undefined) {
            if (typeof q.limit !== 'string' || !/^\d+$/.test(q.limit))
                throw new AppError(400, 'VALIDATION_ERROR', 'Batas tidak valid');
            q.limit = Number(q.limit);
        }
        if (q.saved !== undefined) {
            if (q.saved !== 'true' && q.saved !== 'false')
                throw new AppError(400, 'VALIDATION_ERROR', 'Filter tidak valid');
            q.saved = q.saved === 'true';
        }
        return q;
    };
    r.get('/policy', handle(() => ({ version: 'community-v1', text: 'Hormati sesama. Bagikan pengalaman dengan jujur. Jangan kirim data pribadi, spam, ancaman, atau konten ilegal. Tandai tempat melalui direktori. Laporkan pelanggaran; suara turun tidak menghapus diskusi. Keputusan moderasi dapat diajukan banding.' })));
    r.post('/policy', handle(req => { const b = parse(z.object({ version: z.literal('community-v1') }).strict(), req.body); d.store.acknowledge(who(req), b.version); return { accepted: true }; }));
    r.get('/threads', handle(req => d.store.list(who(req), query(req))));
    r.post('/threads', handle(req => d.store.create(who(req), op(req), req.body)));
    r.get('/content/:id', handle(req => d.store.get(who(req), target(req))));
    r.patch('/content/:id', handle(req => d.store.edit(who(req), op(req), target(req), req.body)));
    // Android's platform HttpURLConnection documents PUT; keep PATCH for compatible callers.
    r.put('/content/:id', handle(req => d.store.edit(who(req), op(req), target(req), req.body)));
    r.delete('/content/:id', handle(req => { const b = parse(z.object({ revision: z.number().int().positive() }).strict(), req.body); return d.store.remove(who(req), op(req), target(req), b.revision); }));
    r.get('/threads/:id/comments', handle(req => d.store.comments(who(req), target(req), query(req))));
    r.post('/threads/:id/comments', handle(req => d.store.reply(who(req), op(req), target(req), req.body)));
    r.put('/content/:id/vote', handle(req => { const b = parse(z.object({ value: z.number().int().min(-1).max(1) }).strict(), req.body); return d.store.setVote(who(req), op(req), target(req), b.value); }));
    r.put('/content/:id/saved', handle(req => { const b = parse(z.object({ saved: z.boolean() }).strict(), req.body); return d.store.setSaved(who(req), op(req), target(req), b.saved); }));
    r.put('/accounts/:id/block', handle(req => { const b = parse(z.object({ blocked: z.boolean() }).strict(), req.body); return d.store.setBlocked(who(req), op(req), target(req), b.blocked); }));
    r.post('/content/:id/reports', handle(req => { const b = parse(z.object({ reason: z.string(), note: z.string() }).strict(), req.body); return d.store.report(who(req), op(req), target(req), b.reason, b.note); }));
    r.get('/mine', handle(req => d.store.owned(who(req), query(req))));
    r.get('/blocks', handle(req => d.store.blocked(who(req), req.query)));
    r.get('/moderation', handle(req => d.store.queue(who(req), query(req))));
    r.post('/content/:id/moderation', handle(req => { const b = parse(z.object({ action: z.string(), reason: z.string() }).strict(), req.body); return d.store.moderate(who(req), op(req), target(req), b.action, b.reason); }));
    r.get('/content/:id/status', handle(req => d.store.status(who(req), target(req))));
    r.post('/content/:id/appeals', handle(req => { const b = parse(z.object({ note: z.string() }).strict(), req.body); return d.store.appeal(who(req), op(req), target(req), b.note); }));
    r.get('/sources', handle(req => retrieval.query(who(req), query(req))));
    r.get('/threads/:id/sources', handle(req => retrieval.comments(who(req), target(req), query(req))));
    return r;
}
