# Julang — Progress & Verification Summary (Recovery Milestone)

Updated: 2026-12-09
Current Git Head: `1923674 (HEAD -> julang/rework-integration, origin/main, origin/HEAD) nambah dikit` (all recovery work persisted uncommitted in workspace; zero automated commits performed)

## Summary of Changes
- **Design System & Typography (`v3.0`)**: Neutral cool-slate light (`#F8F9FB` / `#161B22` / `#0B7D4B`) and blue-slate dark (`#111318` / `#191C23` / `#ECEFF4` / `#34B879`) across `values/colors.xml`, `values-night/colors.xml`, `values/themes.xml`, `values-night/themes.xml`, `values/rw_design_colors.xml`, `values-night/rw_design_colors.xml`, and `values-night/rw_design_themes.xml`. `sans-serif` is used for body/UI/controls; `@font/quicksand_bold` is reserved for display headlines; `12dp` Material button corner radius.
- **Icons & Launcher**: Adaptive hornbill launcher icon (`ic_launcher_foreground.xml`, `ic_launcher_background.xml`, `mipmap-*`) and `49` minimalist `24×24` icon SVGs.
- **Navigation, Splash, Feedback & Singletons**: M3 Snackbar (`JulangFeedback`) anchored above `rw_main_bottom_nav`; persistent floating companion overlay removed from `activity_main.xml`; `JulangBottomNavShellView` alignment and spacing refined; W02 `StartupLoadingFragment` `950ms` minimum reveal gate; shared `JulangApplication` singletons across `MainActivity`, `ReworkWeatherFragment`, `ReworkDiscoveryFragment`, and `LandmarkViewerFragment`; `MainActivity` `savedInstanceState` bottom-nav sync; `POST_NOTIFICATIONS` + `JulangNotificationManager`.
- **MapLibre 3D Landmarks, AI RAG & Consumer Screens**: Native OpenFreeMap buildings + bespoke `Nusantara3dLandmarksLayer` (`borobudur`, `prambanan`, `keraton_yogyakarta`, `gunung_padang`, `istiqlal`), 16 map markers + preview sheet + TTS; hybrid RAG AI (`backend/src/ai/llmClient.ts`, `/api/v1/ai/query`, `RemoteBackendAiProvider.java`) with worker-thread community enrichment (`"NEWEST"`) and release `GEMINI_API_KEY == ""`; guest public Community browsing (`listPublic`/`commentsPublic` + `/public/*` endpoints); `AccountProfileFragment` back button; scrubbed `landmark_catalog_v1.json` & removed dead `"mascot_floating"` setting.

## Verified Automated Results
- `python3 julang-rework/tools/svg_check.py assets/design/icons/src/`: **`49 / 49` PASS**
- `cd backend && npm run build && npm test`: **`66 / 66` PASS** across 5 suites (`0` failed, `0` skipped)
- `ANDROID_HOME=/home/fedora/Android/Sdk bash ./gradlew :app:testDebugUnitTest :app:assembleDebug :app:assembleRelease --console=plain`: **`BUILD SUCCESSFUL` in `30s`**, **`114 / 114` JVM unit tests PASS** (`0` failures, `0` errors, `0` skipped), `:app:lintVitalRelease` **PASS**, release `BuildConfig.GEMINI_API_KEY == ""` verified.
- `:app:lintDebug`: Timed out after `180s` inside `:app:lintAnalyzeDebug` under AGP/Java 25 (with `--no-daemon -Xmx4096m`) and was cancelled cleanly.
- `python3 feature-tools/ai/run_eval.py`: **`6 / 6` PASS**
- `gitleaks git --redact --no-banner -v .`: **`no leaks found`**
- Source checks: `0` `Toast.makeText` hits in `rework/`, `0` leaked strings (`Hot Wheels|Bukan Foto Asli|paket W0|W08 geometry`), `git log -1 --oneline` = `1923674`.
- Independent Read-Only Review (`research` subagent): **`VERDICT: PASS`** (noted 3 non-blocking minor remnants: `rw_ai_fragment.xml:105`, `rw_reviews_item_card.xml:22,38,51`, and `UiUtils.longToast(Context, int)`).

## Manual Hardware Verification Checklist (Hardware Detached During Session)
- [ ] W02 forest & hornbill startup reveal (`~950ms`) before onboarding/map without overlapping system bars
- [ ] Light / Dark mode switching in Settings + `bottomNav` active tab highlight sync after recreation
- [ ] MapLibre 3D landmarks (`Nusantara3dLandmarksLayer`), 16 markers, Place Preview Sheet, routing & Indonesian TTS
- [ ] Discover photos (`photo_*`), photo attribution modal, recognition flow, and Profile back navigation
- [ ] Guest public Community pagination, authenticated post/comment/delete flows
- [ ] AI queries (`Candi Prambanan`, obscure query, gibberish, coding/jailbreak refusal) + Snackbar anchoring
- [ ] `POST_NOTIFICATIONS` permission flow & Settings test notification
