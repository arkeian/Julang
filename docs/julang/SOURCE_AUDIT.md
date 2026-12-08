# Julang Source Audit, Input Verification & Parity Matrix

Date: 2026-12-08
Scope: W00 baseline inspection of `Julang/` (Git baseline `e61fdd0` on `main`), extracted `its-now-main/` reference, and `julang-rework/contracts/inputs.json`.

## 1. Input Integrity Verification (`[B001]`, `[B002]`, `[B022]`)

| Expected Input | Inventory SHA-256 | Workspace Status | Notes |
|---|---|---|---|
| `Julang-main.zip` | `9cdb9fead5d2f68a15fa3f3d20ea2233b6f7c73855a43794da137d679f8f18d7` | **BLOCKED (Missing archive)** | Extracted repo exists at `Julang/` (`main` at `e61fdd0`); original `.zip` not present on disk, so archive-level SHA-256 cannot be verified directly. |
| `its-now-main.zip` | `cbfde558296895d9c73732071ef5c8bd33139eed7dbd9c97a0467fd3b2012e63` | **BLOCKED (Missing archive)** | Extracted directory exists at `its-now-main/`; original `.zip` not present on disk, so archive-level SHA-256 cannot be verified directly. |
| `julang-color-v27.svg` | `e17e2f55747736e68db8513910ee23384511d75009b30bfd669654567e63e399` | **BLOCKED (Missing file)** | Neither `JULANG_INPUTS` nor workspace contains `julang-color-v27.svg`. Only a simplified placeholder `ic_logo_julang.xml` exists in `Julang/app/src/main/res/drawable/`. Hard blocker for W02 final mascot rigging (`[C001]`). |

No hashes were fabricated or weakened in `contracts/inputs.json`.

## 2. Julang Android Baseline Inspection (`[B003]`–`[B011]`, `[B017]`–`[B018]`)

### Build & Configuration
- **Gradle & AGP**: Gradle `9.5.0` (`gradle-wrapper.properties` with `distributionSha256Sum` verified), AGP `9.3.3` (`gradle/libs.versions.toml`), Java `VERSION_11` source/target, `compileSdk = 37`, `targetSdk = 37`, `minSdk = 24`, daemon JVM `toolchainVersion=25` (`Temurin 25.0.3` observed).
- **Namespace & App ID**: `com.example.julang` (`versionCode = 1`, `versionName = "1.0"`). Release optimization is disabled (`optimization { enable = false }`).
- **BuildConfig Secret Exposure (`[B017]`, `[SEC009]`)**: `app/build.gradle.kts` reads `GEMINI_API_KEY` from `local.properties` into `BuildConfig.GEMINI_API_KEY` for all build types including `release`. W00 adds an explicit release override (`buildConfigField("String", "GEMINI_API_KEY", "\"\"")`) so developer keys never ship in release APKs.
- **Backup Rules**: `backup_rules.xml` and `data_extraction_rules.xml` exclude `julang_prefs.xml` and `julang_chat.db` (`allowBackup="true"`). Future W03 auth tokens must use Android Keystore / excluded encrypted storage.
- **Firebase**: Conditionally applied only if `app/google-services.json` exists. `FirebaseDiscussionRepository` calls `auth.signInAnonymously()` without per-account authorization or server-enforced moderation rules.

### Implemented Modules vs README Claims
- **Shell (`MainActivity`, `SplashActivity`, `JulangApplication`)**: 5 tabs (`nav_map`, `nav_explore`, `nav_weather`, `nav_discussion`, `nav_about`). `SplashActivity` uses a fixed 1300ms `Handler.postDelayed` transition over static `bg_splash` + `ic_logo_julang`.
- **Map (`MapFragment`, `PlaceSheet`, `RouteSheet`, `MarkerIconFactory`)**: MapLibre `13.7.1` + OpenFreeMap (`liberty` light / `dark` style), 16 `culture_places.json` markers, OSRM FOSSGIS (`routed-car` / `routed-foot`; motor reuses `car` + `exclude=toll` with fallback), turn-by-turn HUD, and synthetic route simulation. Tilt/3D building extrusion (`julang-building-3d`) is map extrusion only, not prerendered landmark viewpoints (`[M019]`). `CulturePlace.categoryEmoji()` uses raw emojis (`🛕`, `🏠`, etc.) as visual glyphs — slated for replacement by W01/W04 vector assets (`[I001]`).
- **Explore / AI (`ExploreFragment`, `AiCultureService`, `GeminiCultureAnalyzer`, `MlKitCultureAnalyzer`)**: CameraX `1.7.0` + Photo Picker + ML Kit Image Labeling `17.0.9` on-device fallback + optional Gemini Interactions API (`v1beta/interactions`). No retrieval-grounded forum/directory search, no prompt-injection boundary, and remote calls depend on user-supplied or `BuildConfig` Gemini key.
- **Weather (`WeatherFragment`, `WeatherRepository`, `WeatherData`, `WeatherCodes`)**: Open-Meteo `/v1/forecast` with 30-minute `SharedPreferences` cache. Missing explicit staleness/observation-vs-forecast separation and BMKG fallback.
- **Discussion (`DiscussionFragment`, `ChatActivity`, `LocalDiscussionRepository`, `FirebaseDiscussionRepository`, `ChatDbHelper`)**: SQLite per-place rooms (`julang_chat.db`) or optional Firebase RTDB anonymous chat. No accounts, threads, comments, votes, bookmarks, moderation, or ITS Now backend parity.
- **Sensors & About (`SensorHub`, `CompassSensor`, `BarometerSensor`, `LocationTracker`, `AboutFragment`)**: Lifecycle-aware accelerometer+magnetometer compass, barometer + pressure altitude, fused location, permission rationales, and sensor diagnostics in `AboutFragment`.
- **Cultural Catalog (`app/src/main/assets/culture_places.json` & `CREDITS.md`)**: 16 Indonesian heritage sites (`borobudur` through `trowulan`) with Wikimedia Commons credits in `CREDITS.md`. Individual Commons photo licenses vary per file and are not yet itemized per entry (`[B023]`).
- **Tests**: 2 unit test files (`WeatherCodesTest.java`, `GeoUtilsTest.java`); 0 `androidTest` files.

### Licensing & Rights (`[B023]`)
- Neither `Julang/` nor `its-now-main/` contains a standalone top-level `LICENSE` file (`its-now-main/backend/package.json` declares `"license": "ISC"`, which does not cover third-party Wikimedia photos or the Android repo). Owner must confirm redistribution rights and individual Wikimedia photo licenses before release.

### Secret Scanner Observation on Build Artifacts
- Clean source tree (`Julang/` without `app/build/`) passed `gitleaks dir --redact --no-banner` with **0 leaks**.
- After `:app:assembleDebug`, scanning `app/build/` triggers 2 false-positive entropy matches inside Google ML Kit's bundled binary asset `app/build/intermediates/assets/debug/mergeDebugAssets/mlkit_label_default_model/mobile_ica_8bit_with_metadata_tflite` (`github-oauth` line 78, `github-app-token` line 126). Recorded here transparently without adding broad scanner suppressions (`[SEC032]`).

## 3. ITS Now Reference Audit (`[B012]`–`[B016]`)

Inspected `its-now-main/` (`backend/` and `frontend/`):
- **Stack**: Express `5.1.0`, TypeScript `5.9.3`, Mongoose `8.20.0`, `bcrypt` `6.0.0`, `jsonwebtoken` `9.0.2`, `sanitize-html` `2.17.0`, `cors` `2.8.5`. Scripts: `dev`, `build`, `start` — **no `test` script** (`[Q011]`).
- **Frontend**: React/Vite web app (`its-now-main/frontend/`) — behavioral reference only (`[B013]`); must NOT be ported as a WebView (`[M016]`).
- **Critical Security Defects Identified (`[B014]`–`[B016]`)**:
  1. `backend/src/configs/jwt.ts` and `middlewares/authMiddleware.ts`: pass `process.env.JWT_SECRET || ""` to `jwt.sign`/`jwt.verify` — fail-open empty secret if env var unset (`[B015]`, `[SEC013]`).
  2. `backend/src/routes/uploadRoutes.ts`: unauthenticated `POST /api/upload` accepts `data:` URI, checks only declared regex MIME (including `image/gif`), and echoes the raw `data:` URI back (`[B016]`).
  3. `backend/src/controllers/userController.ts`: `updateProfile` calls `User.findByIdAndUpdate(..., { new: true })` without `.select("-password")`, leaking password hashes in responses, and lets arbitrary users overwrite `badge`; `getSelf` / `getUserProfile` lack strict field projections and rate limiting.
  4. `backend/src/controllers/threadController.ts`: uses unescaped `new RegExp` via Mongo `$regex: search` (ReDoS risk), loads all threads into memory with `.populate("user")` without pagination, and lacks `placeId` canonical link or moderation/soft-delete state.
  5. `backend/src/server.ts`: unrestricted `app.use(cors())`, no helmet/security headers, no rate limiting, no health/readiness check, no request-size/timeout limits on media.

## 4. Feature Parity Matrix (`[B019]`)

| Capability | Current State | Decision | Target Package | Rationale |
|---|---|---|---|---|
| App Shell & Bottom Nav | 5 tabs (`Peta`, `Jelajah`, `Cuaca`, `Diskusi`, `Tentang`) | **Redesign** | W00 (seam), W01 (UI), W09 (wiring) | Target 5 tabs: `Peta`, `Jelajah`, `AI` (center), `Diskusi`, `Pengaturan` (`[D014]`). |
| Splash / Opening Scene | 1300ms static `SplashActivity` | **Replace** | W02 | System splash + parallax `#009353` flying hornbill tied to real init (`[L001]`–`[L012]`). |
| Design Tokens & Icons | Nusantara teal palette + emoji fallbacks | **Replace** | W01 | Duolingo-caliber tokens (`#009353` anchor, light/dark/high-contrast), original SVG family (`[D001]`–`[I018]`). |
| Settings & Accessibility | Partial toggles in `AboutFragment` | **Replace** | W01 | Grouped accessible settings, 200% scaling, handedness, reduced motion, diagnostics (`[AX001]`–`[AX031]`). |
| Mascot & Companion | Static `ic_logo_julang` | **Replace** | W02 | Layered hornbill rig, state machine, contextual floating shortcut (blocked on `julang-color-v27.svg`). |
| Accounts & Identity | Display name string + optional anon Firebase | **Replace** | W03 | Credential Manager Google Sign-In, server token validation, account isolation/deletion (`[U001]`–`[U022]`). |
| Map, Routing & Sensors | MapLibre + OSRM + `SensorHub` | **Retain & Upgrade** | W04 | Preserve `SensorHub` & MapLibre; upgrade styles, offline cache, honest profiles, accessible list (`[MAP001]`–`[MAP026]`). |
| Weather | Open-Meteo + 30m cache | **Retain & Upgrade** | W04 | Add observation/forecast/warning separation, staleness badge, BMKG research/fallback (`[WTH001]`–`[WTH014]`). |
| Discovery, Places, Reviews | 16 JSON entries + CameraX/ML Kit | **Redesign** | W05 | Canonical `PlaceRef` directory, saved places, owned reviews, validated media (`[PLC001]`–`[PLC022]`). |
| Community Forum | SQLite/Firebase chat + ITS Now reference | **Replace / Migrate** | W06 (with W03 backend) | Native Java threads/comments/votes/bookmarks/moderation linked to `PlaceRef` (`[F001]`–`[F022]`). |
| AI Assistant | Single-shot photo analysis (`Gemini`/`ML Kit`) | **Redesign** | W07 | Grounded retrieval (places/reviews/threads), local inference eval, central AI workspace (`[AI001]`–`[AI026]`). |
| 3D Landmarks & Packs | MapLibre 3D building extrusion | **Replace** | W08 | Prerendered fixed-viewpoint scenes (e.g., Prambanan) + checksummed resumable downloads (`[3D001]`–`[3D022]`). |
| `BuildConfig.GEMINI_API_KEY` | Embedded in release if `local.properties` set | **Deprecate in Release** | W00 (guard), W03/W07 | Release build forced to `""`; server-mediated auth for shared remote AI (`[SEC009]`). |
| `applicationId` `com.example.julang` | Prototype ID | **Owner Decision** | W00 -> W09 | Keep during rework; owner approves final Play package ID before release (`[B024]`). |
