# Julang Living Software Requirements Specification (SRS)

Version: 1.0.0-w00
Contract Version: `v1` (`contracts/runtime/v1`)
Master Authority: `julang-rework/MASTER_PROMPT.md`

## 1. Product Purpose & Hard Constraints
- **Product**: Julang — Aplikasi Peta dan Navigasi 3D berbasis AI untuk Jelajah Budaya Daerah dengan Integrasi Perkiraan Cuaca dan Forum Diskusi Berbasis Komunitas (`[M001]`).
- **Platform & Language**: Native Android written in **Java 11** using **XML Views + Material 3** (`minSdk 24`, `compileSdk/targetSdk 37`); default UI copy in **Bahasa Indonesia** with localization infrastructure (`[M015]`, `[M016]`). No Kotlin/Compose/Flutter/React/WebView app conversion.
- **Design Benchmark**: Duolingo-caliber character-led craft, tactile interaction, clear visual hierarchy, and restraint; original Julang hornbill identity anchored by `#009353` (`[M005]`, `[M006]`, `[D001]`–`[D005]`).
- **3D & Storage Model**: Periodically updated prerendered landmark viewpoints (not continuous real-time 3D world rendering); optional >3 GB content packs allowed with strict checksum, resumability, and low-end device fallbacks (`[M019]`–`[M021]`, `[3D001]`–`[3D022]`).
- **Backend Strategy**: Local/offline-first usefulness now, paired with a modular monolith Express/TypeScript backend prepared for future private Fedora Server deployment (`[M022]`, `[SV001]`–`[SV020]`).

## 2. Target Navigation & Shell Architecture (`[D014]`–`[D016]`)
| Tab Order | Tab Enum | Indonesian Label | Owner | Notes |
|---|---|---|---|---|
| 1 | `MAP` | `Peta` | W04 | Bottom-first map, search, route HUD, weather strip, attribution |
| 2 | `DISCOVER` | `Jelajah` | W05 | Canonical places, camera/gallery recognition, saved places, reviews |
| 3 (Center) | `AI` | `AI` | W07 | Central AI workspace + contextual floating mascot shortcut (`[D015]`) |
| 4 | `COMMUNITY` | `Diskusi` | W06 | Place-linked threads, comments, votes, moderation, broadcasts |
| 5 | `SETTINGS` | `Pengaturan` | W01 | Grouped settings, accessibility, privacy, offline packs, diagnostics/about |

- **Compatibility Bridge**: During W01–W08 feature development, `MainActivity` preserves the baseline 5 screens (`MapFragment`, `ExploreFragment`, `WeatherFragment`, `DiscussionFragment`, `AboutFragment`) untouched so existing functionality never breaks prematurely (`[P002]`, `W00.md`). Rework screens register through `FeatureRegistry` and `ReworkDeepLink` (`julang://...`), with serialized integration requests applied by coordinator / W09.

## 3. Cross-Package Canonical Contracts (`contracts/runtime/v1`)
All features compile against frozen Java contracts in `com.example.julang.rework.core.contracts` and JSON schemas in `contracts/runtime/v1/`:
1. `ContractIds`: Enforces `^[a-z][a-z0-9_-]{1,63}$` at all trust boundaries; rejects empty, whitespace, HTML, path-traversal, and oversized IDs.
2. `PlaceRef`: Canonical internal `placeId`, `sourceNamespace`, `sourceProviderId`, validated optional coordinates (`[-90,90]`, `[-180,180]`), `displayName`, `category`, `region`, `DataProvenance`, explicit nullable `updatedAtEpochMs` / `verifiedAtEpochMs` / `ianaTimezone`.
3. `AccountRef`: Opaque `userId`, `Role` (`GUEST`, `MEMBER`, `MODERATOR`, `ADMIN`), opaque `sessionContextId` (explicitly forbids raw JWT/OAuth tokens), explicit `isGuest()`, `canWriteRemote()`, `canAccessAccount()`.
4. `ThreadRef`: Opaque `threadId`, `Visibility` (`PUBLIC`, `AUTHENTICATED`, `PRIVATE`), `ModerationState`, author summary, timestamps, canonical `placeId` list, `cursor` pagination token.
5. `ReviewRef` & `ReviewAggregate`: Per-account review separated from aggregate rating (`averageRating`, `reviewCount`, `lastCalculatedAtEpochMs`); missing/zero reviews represented explicitly without fabricated scores.
6. `MediaRef`: Opaque `mediaId`, allowlisted MIME types (`image/jpeg`, `image/png`, `image/webp`), bounded byte size, SHA-256 checksum, safe URI validation (rejecting `javascript:`, `data:`, `file:`, `..`), `altText`, `Visibility`, `ModerationState`.
7. `RouteRef`: Explicit `Profile` (`CAR`, `MOTOR_CAR_APPROX`, `FOOT`) so car approximations are never mislabeled as dedicated motorcycle/pedestrian routes (`[MAP013]`), maneuvers, geometry, uncertainty note, fallback flag.
8. `WeatherSnapshot`: Explicit `Kind` (`OBSERVATION`, `FORECAST`, `WARNING`), source, coordinates/area, timestamps, timezone, units, staleness threshold check (`isStaleAt(now)`).
9. `AssetRef`: Canonical `placeId`, `SceneType` (`PANORAMA_360`, `LINKED_VIEWPOINTS`, `BAKED_MESH`, `MODEL_PACK`), version, safe URI/local path, byte length, SHA-256, license, capability tags, updated timestamp.
10. `SourceRef`: Pre-retrieval authorization gate `isRetrievableBy(AccountRef)` filtering deleted, blocked, or unauthorized private/member records **before** AI context assembly (`[AI017]`), provenance, snippet, canonical `ReworkDeepLink`.
11. `AppResult<T>`: Typed 9-state envelope (`SUCCESS`, `EMPTY`, `LOADING`, `STALE`, `OFFLINE`, `PERMISSION_REQUIRED`, `UNAUTHORIZED`, `ERROR`, `CANCELED`) separating safe Indonesian user-recovery copy from internal debug detail.
12. `MascotEvent`: Semantic `Type` (`IDLE`, `WELCOME`, `THINK`, `SPEAK`, `SUCCESS`, `ERROR`, `OFFLINE`, `WEATHER_CAUTION`, `REASSURE`, `REST`), priority, `InterruptPolicy`, `reducedMotionAlternative`, and secret-leak rejection.
13. `PreferencesContract`: Typed `PreferenceKey` enums, `Scope` (`DEVICE`, `ACCOUNT`), `OverrideState` (`SYSTEM_DEFAULT`, `USER_OVERRIDE`), immutable `PreferencesSnapshot`, `PreferenceObserver`, and `PreferencesStore` interface.
14. `DesignTokenContract`: Semantic token constants, `ThemeVariant` (`LIGHT`, `DARK`, `HIGH_CONTRAST_LIGHT`, `HIGH_CONTRAST_DARK`), brand anchor `#009353`, and `ContrastMath` (WCAG 2.1 relative luminance & contrast ratio verification).

## 4. Package Breakdown & Gates
- **W00** (this package): Foundation, source audit, baseline verification, contracts, shell seams, synthetic fixtures, release `GEMINI_API_KEY` guard.
- **W01** (`depends: W00`): Nusantara design system, 4 theme variants, original editable SVG + VectorDrawable icon family, reusable native components, comprehensive Settings & Accessibility engine.
- **W02** (`depends: W00, W01`; **currently blocked on missing `julang-color-v27.svg`**): Hornbill rig, state machine, opening `#009353` parallax scene, floating contextual companion.
- **W03** (`depends: W00`): Google Credential Manager auth, backend core (`backend/`), token validation, account lifecycle/deletion, Fedora server baseline plan.
- **W04** (`depends: W00, W01`): MapLibre + OpenFreeMap themes, OSRM routing, sensors, Weather + BMKG research/fallback.
- **W05** (`depends: W00, W01, W03`): Canonical place directory, discovery, CameraX/ML Kit upgrades, reviews & safe media uploads.
- **W06** (`depends: W00, W01, W03`): Native Java discussion forum, ITS Now migration, place-linked threads, moderation.
- **W07** (`depends: W00, W01, W02, W05, W06`): Retrieval-grounded AI workspace, Indonesian evals, prompt-injection defense, local inference benchmarks.
- **W08** (`depends: W00`): Blender Python prerendered landmark scenes & resumable checksummed pack downloads.
- **W09** (`depends: W00..W08`): Whole-product integration, security/accessibility/performance verification, Play release readiness packet.
