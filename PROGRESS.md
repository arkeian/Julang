# Julang — Progress & Verification Summary (Beta 1.0 Hardware QA Verified)

Updated: 2026-12-09
Current Git Head: `b527bf0 (HEAD -> julang/rework-integration) Julang v0.1.1-beta` (all Beta 1.0 work persisted uncommitted in workspace; zero automated commits performed)
Remote `origin/main`: `00b931e` (`dd561a9 bug fixed`, `00b931e add AI`) fetched cleanly without overwriting uncommitted local work.

## Summary of Changes
- **Design System, Typography & Toast/Navigation Chrome**: Neutral slate light/dark tokens, `sans-serif` UI copy paired with `@font/quicksand_bold` headlines, `49+` custom `24x24` SVGs, `JulangToastOverlay` (zero runtime stock `Toast.makeText` calls), arched `JulangBottomNavShellView` with emerald center AI orb, and custom branded Theme & Language `BottomSheetDialog` pickers.
- **Map Right-Side Collapsible Controls & Circle-Clipped Hornbill Portal**: Unified all Map action controls + circular `JulangMascotView` portal on the right thumb edge (`Layers` / `Close` collapsible drawer for `3D`, `Compass`, `Place List`), oval `ViewOutlineProvider` dynamic clipping, soft uniform circular shadow (`clipChildren="false"`, `clipToPadding="false"`, `elevation="4dp"`), and tuned bust framing (`zoom = 1.32f`, full beak clearance).
- **Auth Thread-Safety, Community Parity, Sensors & 6-Language Localization**:
  - Marshaled `onPreferencesChanged` to `Looper.getMainLooper()` in `SettingsFragment`, `ReworkMapFragment`, `ReworkWeatherFragment`, and `JulangComponentShowcaseFragment`, and hardened `AccountSignInFragment.runAsync`.
  - Enabled 3-provider Sign-In (`Email`, `Google`, `Facebook`), full ITS Now Community parity (5 backend sorts, equal-height `Foto`/`Stiker` composer controls, single bottom underlined `"panduan komunitas"` checkbox, overflow menus, public guest feed), and crying mascot deletion confirmation.
  - Added `SystemAccessibilitySnapshot`, `ConnectivityMonitor`, `StepActivityTracker`, `JulangVoiceSearchHelper`, `TYPE_ROTATION_VECTOR` compass, barometer calibration, and 6 complete locales (`in`, `en`, `ms`, `es`, `fr`, `nl`) with first-launch selector.

## Verified Automated Results
- `cd backend && npm run build && npm test`: **`66 / 66` PASS** across 5 suites (`0` failed, `0` skipped)
- `ANDROID_HOME=/home/fedora/Android/Sdk bash gradlew :app:testDebugUnitTest :app:assembleDebug :app:assembleRelease --console=plain`: **`BUILD SUCCESSFUL` in `7s`**, **`118 / 118` JUnit unit tests PASS** (`0` failures, `0` errors, `0` skipped), `:app:lintVitalRelease` **PASS**
- `python3 feature-tools/ai/run_eval.py`: **`6 / 6` PASS**
- `gitleaks detect --source . --no-banner`: **`no leaks found`** (5 commits scanned)
- Source checks: **`0` runtime `Toast.makeText` calls** in `app/src/main/java/`

## Live Hardware QA (`RRGL902HB0R` / Samsung `SM_S741B`)
- Installed and exercised full app journeys against live local Node backend (`0` `FATAL EXCEPTION` / ANR lines across 19,579 logcat lines).
- Re-verified zoomed Map orb shadow & hornbill clipping, right-side drawer expansion, live account registration/logout/login, Diskusi composer attachments & checkbox, custom Theme/Language sheets, full English Settings (`"Guest Mode"`), Dark Mode, and Sensors diagnostics.
- Independent Unbiased Visual Auditor (`research` subagent): **`VERDICT: PASS` (8.9 / 10)**.

## Incoming Remote GitHub Diff (`b527bf0..00b931e`)
- Fetched `origin/main` (`dd561a9` `bug fixed` + `00b931e` `add AI`: 16 files, `+1363 / -35`).
- Fast-forward was skipped cleanly to protect `6` overlapping uncommitted local files (`AndroidManifest.xml`, `MainActivity.java`, `ReworkMapFragment.java`, `SettingsFragment.java`, `rw_map_fragment.xml`, `rw_map_strings.xml`). Full diff saved to `scratch/remote_incoming_diff.patch` for manual review after committing Beta 1.0.
