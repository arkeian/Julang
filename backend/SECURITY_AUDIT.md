# Backend security and logic audit — 2026-12-12

## Scope and method

Reviewed the actual Express/TypeScript backend, authentication stores, community access and retrieval, AI transport, image uploads, place storage, middleware, and existing tests. Rechecked the current uncommitted tree after backend simplification. Package evidence and earlier progress claims were treated as a checklist, not proof. Existing uncommitted source and synthetic corpus work were preserved. No commit, deployment, live identity verification, or external inference request was made.

Applied project Ponytail/Caveman baselines, `julang-security-gates`, and `julang-backend-contracts`. Used repository-native functional QA and gstack's manual guidance; the gstack runtime, browser, hooks, and external review were not run. The relevant controls are SEC011–018, SEC024, SEC028–029, F006/F014–018, AI016–018, and Q009–012.

## Remediated findings

| Boundary | Confirmed defect | Change and regression evidence |
| --- | --- | --- |
| Remote AI consent | Configured providers were called when `remoteRequested` was absent or false. The consent guard covered only explicitly requested remote mode. | Require both request flags before either remote provider runs. Exercise omitted/false/true combinations using a fetch stub; no external service is contacted. |
| AI transport | Configured provider URLs could send credentials and private prompts over remote HTTP; redirects were followed. Sources and history were concatenated into instruction-like text. | Require HTTPS, allowing HTTP loopback only in development/test; reject URL credentials/query/fragment. Reject provider redirects. Serialize source/history/query as JSON data and explicitly classify source instructions as untrusted. Prompt wording alone is not proof against all model jailbreaks. |
| Community media access | Possession of any upload ID exposed bytes publicly, including unattached uploads and attachments in private, hidden, or deleted discussions. | Authorize each fetch using the current owner, visible active content references and root, or profile avatar visibility. Verify current source/root authors. Owner previews remain available. Use private/no-store caching. Test guest/owner/other account, private/authenticated/public records, blocks, moderation, deletion, and private avatars. |
| Media attachment ownership | The server adapter approved every existing media ID, allowing an account to attach another account's upload. | Enforce ownership in the shared store before adapter approval. A cross-account attachment attempt fails. |
| Media storage exhaustion | Upload size/rate limits did not bound accumulated stored bytes. | Apply configurable per-owner and aggregate blob quotas in the same `BEGIN IMMEDIATE` transaction as insertion. Deduplicate byte-identical owner/MIME uploads. Real independent-worker races cover owner/global limits and duplicate uploads; HTTP tests verify retryable storage errors and existing media access. |
| Catalog truthfulness | Every place catalog citation was labeled `VERIFIED_METADATA`, although the bundled catalog identifies its provenance as `PROVIDER_CACHED` with no verification timestamp. | Return `CATALOG_REFERENCE` and preserve source provenance. Keep `VERIFIED_METADATA` only for `VERIFIED_CATALOG` records with a valid, nonfuture verification timestamp. Tests cover existing cached records, cached records with a date, verified records, and missing/future dates. Prompts and fallback text no longer imply all catalog/community records are verified. |
| Upload validation | PNG/JPEG uploads were accepted using only 8/3 magic bytes, without decoding JPEGs or stripping their metadata. | Keep PNG/JPEG support. Reuse the existing strict PNG sanitizer. Decode/re-encode JPEGs with bounded sharp; strip metadata and trailing content. Recheck active account and session after asynchronous decoding. Tests cover malformed/truncated images, MIME mismatch, EXIF removal, dimensions, overload, and the real HTTP upload path. |
| Password recovery | Resetting a password consumed only the submitted token; another previously issued token could reset it again. | Consume all outstanding tokens for that account atomically with password change and session revocation in the shared SQLite store, tested with in-memory and durable databases. A controlled two-token race produces one success; another account's recovery still works. |
| Durable private storage | New community SQLite files inherited permissive filesystem defaults, exposing private content/media to other local users. | Reuse auth's private-file guard through `core/privateFile.ts`. Create service-owned files with mode 0600, reject insecure existing files and symlinks, and validate existing durable places files before reading. Tests verify SQLite main/WAL/SHM permissions and rejection paths. |
| Response caching | Account/token endpoints had no default cache prohibition. | Set `Cache-Control: no-store` by default; explicitly public metadata routes may override it. Test private profile and authentication-error responses. |
| Idempotency replacement | The unused generic middleware was removed during simplification, leaving its tests on deleted APIs. | Migrate fixtures to direct routers and the shared SQLite auth store. Production community mutations keep SQLite receipts. Independent workers creating the same operation produce one record and one ID; replay survives reopening and a changed body fails with 409. Places replay and cursor tests remain. |
| Session issuance race | Login could finish against a password snapshot loaded before recovery or account deletion. | Persist the refresh token, family binding, and JTI in one SQLite transaction that rechecks the active account and expected password hash. Controlled login/recovery and stale-snapshot tests pass. |
| Optional authentication | Supplied invalid credentials could otherwise fall through to guest behavior. | Allow only an absent Authorization header to use guest access; supplied malformed, revoked, and deleted sessions fail. Storage errors retain their original classification. |
| JWT claims | Signed tokens needed explicit bounded IDs and coherent issuance/expiry claims. | Require integer `iat`/`exp`, nonempty bounded subject/family/JTI, supported role, positive lifetime, and no future issuance, alongside HS256/issuer/audience/expiry verification. |
| Account deletion retry | Deleting identity before domain cleanup could strand private content after cleanup failure. | Revoke existing sessions, complete domain erasure, then delete identity. A synthetic cleanup failure returns an error, preserves identity for a fresh login, and permits successful retry. |
| Migration parity and rollback | Synthetic migration rehearsal was removed without a replacement. Restored rollback checksum omitted media, hides, and mentions; it accepted later media changes. | Restore the fixture-only dry-run/apply/rollback source, CLI, and tests. Reproduce `Missing expected exception: media`, then cover all domain data tables, require private regular files, and validate/delete under one SQLite write transaction. Three migration tests pass, including media/hide/mention changes. |
| Dependency advisory | Runtime audit identified high-severity Zod advisory GHSA-mrhx-c7xc-m3w5 in 3.25.76; no patched Zod 3 release was available. | Pin Zod 4.6.7, migrate the terms-consent error option, and run all API tests. Test rejection of a 1,000-entry history within the JSON body cap. Runtime dependency audit now reports zero vulnerabilities. |

## Image implementation choice

A marker-only JPEG parser would not validate compressed pixel data. A custom decoder would duplicate mature codec work. Chose exact `sharp@0.35.6` and its reviewed lockfile rather than claiming structural checks are full decoding. Inspected npm metadata, package archive, loader, build script, and installed dependency scripts. Installed with lifecycle scripts disabled. Native packages have no install scripts in this resolved platform set.

JPEG processing limits are 2 MiB input/output, 2048 pixels per side (at most 4,194,304 pixels), one frame, strict warning rejection, four simultaneous transforms per process, and a three-second native processing timeout. PNG retains the existing 2 MiB, 2048-pixel-side, one-megapixel, static RGB/RGBA limits. Both formats are re-encoded without original metadata. HTTP decoding runs before the synchronous storage sink; trusted internal fixture code can call that sink directly.

Verified local runtime: Node 22.22.2, npm 10.9.7, sharp 0.35.6, libvips 8.18.8. Native installation remains platform-specific; another deployment host must run its own install and image tests. Sharp is Apache-2.0; the resolved libvips binary package is LGPL-3.0-or-later. Its bundled codec licenses require inclusion in the deployment inventory.

Primary references: [sharp constructor and pixel limits](https://sharp.pixelplumbing.com/api-constructor/), [metadata removal and processing timeout](https://sharp.pixelplumbing.com/api-output/), [sharp release](https://github.com/lovell/sharp/releases/tag/v0.35.6), [Zod advisory](https://github.com/advisories/GHSA-mrhx-c7xc-m3w5), and [Zod migration guide](https://zod.dev/v4/changelog).

## Media quota behavior

`COMMUNITY_MEDIA_MAX_OWNER_BYTES` defaults to 20 MiB (20,971,520 bytes), bounded from 1 byte to 1 GiB. `COMMUNITY_MEDIA_MAX_TOTAL_BYTES` defaults to 256 MiB (268,435,456 bytes), bounded from 1 byte to 16 GiB. The owner limit must not exceed the aggregate limit. Invalid settings fail configuration validation; direct store callers receive the same bounds. The server explicitly supplies these settings to the store.

Quotas count the lengths of all persisted media blobs, including avatars, draft/unattached uploads, and old records. These are logical blob-byte limits, not filesystem-size limits for SQLite metadata, WAL, or free pages. The existing table remains readable without rewriting rows; an additive owner/MIME index supports deduplication. Counting usage, checking limits, deduplicating, and inserting occur under one SQLite write transaction across independent connections. Quota failure rolls back without inserting a partial blob or modifying existing content.

Byte-identical uploads reuse an existing ID only for the same owner and MIME type, including when limits were lowered below current usage. Another owner receives a separate ID and spends their own quota. A full owner or aggregate quota returns HTTP 503, `UNAVAILABLE`, `retryable: true`, and `Retry-After: 60`, with an explicit storage message. Existing images remain readable above lowered limits. No automatic TTL deletion or cleanup was added; retention needs draft-aware cleanup semantics. Operator capacity changes or explicit account erasure can make room.

The new `CATALOG_REFERENCE` classification is additive; existing source fields and `VERIFIED_METADATA` remain available. Source DTOs also retain the actual catalog/community `provenance`. The coordinator's Android consumer supports the new classification. The legacy catalog loader still returns `PROVIDER_CACHED` and null verification dates; retrieval does not manufacture verification.

## Actual verification

Commands run on 2026-12-12 Asia/Jakarta from `backend/` unless stated otherwise. These results supersede earlier ephemeral logs, which were no longer available in this session.

| Check | Result |
| --- | --- |
| Initial `npm run build` | FAIL: stale tests imported deleted registrars, in-memory auth implementation, and generic helper modules; fixed fixture callers without production compatibility wrappers. |
| Final `npm run build` | PASS |
| Initial sandbox test attempt | FAIL: local HTTP binding returned `listen EPERM`; one real fixture failure also surfaced after SQLite adoption. |
| Final `npm test` with authorized isolated loopback fixtures | 86 passed, 0 failed, 0 skipped, 0 cancelled; 5 suites. |
| Moderator fixture correction | Create a stored moderator through the store's trusted test setup; mutating a returned user object no longer changes persisted authorization. |
| Migration regression before fix | 2 passed, 1 failed: `Missing expected exception: media`. |
| Migration regression after fix | 3 passed, 0 failed. |
| `node migrations/community/fixture-migration.cjs dry-run` | PASS: synthetic fixture; durable apply/rollback are also exercised by tests. |
| `npm audit --omit=dev --json` | 0 info/low/moderate/high/critical vulnerabilities. |
| `gitleaks version` | 8.30.1 |
| `gitleaks dir src --redact --no-banner --log-level warn --report-path /tmp/julang-backend-current-gitleaks.json` | Exit 0, empty finding list. |
| `npm sbom --sbom-format=cyclonedx --omit=dev` | Exit 0, generated local SBOM. |
| `git diff --check -- backend` from repository root | Exit 0. |

Local runtime rechecked: Node 22.22.2, npm 10.9.7, sharp 0.35.6, libvips 8.18.8. The final full test run took 3973 ms; elapsed time is host-specific.

Local ephemeral evidence: `/tmp/julang-backend-current-final-tests.log`, `/tmp/julang-backend-current-audit.json`, `/tmp/julang-backend-current-gitleaks.json`, `/tmp/julang-backend-current-sbom.cdx.json`, `/tmp/julang-backend-current-migration.json`, and `/tmp/julang-backend-migration-regression-{before,after}.log`. Permanent regressions are in `test/auth/{concurrency,sessionIntegrity,sqliteStore,authLifecycle}.test.ts`, `test/community/{concurrency,media_quota,migration}.test.ts`, `test/security/privacy.test.ts`, `test/places/api.test.ts`, and `test/core/{config,coreMiddleware}.test.ts`.

Generic array-pagination and in-memory idempotency tests were removed with their unused implementations. Actual places keyset/bounds tests, community cursor tests, and durable mutation replay tests remain. Router-composition tests now exercise the production `routers` option. No runtime security check or failing production behavior was suppressed.

## Limits and remaining gates

- No production or private database was migrated. Insecure pre-existing files now fail closed; operators must review and protect them, including sidecars, before startup. Existing stored media bytes were not rewritten.
- Generic in-memory idempotency and registrar wrappers were removed. Production community operations use durable SQLite transactions; this does not promise exactly-once side effects across external services.
- Media size/rate/concurrency and durable quota limits are enforced. Unreferenced-upload retention remains documented until cleanup can preserve drafts; quota exhaustion does not delete existing content. Filesystem capacity monitoring and deployment sizing are still necessary.
- Remote-provider tests use a stub. Live Google OAuth, mail recovery delivery, provider output quality/citation fidelity, and deployment TLS were not verified.
- Gitleaks covered backend source only. The npm audit covers reported package advisories, not an independent review of native codec code or a guarantee against unknown vulnerabilities. Semgrep, ZAP, and native-component vulnerability scans were not run here.
- Android changes and coordinator `verify.py` gates are owned by the coordinator. This report does not establish device integration, release readiness, or security certification.
