# ADR-004: Modular Monolith Backend Extension Points (`backend/`)

- **Status**: Accepted (W00, implemented by W03–W08)
- **Requirements**: `[SV001]`–`[SV008]`, `[A009]`, `contracts/PROTOCOL.md`

## Context
The `its-now-main` backend is a small Express 5 + TypeScript + Mongoose service with flat routes, fail-open JWT secret handling, and unsafe `data:` URI image echoing. Multiple Julang packages (W03 core/auth, W05 places/reviews, W06 community, W07 AI, W08 assets) own disjoint subtrees under `backend/src/`.

## Decision
1. **Modular Monolith**: Keep a single Express/TypeScript backend process for the pilot (`[SV002]`) with isolated domain modules under `backend/src/{core,auth,config,places,community,ai,assets}/`.
2. **Router Extension Seam**: W03 implements `backend/src/app.ts` to mount routers via a deterministic module registry (`registerDomainRouters`), reading config/secrets fail-closed (`[SEC013]`), enforcing standard `ApiEnvelope` (`{ ok, data, error: { code, message, requestId }, meta }`) and `/v1` versioned paths (`/api/v1/{auth,users,places,reviews,community,media,ai,assets}`).
3. **Serialized Wiring**: W05–W08 implement routers/services inside their owned `backend/src/<domain>/` paths and submit `INTEGRATION_REQUEST.md` for coordinator wiring into `backend/src/app.ts`, avoiding concurrent entrypoint edits.
4. **Database Evaluation**: W03 evaluates retaining Mongoose vs SQLite/Postgres with migration dry-run before locking schema persistence (`[SV006]`).

## Rejected Alternatives
- **Microservices per feature**: Rejected as speculative overengineering (`[M017]`, `[SV002]`).

## Reopen Conditions
- W03 database/deployment ADR selects a specific persistence engine or Fedora Podman topology requiring shared `infra/` changes.
