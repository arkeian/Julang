# W08 Test and Evidence Summary

**Date:** 2026-12-09
**Scope:** Landmark prerendered scene pipeline, native panorama viewer & hotspot controls, resumable SHA-256 asset pack manager, and backend `/api/v1/assets` delivery module.

## Executed Checks & Exact Results

1. **Asset Pipeline & Contact Sheet (`python3 feature-tools/landmarks/render_landmark_views.py`)**:
   - Generated 4 `960x540` PNG angles (`borobudur_{north,east,south,west}.png`) under `assets/landmarks/borobudur/` and mirrored into `app/src/main/assets/rework/landmarks/`.
   - Generated `docs/julang/packages/W08/previews/borobudur_contact_sheet.png` (visually inspected via `read_file`).
   - Built `assets/downloads/packs/borobudur_v1.pack.zip` (`61,250` bytes, `sha256: c40ea9f244febbc4887eb4ef45c9e9e4192f15de85c25ad00e228364fd19fc39`).
   - Note: `/usr/bin/blender` is absent on host; `blender_borobudur_scene.py` provides the Blender 4.x Python generator alongside deterministic software renderer `render_landmark_views.py`.

2. **Backend TypeScript Build & Tests (`cd backend && npm run build && npm test`)**:
   - Exit `0`: **`63 / 63` tests passed**, `5` suites, `0` failed, `0` skipped.
   - Includes `test/assets/assets.test.ts` verifying `GET /api/v1/assets/packs` filtering, `200 OK` full pack SHA-256 verification, `206 Partial Content` multi-chunk byte-range reassembly, `416` out-of-bounds Range rejection, `400` path-traversal packId rejection, and `404` unknown pack rejection.

3. **Android Debug Build, Lint & JUnit (`ANDROID_HOME=/home/fedora/Android/Sdk bash ./gradlew :app:assembleDebug :app:lintDebug :app:testDebugUnitTest --console=plain`)**:
   - Exit `0` (`BUILD SUCCESSFUL in 1m 48s`).
   - **JUnit Total:** **`102 / 102` tests passed** across 37 suites (`0` failures, `0` errors, `0` skipped), including:
     - `LandmarkViewerAndCapabilityTest` (`2` tests): `landmark_catalog_v1.json` 4 cardinal views, 8 hotspots, `"ILLUSTRATIVE_3D_RECONSTRUCTION"`, and `LandmarkCapabilityChecker` heap/low-RAM/missing-pack tiers.
     - `PackArchiveVerifierAndDownloadTest` (`3` tests): real `borobudur_v1.pack.zip` SHA-256 verification + extraction, tampered hash (`CHECKSUM_MISMATCH`), zip-slip (`PATH_TRAVERSAL`), zip-bomb (`ARCHIVE_BOMB_ENTRIES`), Wi-Fi-only gating (`WAITING_WIFI`), storage headroom (`INSUFFICIENT_STORAGE`), mid-download pause, HTTP Range resume to `INSTALLED`, delete, and cancel.
   - **Android Lint (`lint-results-debug.sarif`)**: Global `0` errors (`444` legacy warnings); **`0` issues (`0` errors, `0` warnings) across W08 packages/resources** (`landmarks`, `downloads`, `rw_landmarks_*`, `rw_downloads_*`).

4. **Secret Scan (`gitleaks dir --redact --no-banner`)**:
   - Exit `0` across all 10 source/test/doc/asset directories (`0` leaks).

## Blocked / Unrun Evidence

- **`3D006`**: Headless Blender binary not present on workstation.
- **`3D012` / `3D020`**: Live device/emulator UI tests (TalkBack, rotation, Wi-Fi toggle end-to-end against localhost, low-RAM device texture limits) and host shell navigation integration remain blocked pending emulator/device harness and coordinator integration.
