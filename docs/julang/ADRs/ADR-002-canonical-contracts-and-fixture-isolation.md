# ADR-002: Canonical Contracts, Trust-Boundary Validation & Fixture Isolation

- **Status**: Accepted (W00)
- **Requirements**: `[A004]`–`[A016]`, `[A020]`, `[SEC009]`, `[SEC014]`, `[AI017]`, `[OPS026]`

## Context
Baseline Julang passes raw string IDs, couples `CulturePlace` directly to `SharedPreferences` / `BuildConfig.GEMINI_API_KEY`, mixes `Firebase` anonymous auth with local SQLite chat, and lacks typed error/staleness states or pre-retrieval authorization rules.

## Decision
1. **Canonical IDs (`ContractIds`)**: All `PlaceRef`, `AccountRef`, `ThreadRef`, `ReviewRef`, `MediaRef`, `AssetRef`, and `SourceRef` IDs must validate against `^[a-z][a-z0-9_-]{1,63}$` at construction/parsing boundaries.
2. **Explicit Missing & Stale Semantics**: Contracts never coerce missing ratings, timestamps, or weather into `0` or `"current"`. Optional coordinates use boxed `Double` (`null` if unknown); timestamps use nullable `Long` (`null` if unverified); `WeatherSnapshot.isStaleAt(now)` and `AppResult.State.STALE` surface freshness explicitly.
3. **Provenance & Release Guard**: Every domain object carries `DataProvenance`. `ReleaseSafetyGuard.assertReleaseAllowed(provenance, isReleaseBuild)` rejects `FIXTURE` data in release builds (`[P008]`, `[OPS026]`).
4. **Release Secret Guard (`app/build.gradle.kts`)**: `release` buildType overrides `BuildConfig.GEMINI_API_KEY` to `""` so local developer keys never leak into release APKs (`[B017]`, `[SEC009]`).
5. **Pre-Retrieval AI Authorization (`SourceRef.isRetrievableBy`)**: Deleted, blocked, or non-public records are filtered before entering AI retrieval context (`[AI017]`).

## Rejected Alternatives
- **Using raw `Map<String, Object>` or untyped `JSONObject` across packages**: Rejected because schema drift cannot be caught at compile time.

## Reopen Conditions
- Schema evolution requiring `v2` contract version (must maintain backward compatibility tests against `v1` fixtures per `PROTOCOL.md`).
