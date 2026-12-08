# ADR-W03 — Backend Architecture, Persistence Evaluation & Identity Lifecycle

- **Status**: Accepted (W03, 2026-12-08)
- **Owner**: W03
- **Related Requirements**: `[U001]`–`[U022]`, `[SV001]`–`[SV020]`, `[B012]`–`[B016]`, `[SEC007]`–`[SEC018]`

## 1. Context & ITS Now Backend Audit (`[B012]`–`[B016]`)
Direct inspection of `/home/fedora/Cofiles/Julang Rework Project/its-now-main/backend/` established:
1. **Stack**: Express `5.1.0`, TypeScript `5.9.3`, Mongoose `8.20.0`, native `bcrypt` `6.0.0`, `jsonwebtoken` `9.0.2`, `cors` `2.8.5`, `sanitize-html` `2.17.0`. `package.json` contains **zero** test scripts (`[Q011]`).
2. **Critical Security Defects (NOT carried forward)**:
   - `src/configs/jwt.ts` and `src/middlewares/authMiddleware.ts` use `process.env.JWT_SECRET || ""` (fail-open empty HMAC secret, `[B015]`, `[SEC013]`).
   - `src/routes/uploadRoutes.ts` exposes unauthenticated `POST /api/upload` echoing raw `data:` URIs (`[B016]`).
   - `src/controllers/userController.ts` returns unprojected Mongoose documents from `findByIdAndUpdate(..., { new: true })` (leaking password hashes) and allows arbitrary users to overwrite `badge`.
   - `src/server.ts` enables unrestricted `cors()`, lacks `helmet` headers, lacks rate limiting, lacks request size/timeout bounds, and couples startup to MongoDB (`connectDB()`).

## 2. Options & Decisions
### A. Backend Runtime & Module Boundary (`[SV002]`, `[SV005]`)
- **Chosen**: Fresh minimal **Express 5 + TypeScript** modular monolith in `backend/` with strict `zod` validation, `helmet`, explicit `CORS_ALLOWED_ORIGINS` allowlist, `64kb` JSON limit, `node:crypto` `scrypt` + `timingSafeEqual` (eliminating native C++ `bcrypt` build friction on Fedora/containers), and `node --test` integration tests against compiled `dist/`.
- **Extension Seam**: Frozen `JulangModuleRegistrar` / `ExpressRouterRegistry` (`backend/src/core/extensionPoints.ts`) mounting `/api/v1/{places,community,ai,assets}` for W05–W08 without concurrent edits to `app.ts`.
- **Rejected**: Copying `its-now-main/backend` wholesale (carries Mongoose startup coupling, native `bcrypt`, flat routes, and unsafe defaults).

### B. Database & Persistence Evaluation (`[SV006]`, `[SV015]`)
- **Evaluated Options**:
  1. *MongoDB + Mongoose (legacy ITS Now)*: Requires external Mongo daemon and replica/backup management for a single-laptop student pilot.
  2. *PostgreSQL*: Strong relational integrity for multi-writer deployments, slightly heavier container footprint.
  3. *SQLite (WAL mode) behind typed `AuthStore` repository interface* (or PostgreSQL if multi-instance scaling occurs later): Zero-daemon, single-file atomic backup (`infra/fedora/backup-restore.sh`), ideal for a single Fedora host pilot (`[M017]`).
- **Decision**: Define `AuthStore` repository interface (`backend/src/auth/store.ts`) with `InMemoryAuthStore` for isolated zero-dependency local/CI testing now, and adopt **SQLite (WAL)** as the primary durable pilot target (reopenable to PostgreSQL without route changes because all persistence sits behind `AuthStore` and future W05/W06 store interfaces).

### C. Identity, Google Sign-In & Alternative Auth (`[U002]`, `[U003]`, `[U005]`–`[U008]`)
- **Google Sign-In**: Android Credential Manager + `googleid` Java-compatible flow (`GoogleSignInBridge.java` + `INTEGRATION_REQUEST.md`). Fails closed (`UnconfiguredGoogleSignInClient` / `UnconfiguredGoogleVerifier` HTTP `503`) until owner completes `DEC-05` OAuth setup. Never collects Google passwords and never fakes Google Sign-In in release.
- **Approved Alternative Sign-In & Recovery (`[U003]`)**: Email + `scrypt` password authentication (`/api/v1/auth/{register,login,recovery,recovery/confirm}`) paired with HS256 short-lived access JWTs (`jti` + `sid`) and SHA-256-hashed opaque refresh tokens with **rotation and replay family revocation**.
  - *Threat/Cost Analysis*: Free (zero third-party IdP billing); mitigates credential stuffing via per-IP/per-account sliding-window rate limits (`429` + `Retry-After`), constant-time dummy `scrypt` check on unknown emails, uniform `401`/`409`/`202` anti-enumeration responses, and full session-family revocation on refresh token reuse.

### D. Android Client Security & Storage (`[U009]`, `[U010]`, `[SEC007]`, `[SEC008]`, `[SEC010]`)
- `AndroidSecureTokenStore`: Encrypts tokens using Android Keystore (`AES/GCM/NoPadding`, 256-bit, `minSdk 24` compatible) in `rw_auth_secure_tokens` (backup exclusion requested in `INTEGRATION_REQUEST.md`), while keeping `AccountRef` token-free.
- `BackendEndpointConfig`: Rejects cleartext `http://` and `DEBUG_LOCAL` in release builds; restricts debug cleartext strictly to `10.0.2.2`, `127.0.0.1`, and `localhost`.
- `ReleaseSafetyGuard`: Rejects `DataProvenance.FIXTURE` and `FIXTURE_DEBUG` sessions in release builds.

## 3. Validation Probe Results
- `backend/` `npm run build && npm test`: **19/19 tests PASS** across `config.test.ts`, `coreMiddleware.test.ts`, and `authLifecycle.test.ts` on Node `v22.22.2`.
- `gitleaks dir --redact --no-banner` across W03 owned paths: **0 leaks found**.

## 4. Reopen Criteria
- Owner selects PostgreSQL over SQLite for multi-host deployment (`[SV006]`).
- Owner completes `DEC-05` Google OAuth Client IDs and requests live JWKS verification wiring in `backend/src/server.ts`.
- Owner finalizes `DEC-03` guest policy requiring mandatory sign-in for additional read surfaces.
