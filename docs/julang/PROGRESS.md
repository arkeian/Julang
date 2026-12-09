# Julang Rework Project — Progress Report

Updated: 2026-12-08T22:18+07:00
Repository: `/home/fedora/Cofiles/Julang Rework Project/Julang`
Active Integration Branch: `julang/rework-integration` (`main` preserved untouched at `e61fdd0`)

## Completed Milestones

1. **Coordinator Bootstrap, Environment Audit & Reviewed Skills (`494318e`, `81dcff4`)**
   - Preserved original baseline on `main` (`e61fdd0`) and branched `julang/rework-integration`.
   - Installed `julang-rework/` orchestration kit and updated `.gitignore` for private inputs/secrets.
   - Fetched and audited all 10 selected public skill repositories (`obra/superpowers`, `DietrichGebert/ponytail`, `pbakaus/impeccable`, `emilkowalski/skills` [all 21], `android/skills`, `trailofbits/skills`, `LottieFiles/motion-design-skill`, `addyosmani/agent-skills`, `JuliusBrussee/caveman`, `blader/humanizer`) plus all 12 local `julang-*` skills into `.agents/skills/` (76 pure-markdown skill folders, 0 symlinks, 0 executable hooks/scripts; recorded in `.agents/skills/SKILLS_MANIFEST.json`).
   - Verified `gitleaks v8.30.1` SHA-256 checksum into `~/.local/bin/gitleaks`.
   - Verified private inputs (`Julang-main.zip`, `its-now-main.zip`, `julang-color-v27.svg`) via `JULANG_INPUTS="/home/fedora/Cofiles/Julang Rework Project" python3 julang-rework/tools/manage.py doctor` -> `Input check PASS` (unblocking **W02**).

2. **W00 — Foundation, Source Audit & Contracts (Sealed `c466196`, Integrated `2fcea26`, Review `VERDICT: PASS`)**
   - Authored living SRS (`docs/julang/SRS.md`), source & security audit + parity matrix (`docs/julang/SOURCE_AUDIT.md`), toolchain manifest (`docs/julang/TOOLCHAIN.md`), ADRs `001`–`004`, ranked `RISK_REGISTER.md`, `DECISIONS_QUEUE.md`, and `BASELINE_REPORT.md`.
   - Defined `contracts/runtime/v1/*.schema.json` + `backend-extension-points.md`, 15 typed Java 11 contracts, `SyntheticFixtures`, and native shell seams (`ReworkTab`, `ReworkDeepLink`, `FeatureRegistry`), plus release `BuildConfig.GEMINI_API_KEY = ""` guard.

3. **W01 — Design System, Original SVG Icons, Settings & Accessibility (Sealed `b967d2a`, Integrated `cf0013c`, Review `VERDICT: PASS`)**
   - Built *Nusantara Canopy Craft* design system, 31 original 24x24 SVGs + VectorDrawables (`rw_design_ic_*`), 5 multi-theme PNG previews, `JulangTokens`, `JulangThemeResolver`, `JulangTactileButton`, `JulangStateView`, `JulangBottomNavShellView`, `JulangComponentShowcaseFragment`, `JulangPreferencesStore`, `AccessibilityEffectApplier`, `SettingsAdapterRegistry`, `SystemDiagnosticsAdapter`, and `SettingsFragment`.

4. **W03 — Accounts, Backend Core & Future Fedora Server (Sealed `ad5f2ea`, Integrated `a8ab003`, Review `VERDICT: PASS`)**
   - Audited ITS Now backend and built a clean Express 5 + TypeScript modular monolith (`backend/src/{config,core,auth}/`, `app.ts`, `server.ts`) with fail-closed `env.ts` (`JWT_SECRET >= 32` bytes, placeholder check, strict CORS allowlist, `TRUST_PROXY_HOPS`), `api-envelope.schema.json` `v1` envelopes, frozen `JulangModuleRegistrar` extension point for W05–W08, `helmet`, `64kb` body cap, redacted JSON logs, bounded `SlidingWindowRateLimiter` (`429 + Retry-After`), cursor pagination (`<= 50`), `Idempotency-Key` middleware, `scrypt` passwords, HS256 JWTs (`jti`/`sid`), SHA-256 refresh token rotation with **session-family replay revocation**, anti-enumeration responses, strict `toSelfUser()`/`toPublicUser()` projections (`role`/`badge` elevation blocked), and fail-closed `UnconfiguredGoogleVerifier` (`503`) + `ClaimValidatingGoogleVerifier`.
   - Built Android auth & server client (`rework/{server,auth}/**`, `rw_auth_*`): `BackendEndpointConfig` (release HTTPS only; debug emulator/loopback allowlist), pure-Java Gson `ApiEnvelopeParser`, `LogRedactor`, `HttpAuthApiClient`, `AndroidSecureTokenStore` (Keystore AES-256-GCM `minSdk 24`), `GoogleSignInBridge` (fail-closed until `DEC-05`), `AuthSessionManager` (guest vs authenticated `AccountRef`, expiry refresh, revocation wipe, switching, deletion, `ReleaseSafetyGuard`), `AccountSettingsAdapter`, and Duolingo-inspired Bahasa Indonesia Fragments (`OnboardingWelcomeFragment`, `AccountSignInFragment`, `AccountProfileFragment`).
   - Created reviewed Fedora deployment templates (`infra/fedora/{Containerfile,julang-backend.container,Caddyfile.example,firewalld-selinux.md,backup-restore.sh,FEDORA_SERVER_PLAN.md}`) without touching host services.
   - Addressed all findings from first W03 review (`6d05bcc` -> `ad5f2ea`: `mainHandler.post` thread marshaling in auth fragments, fail-closed `acceptedTerms !== true` on new Google sign-ups, bounded rate-limiter pruning, `TRUST_PROXY_HOPS`, localized strings + readable switcher labels, updated `SV004` note) and passed fresh independent review (`VERDICT: PASS`).

5. **W04 — Map, Navigation, Sensors & Weather (Sealed `86e29a2`, Integrated `c7ea438`, Review `VERDICT: PASS`)**
   - Documented MapLibre/OpenFreeMap/OSM, OSRM, and Open-Meteo/BMKG terms & fallbacks (`docs/julang/packages/W04/PROVIDERS_AND_TERMS.md`).
   - Implemented map styling & bottom-first accessible UI (`MapStyleResolver`, `CanonicalPlaceSearchEngine` over `PlaceRef`/`LegacyCulturePlaceAdapter` with zero duplicate persistent directory & zero public Nominatim autocomplete, `OsrmRouteParser` & `RoutePlannerService` with honest `CAR` / `MOTOR_CAR_APPROX` / `FOOT` disclosures, `NavigationSessionController` with active-navigation decorative mascot suppression & audio/haptic gating, `LandmarkModeCoordinator` with W08 fallback, and `ReworkMapFragment` + `rw_map_*`).
   - Implemented weather & foreground sensors (`WmoWeatherCatalog`, `CoordinatePrivacyMinimizer` 2-decimal rounding, `OpenMeteoParser` separating `OBSERVATION` vs `FORECAST`, `BmkgWarningParser` `Kind.WARNING` + `https://` `ContractIds.requireSafeUri` enforcement, `WeatherCacheStore` + `WeatherServiceCoordinator` with explicit `isStaleAt` / offline fallback, `WeatherSummaryFormatter` with non-guarantee disclaimers & text severity badges, `WeatherSettingsAdapter`, `ReworkWeatherFragment`, `SensorState`, `SensorDiagnosticsController`, `AndroidSensorHubAdapter`), deterministic fixtures (`fixtures/{map,weather}/`), and 15 JVM unit tests.

6. **W02 — Reworked Mascot, Motion, Nusantara Startup Scene & Companion (Sealed `c143534`, Integrated `59cbf1d`, Review `VERDICT: PASS`)**
   - Reworked hornbill rig & asset generator (`feature-tools/mascot/build_mascot_assets.py`, `assets/mascot/rig/julang_rig_master.svg`, `app/src/main/assets/rework/mascot/julang_rig_v1.json` schema `v2`) keeping `julang-color-v27.svg` byte-identical (`sha256: e17e2f55747736e68db8513910ee23384511d75009b30bfd669654567e63e399`), locking `IDLE` 1:1 to `v27` with zero left-belly flipper (`farWingVisible == false`), and generating rounded 19-point cubic-Bezier morphing wings (`near_{up,mid,down}`, `far_{up,mid,down}`, `wave_{a,b}`), articulated jaw/mouth cavity, crisp curved eyelids, Lottie `5.7.4` prototypes (`julang_{idle,fly}_prototype.json`), 4 PNG sheets (`mascot_poses_sheet.png`, `mascot_fly_filmstrip.png`, `startup_scene_frames.png`, `companion_variants.png`), and 3 GIF reels.
   - Built morphable zero-allocation native Canvas rig (`MascotRigModel`, `MascotPose`, `MascotPoseEvaluator`, `MascotStateMachine`, `JulangMascotView`) with explicit `MascotEvent` priorities, smoothstep transition blending, `onWindowVisibilityChanged` + `reducedMotion`/`lowPowerMode` animator gating, right-facing `1340` center mirror, and padded `bustCrop` framing.
   - Built `#009353` Nusantara parallax startup scene & contextual companion (`StartupSceneModel`, `ParallaxLayerController`, `JulangStartupSceneView`, `StartupCoordinator`, `StartupLoadingFragment`, `CompanionSnippetCatalog`, `CompanionAiSessionBridge`, `JulangCompanionController`, `JulangCompanionView`, `rw_startup_*`, `rw_mascot_*`) with Merapi/Prambanan/Meru/Candi Bentar/palm/banyan/monstera layers, centered right-facing bird (`birdXRatio == 0.5f`), zero artificial sleep (`<500ms`), active-navigation suppression (`L018`), and 13 JVM unit tests.
   - Addressed all independent review findings (`c9c7765` -> `c143534`: `onWindowVisibilityChanged` lifecycle stop, `1340` mirror eliminating tail clipping, zero-alloc `JulangStartupSceneView.onDraw()`, landscape framing, padded bust crop, focus-safe `JulangCompanionView` updates, and real `Settings.Global.ANIMATOR_DURATION_SCALE` read) and passed fresh independent visual + code review (`VERDICT: PASS`).

## Current Integrated Verification Status
- **Android Build, Lint & Unit Tests (`:app:assembleDebug :app:lintDebug :app:testDebugUnitTest --console=plain`)**: **PASS** (exit `0`, **65 / 65 unit tests passing**, 0 failures, 0 errors, 0 skipped; 0 lint errors / 0 W02-scoped SARIF issues).
  - Breakdown: `24` baseline/W00/W01 + `13` W03 + `15` W04 + `13` W02 = `65`.
- **Backend Build & Integration Tests (`cd backend && npm ci && npm run build && npm test`)**: **PASS** (exit `0`, **19 / 19 tests passing** across 3 suites, 0 failures, 0 skipped [last verified pre-W02 on `d9a08c5`; W02 untouched backend]).
- **SVG check (`svg_check.py`)**: **PASS** (`assets/mascot/rig/julang_rig_master.svg` paths=43 ids=56, `assets/startup/scene/startup_parallax_layers.svg` paths=66 ids=87, plus 31 design SVGs).
- **Traceability (`W00` + `W01` + `W02` + `W03` + `W04`)**: `251 PASS`, `25 BLOCKED`, `124 NOT RUN`, `0 FAIL`, `0 SKIPPED` (400 recorded out of 606 total requirements; W05–W09 ledgers pending integration).
- **Gitleaks**: **0 leaks** across `app/src`, `assets`, `docs`, `feature-tools`, `julang-rework`. Post-build ML Kit `.tflite` false positives remain confined to `app/build/`.

## Active Blockers & Owner Decisions Needed (`DEC-02`..`DEC-05`)
1. **Google OAuth & Play Config (`DEC-05`, `DEC-02`)**: Live Google Credential Manager sign-in (`U002`, `U021`) requires owner Google Cloud Web/Android OAuth Client IDs and final `applicationId`/signing SHA-1 (no secrets in repo).
2. **Host device/emulator & tool gaps**: 0 AVDs configured and no connected Android device (`adb devices -l` empty), keeping live UI screenshots, TalkBack, and physical GPS/compass/barometer verification honestly `BLOCKED` (`U022`, `MAP024`, `MAP025`, `WTH014`, `D024`, `A026`). `inkscape`/`blender`/`ffmpeg`/`osv-scanner`/`semgrep` are also absent on host.
3. **Product & infrastructure decisions**: Guest browsing confirmation (`DEC-03`), photo/third-party licensing confirmation (`DEC-04`), commercial Open-Meteo / BMKG production endpoint terms, and owner Fedora laptop specs (`SV018`).

## Next Wave Ready Packages (Max 2 Concurrent Workers)
- Active / in-progress concurrently: **`W05`** (Place Directory, Discovery & Reviews), **`W06`** (Discussion, Migration & Moderation).
- Next dependency-ready after W05/W06: **`W07`** (AI Assistant), **`W08`** (Prerendered 3D & Asset Delivery), **`W09`** (Whole-product Integration & Release Gates).


## Creative Reset, W05/W06 Rebuild & W08 Completion — 2026-12-09

- **Git State Preserved Uncommitted for `beta 1.0`:** All automated commits in `Julang/` were reset back to `e61fdd0 build alpha version 0.1` (`git reset --mixed e61fdd0`) while persisting all W00–W06 + W08 files and Codex's uncommitted SQLite auth changes locally in the working tree. Zero `git add`/`git commit` calls were made thereafter.
- **`DESIGN.md` & Ground-Up UI Rebuild (W05 & W06):**
  - Authored `Julang/DESIGN.md` following Google's `design.md` 2-layer specification + Duolingo/Finch/Headspace/Tripadvisor gold standard.
  - Rebuilt W05 (`Discovery`, `Recognition`, `Reviews`) and W06 (`Community`) onto declarative XML layouts (`rw_discover_*.xml`, `rw_reviews_*.xml`, `rw_community_*.xml`), `ListAdapter` + `DiffUtil` adapters (`DiscoverPlaceAdapter`, `CommunityFeedAdapter`), `StateListAnimator` tactile 3D cards, bespoke Nusantara thumbnails (`rw_discover_thumb_{candi,museum,heritage}.xml`) + *Nusantara Canopy Craft* hero (`rw_discover_journey.xml`), live `JulangMascotView` integration, interactive 5-star review picker, emerald nested reply rail, and natural Bahasa Indonesia microcopy.
- **W08 Complete (`Prerendered Landmark Production, Viewer & Asset Delivery`):**
  - Pipeline & Assets: `feature-tools/landmarks/{blender_borobudur_scene.py,render_landmark_views.py}` producing 4 `960x540` Borobudur viewpoints (`borobudur_{north,east,south,west}.png`), `borobudur_contact_sheet.png`, `borobudur_v1.pack.zip` (`61,250` bytes), `landmark_catalog_v1.json`, and `pack_catalog_v1.json`.
  - Android Modules: `LandmarkSceneModel`, `LandmarkCapabilityChecker`, `LandmarkPanoramaView`, `LandmarkViewerFragment`, `AssetPackManifest`, `PackArchiveVerifier` (SHA-256 pre-check, API-24 symlink compatibility, `PATH_TRAVERSAL`, zip-bomb bounds), `AssetPackDownloadManager` (Wi-Fi gate, pause/Range resume, cancel, delete), `AssetPackAdapter`, and `AssetPacksFragment`.
  - Backend Module: `backend/src/assets/routes.ts` (`assetsRegistrar` on `/api/v1/assets` with `/packs` + HTTP `206 Partial Content` Range `/packs/:packId/download`) + `backend/test/assets/assets.test.ts`.
- **Verified Checks (2026-12-09):**
  - **Backend (`npm run build && npm test`):** Exit `0` (**`63 / 63` tests passing** across 5 suites, `0` failed, `0` skipped — includes W08 `assets.test.ts` and Codex durable SQLite auth tests).
  - **Android (`:app:assembleDebug :app:lintDebug :app:testDebugUnitTest --console=plain`):** Exit `0` (`BUILD SUCCESSFUL`), **`102 / 102` JUnit tests passing** across 37 suites (`0` failures, `0` errors, `0` skipped), and **`0` SARIF lint issues** across W05, W06, and W08 (`444` legacy warnings globally, `0` errors).
  - **Assets & Security:** `svg_check.py` PASS across `assets/design`, `assets/mascot`, `assets/startup`, `assets/discover`; `gitleaks dir --redact --no-banner` returned **`0` leaks** across all 10 scanned directories (`app/src`, `assets`, `backend/src`, `backend/test`, `backend/migrations`, `docs`, `feature-tools`, `fixtures`, `infra`, `julang-rework`).
  - **Traceability (`traceability.py report`):** `294 PASS`, `43 BLOCKED`, `131 NOT RUN`, `0 FAIL`, `0 SKIPPED` (`468 / 606` recorded; `0` missing/unsafe evidence paths; `W07` and `W09` ledgers remain uninitialized).
  - **Independent Read-Only Review (`research` subagent):** **`VERDICT: PASS`** with zero Critical/High/Medium blockers (two minor Low non-blocking suggestions recorded).
- **Honest Remaining Blockers:** Live Android emulator/device UI journeys (`U022`, `MAP024–025`, `F008`, `F019`, `F022`, `3D020`, W05), host `/usr/bin/blender` `.blend` export (`3D006`), shell/server route wiring (`INTEGRATION_REQUEST.md` across W01–W08), and `W07`/`W09` remain open for subsequent integration.


## Branch/Worktree Cleanup & W07 Completion — 2026-12-09

- **Git Worktree & Branch Cleanup:**
  - Verified all 11 linked worktrees under `.julang-worktrees-Julang/` (`W00`–`W06`, `coordinator-{auth,foundation,native-qa,orchestration}`) contained zero unique missing rework code (`W05`/`W06` matched `Julang/`, `coordinator-native-qa` only held the isolated `app/src/debug/` QA harness). Removed all 11 linked worktrees (`git worktree remove --force`), ran `git worktree prune`, removed `.julang-worktrees-Julang/`, and deleted all 11 temporary branches.
  - `git branch -vv` now shows only `julang/rework-integration` and `main` (current `HEAD`: `1923674 nambah dikit`, `main` at `e61fdd0`); all W05/W06/W07/W08 and SQLite auth deliverables persist cleanly uncommitted in `Julang/`.
- **W07 Complete (`Julang AI, Grounded Retrieval, Local Inference Research & Companion Integration`):**
  - **Android Engine (`rework/ai/`):** `AiModels`, `PromptInjectionGuard` (HTML/credential/English+Indonesian injection stripping + `ReworkDeepLink.parse` `julang://` link enforcement), `LocalCatalogSourceAdapter`, `DeterministicSourceRetriever` (pre-retrieval authorization + whole-word specificity gate + >14d stale inventory flagging), `LocalCapabilityEvaluator`, `LocalModelPackCatalog` (reusing W08 `AssetPackManifest`/`AssetRef`), `AiInferenceProvider`, `RetrievalOnlyGroundedProvider` (abstention + `ForumDraftSuggestion.confirmedByUser = false`), `OptionalRemoteBackendProvider` (fail-closed without `remoteAiConsent`), `JulangAiSessionController` (single shared `CompanionAiSessionBridge` session, `ActivityManager` RAM/low-RAM check, account-switch wipe, foreign-snapshot block, cancellation, `MascotEvent` cues), and `AiSettingsAdapter`.
  - **Declarative UI:** `ReworkAiFragment`, `AiConversationAdapter` (`ListAdapter` + `DiffUtil`), `rw_ai_fragment.xml`, `rw_ai_turn_card.xml`, `rw_ai_source_card.xml`, and `rw_ai_strings.xml`.
  - **Backend Module (`backend/src/ai/routes.ts`):** `aiRegistrar` on `/api/v1/ai` (`/capabilities`, `/query` backed by `createRequireAuth`, W06 `CommunityRetrieval`, W05 `PlacesService`, injection sanitizer, `403` remote-without-consent check, abstention draft) + `backend/test/ai/ai.test.ts`.
  - **Eval & Traceability:** `fixtures/ai/indonesian_eval_dataset_v1.json`, `feature-tools/ai/run_eval.py` (**`6 / 6` PASS -> `EVAL_RESULTS.md`**), `LOCAL_INFERENCE_RESEARCH.md`, `INTEGRATION_REQUEST.md`, `TEST_EVIDENCE.md`, `HANDOFF.md`, and `W07/requirements.json` (`23 PASS`, `3 BLOCKED`: `AI011`, `AI024`, `AI025`).
- **Final Verified Checks (After Hardening Polish):**
  - **Backend (`npm run build && npm test`):** Exit `0`, **`64 / 64` PASS** (`0` failed, `0` skipped).
  - **Android (`:app:assembleDebug :app:lintDebug :app:testDebugUnitTest --console=plain`):** Exit `0`, **`106 / 106` JUnit tests PASS** across 39 suites (`0` failures/errors/skipped), **`0` SARIF lint findings** across W05–W08.
  - **Evaluation & Scans:** `run_eval.py` **`6 / 6` PASS**; `gitleaks` **`0` leaks**; `traceability.py report` `317 PASS / 46 BLOCKED / 131 NOT RUN / 0 FAIL` (`0` missing/unsafe paths; only `W09` ledger uninitialized).
  - **Independent Read-Only Review (`research`):** **`VERDICT: PASS`** (followed by fixing the Medium `ActivityManager` RAM/low-RAM check and Low touch-target/catalog polish, then re-verifying Gradle + backend).
