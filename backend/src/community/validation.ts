import { z } from 'zod';
import { AppError } from '../core/errors';
export const id = z.string().regex(/^[a-z][a-z0-9_-]{1,63}$/);
// Plain text only. Structured place/media references replace executable markup and raw links.
export const text = (max: number) => z.string().trim().min(1).max(max).refine(s => !/[<>\u0000-\u0008\u000b-\u001f\u007f\u202a-\u202e\u2066-\u2069]/u.test(s)
    && !/(?:(?:[a-z][a-z0-9+.-]*:\/\/|(?:https?|javascript|data|vbscript|file|content|intent|tel|mailto|blob|asset|julang)\s*:)|www\.|&#|&lt;|&gt;)/iu.test(s), 'Teks atau tautan tidak aman');
export const communityId = id.refine(s => /^(region|city|place|topic)_[a-z0-9_-]+$/.test(s));
export const places = z.array(id).max(3).refine(x => new Set(x).size === x.length);
export const createSchema = z.object({ title: text(160), body: text(4000),
    kind: z.enum(['DISCUSSION', 'QUESTION', 'RECOMMENDATION', 'BROADCAST']),
    community: communityId, visibility: z.enum(['PUBLIC', 'AUTHENTICATED', 'PRIVATE']), placeIds: places,
    mediaIds: z.array(id).max(3).default([]) }).strict();
export const replySchema = z.object({ body: text(4000), parentId: id.nullable(), placeIds: places, mediaIds: z.array(id).max(3).default([]) }).strict();
export const editSchema = z.object({ revision: z.number().int().positive(), title: text(160).optional(), body: text(4000), placeIds: places.optional() }).strict();
export const querySchema = z.object({ q: z.string().trim().max(100).default(''), community: communityId.optional(), placeId: id.optional(),
    kind: z.enum(['DISCUSSION', 'QUESTION', 'RECOMMENDATION', 'BROADCAST']).optional(), saved: z.boolean().default(false),
    limit: z.number().int().min(1).max(20).default(20), cursor: z.string().regex(/^[0-9]{1,16}$/).optional(),
    order: z.enum(['NEWEST', 'OLDEST', 'BEST', 'HOT', 'CONTROVERSIAL']).default('NEWEST') }).strict();
export function parse<S extends z.ZodTypeAny>(schema: S, value: unknown): z.output<S> {
    const result = schema.safeParse(value);
    if (!result.success)
        throw new AppError(400, 'VALIDATION_ERROR', 'Input tidak valid');
    return result.data;
}
export function missing(): never { throw new AppError(404, 'NOT_FOUND', 'Diskusi tidak ditemukan atau tidak tersedia'); }
export function forbidden(): never { throw new AppError(403, 'FORBIDDEN', 'Anda tidak memiliki izin'); }
export function conflict(): never { throw new AppError(409, 'CONFLICT', 'Versi berubah. Muat ulang sebelum mencoba lagi'); }
