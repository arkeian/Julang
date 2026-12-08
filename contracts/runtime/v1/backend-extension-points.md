# Backend Extension Points (`contracts/runtime/v1`)

W03 owns `backend/src/core/`, `backend/src/auth/`, `backend/src/config/`, `backend/src/app.*`, `backend/src/server.*`, `backend/package*.json`, `backend/tsconfig*.json`.
W05 (`backend/src/places/`), W06 (`backend/src/community/`), W07 (`backend/src/ai/`), and W08 (`backend/src/assets/`) implement isolated modules and register routers through a frozen extension interface implemented by W03:

```ts
export interface JulangModuleRegistrar {
  mountPrefix: "/api/v1/places" | "/api/v1/community" | "/api/v1/ai" | "/api/v1/assets";
  register(app: ExpressRouterRegistry): void;
}
```

## Mandatory Semantics (`[A009]`, `[SV004]`, `[SEC011]`–`[SEC014]`)
1. **Error Envelope**: All HTTP endpoints return `api-envelope.schema.json` (`ok`, `contractVersion: "v1"`, `data`, `error`, `meta`).
2. **Fail-Closed Auth & Config**: Startup aborts if `JWT_SECRET` (min 32 bytes) or required identity config is missing. No empty-string fallback.
3. **Pagination**: Cursor-based (`cursor`, `limit <= 50`) on list endpoints (`places`, `threads`, `comments`, `reviews`).
4. **Idempotency**: Write endpoints (`POST /threads`, `POST /reviews`, `POST /media`) accept `Idempotency-Key` header.
5. **Retry & Rate Limiting**: Public/auth endpoints enforce per-IP & per-account rate limits; retryable `503`/`429` include `Retry-After`.
6. **Wiring Protocol**: W05–W08 never edit `backend/src/app.*` directly; they submit `INTEGRATION_REQUEST.md` to mount their module registrar.
