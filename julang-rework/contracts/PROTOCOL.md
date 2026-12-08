# Multi-agent contract and integration protocol

## Contract baseline (proposals W00 must turn into runnable interfaces)
- Android feature root proposal: `app/src/main/java/com/example/julang/rework/<feature>/`. W00 creates a minimal shell and integration points; W09 owns final common wiring. Prefer keeping the existing namespace until public application ID approved.
- Android resource convention: each feature uses `rw_<feature>_` filename/ID prefix. For values resources, use a feature-specific file (`values/rw_<feature>_*.xml` and qualifiers). Shared design tokens/components are `rw_design_`; consume rather than duplicate. Shared legacy resources are not free-for-all.
- Tests live under the matching package in `src/test` / `src/androidTest`, test fixtures under `fixtures/<feature>/`; assets under `app/src/main/assets/rework/<feature>/` or `assets/<feature>/` source. Each package handoff in `docs/julang/packages/Wxx/`.
- Backend root proposal `backend/` with `src/core/`, `src/auth/`, `src/places/`, `src/community/`, `src/ai/`, `src/assets/` as justified; W03 owns common app/auth/database/build setup. W05 and W06 add domain code in separate paths; W07/W08 optional server adapters under owned paths. Register routers through a frozen extension point or coordinator wiring request, not concurrent edits to server entrypoint.
- W00 establishes minimal data interfaces, stable ID format, mock fixtures, schema and contract tests in `contracts/runtime/` (or approved source equivalent). This kit's contract files are planning artifacts, not actual implemented API.
- W00 must design integration seams that make feature code compile without another worker's unmerged files. For Gradle dependencies and manifest declarations use an explicit integration request, applied serially by coordinator with verification. Do not copy a dependency into several workers' build files.

## Proposed semantic contracts
| Contract | Mandatory semantics |
|---|---|
| PlaceRef | opaque stable internal ID, source namespace/provider ID mapping, lat/lon optional with valid range, display name, category, provenance, updated/verified timestamp, timezone when known; missing explicit |
| AccountRef | opaque internal user ID, scoped role and session context, no raw token in UI model, guest state explicit |
| ThreadRef | opaque ID, public/authorized visibility, author display, timestamps, place references, moderation/deletion state, cursor pagination |
| ReviewRef | ID, place/account scope, rating + review, verified timestamp, count/aggregation separate from individual value, moderation state |
| MediaRef | ID, content type, size, checksum where appropriate, safe URI, owner, access visibility, alt description, moderation status |
| RouteRef | profile actually supported, geometry, maneuver list, distance/ETA units, source time, uncertainty, error/fallback state |
| WeatherSnapshot | source, area/coordinates, observed/forecast distinction, timestamp/timezone, units, staleness and warning source |
| AssetRef | place ID, scene/model type, version, URL or local path, length, SHA-256, license, supported capabilities, updated timestamp |
| SourceRef | type, ID, authorized snippet, timestamp, canonical link, retrieval provenance, visibility, deleted/blocked filtering |
| AppResult | typed success/empty/loading/stale/offline/permission/unauthorized/error/canceled states; user-facing recovery separate from debug detail |
| MascotEvent | semantic event (idle/welcome/think/speak/success/error/offline/etc.), priority, reduced-motion and interrupt policy; never carries secrets |
| Preferences | typed keys, system default vs explicit override, device/account scope, migration and observable setting effect |

All opaque IDs validated at trust boundaries; use explicit missing values and timestamps; never expose internal authorization decisions or private data via public links. W00 selects exact names and types after baseline probe. Contract changes versioned and tested against old/new fixtures. No unilateral schema changes by consumers. Define pagination, error codes, authorization, retry and idempotency semantics. Build integration examples with synthetic data; no live credentials.

## Ownership, handoff and merge
- `packages.json` is enforced by `tools/manage.py` using glob patterns. W00/W09 broad scope is intentional for foundation/integration; all other packages have bounded paths. Amend only serially and record reason. Do not edit the kit itself except W00/W09 as explicitly scoped. A file outside scope is a blocker, not permission to bypass.
- Each package creates `docs/julang/packages/Wxx/HANDOFF.md` (use template), an actual test evidence index, requirement links, screenshot/asset preview paths and requested shared changes. Large/sensitive artifacts stay local; provide sanitized reproducible evidence paths and checksums. Test logs are in Git-private state and not automatically committed.
- Worker never commits or merges; coordinator seals worktree after path check and smoke tests. Review exact SHA read-only. Reopen invalidates previous approval. A merge conflict or failed smoke gate remains uncommitted and visible. Coordinator resolves and re-runs all impacted checks; if conflict repair changes reviewed code, obtain a new independent review before committing.
- `manage.py` automates dependency/order/scope checks, not semantic correctness. Git ignores, scope patterns and review text are not a security boundary. Keep third-party code sandboxed and avoid credentials in working tree.
- Do not auto-accept missing tests. Package-specific test evidence is mandatory in handoff even if smoke tests pass. W09 strict runner and manual gates require devices/scanners/backend tests and real evidence. No automatic release.

## Integration requests
Use `templates/INTEGRATION_REQUEST.md`: exact shared path/change, rationale, consumers, compatibility, test and rollback. Coordinator reviews and applies a serial patch on integration branch when needed. Worker syncs via coordinator; preserve its uncommitted changes with safe, explicit steps and re-review exact resulting commit. A manifest edit is not a substitute for architecture review.
