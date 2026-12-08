# Julang Risk Register

Last updated: 2026-12-08 (W00)

| ID | Description | Impact / Likelihood | Owner | Mitigation | Trigger | Verification | Status |
|---|---|---|---|---|---|---|---|
| RSK-01 | Missing master mascot `julang-color-v27.svg` blocks authentic hornbill rigging in W02 | High / Realized | Owner + W02 | Keep W02 blocked until owner supplies verified `julang-color-v27.svg` matching SHA-256 `e17e2f...` (`[C001]`, `[B022]`) | W02 dependency readiness | `manage.py doctor` input check | **OPEN (BLOCKER for W02)** |
| RSK-02 | Missing original `.zip` archives prevent archive-level SHA-256 re-verification | Medium / Realized | Owner + W00 | Extracted trees (`Julang/`, `its-now-main/`) audited directly; record blocker honestly without fabricating hashes | Archive audit | `SOURCE_AUDIT.md` | **OPEN (RECORDED)** |
| RSK-03 | Unconfirmed license/redistribution rights for Julang baseline & 16 Wikimedia Commons photos | High / High | Owner + W09 | Preserve `CREDITS.md`; require owner license confirmation & per-file Commons audit before Play release (`[B023]`, `[REL004]`) | Release packet review | Legal/rights gate | **OPEN** |
| RSK-04 | Emulator AVD, `inkscape`, `blender`, `osv-scanner`, `semgrep`, `MobSF` absent on host | High / Realized | Coordinator + W09 | Do not fake device/security passes; mark device/3D/scanner checks `BLOCKED` until provisioned | Device/visual/security gates | `toolchain.py` + ADB/AVD check | **OPEN** |
| RSK-05 | `gitleaks dir` flags ML Kit binary `.tflite` model inside `app/build/` after build | Low / Realized | W00 + W09 | Scan tracked/source files separately (`gitleaks git`) and document exact binary false-positive path without blanket suppressions | Post-build `verify.py --secrets` | `gitleaks dir` vs `gitleaks git` | **MITIGATED (DOCUMENTED)** |
| RSK-06 | Legacy `BuildConfig.GEMINI_API_KEY` or `AppPrefs` could ship secrets in release APK | High / Medium | W00 + W07 | Release buildType forces `GEMINI_API_KEY` to `""`; route shared remote AI through W03/W07 backend | Release build audit | `app/build.gradle.kts` inspection | **MITIGATED (W00)** |
| RSK-07 | ITS Now backend lacks tests, uses fail-open `JWT_SECRET`, and echoes `data:` URI uploads | High / High | W03 + W06 | W03 builds fail-closed config, auth middleware, rate limits, and unit/contract tests; W05/W06 validate media & inputs | Backend implementation | Backend test suite | **OPEN (ASSIGNED W03/W05/W06)** |
| RSK-08 | `#009353` brand green fails WCAG AA 4.5:1 with white small text (~3.92:1) | Medium / High | W01 | Lock `#009353` to environmental/hero anchor; require `#007A45` (5.37:1) or dark ink on interactive controls | Contrast unit tests | `DesignTokenContract.ContrastMath` | **MITIGATED (ADR-003)** |
