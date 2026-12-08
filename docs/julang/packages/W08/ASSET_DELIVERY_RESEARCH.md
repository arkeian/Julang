# W08 Asset Delivery & Packaging Research

- **Scope:** `[3D022]`, `[PER001]`, `[PER002]`
- **Date:** 2026-12-09

## 1. Google Play App Bundle vs. Play Asset Delivery vs. Self-Hosted Range Packs

| Mechanism | Strengths | Limits / Why Julang Uses Hybrid Model |
| :--- | :--- | :--- |
| **Base AAB (`app/src/main/assets`)** | Offline out of the box, verified by Google Play signature, zero extra HTTP roundtrips. | Must keep compressed base download lean (`[PER001]` / `[PER002]`, avoiding multi-megabyte raw texture bloat in base APK). |
| **Play Asset Delivery (`install-time` / `fast-follow` / `on-demand`)** | Integrates directly with Play Core `AssetPackManager`, automatic patch delta updates, up to 1 GiB packs. | Requires live Play Store publishing track (`internal` / `closed` / `production`) and `com.google.android.play:asset-delivery` SDK; cannot be tested end-to-end inside offline debug APK / sandboxed debug builds. |
| **Julang Versioned Pack Endpoint (`/api/v1/assets`)** | Works cleanly in local debug APKs, staging servers, and offline-capable cache storage; supports HTTP `Range` resumable download (`206 Partial Content`) and pre-unpack `SHA-256` verification + zip-slip/zip-bomb defense (`PackArchiveVerifier`). | Requires explicit Play Asset Delivery module integration if packs grow past 50–150 MiB before Play Store production release. |

## 2. Julang W08 Decision

1. **Compact In-App Preview Bundle:** Base app bundles only the lightweight 4-view 960x540 Borobudur illustration set (`~60 KiB` total in `app/src/main/assets/rework/landmarks/`) + `landmark_catalog_v1.json` + `pack_catalog_v1.json`, keeping base APK size flat while preserving immediate offline functionality (`LandmarkViewerFragment`).
2. **Downloadable Pack Lifecycle (`AssetPackDownloadManager` + `PackArchiveVerifier`):** Future and optional multi-landmark 3D packs ship as signed/checksummed `.pack.zip` archives served via `/api/v1/assets/packs` and `/api/v1/assets/packs/:packId/download` with:
   - `Accept-Ranges: bytes` + `206 Partial Content` resumable `.part` downloads,
   - Wi-Fi-only gating (`WAITING_WIFI` when unmetered is required),
   - Pre-flight storage headroom enforcement (`2x archive + 2 MiB`),
   - Mandatory full-archive `SHA-256` comparison, canonical path confinement (`PATH_TRAVERSAL`), symlink rejection (`SYMLINK_REJECTED`), and entry/byte caps (`MAX_ENTRIES = 64`, `MAX_UNCOMPRESSED_BYTES = 64 MiB`) prior to atomic directory swap.
3. **Play Asset Delivery Upgrade Path:** `AssetPackDownloadManager.Transport` isolates network transport from UI state so Play Feature / Asset Delivery can be plugged in behind the same `PackState` contract before Google Play track promotion.
