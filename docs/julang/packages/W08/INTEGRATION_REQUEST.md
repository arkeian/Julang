# W08 Integration Request (Shell, Map/Discover, Backend Server)

No shared host shell navigation graph or backend `server.ts` entrypoint was modified by W08 directly, keeping integration bounded and safe for parallel coordinator assembly.

## 1. Backend Registrar Mount (`backend/src/server.ts`)

Mount the W08 assets module alongside existing domain modules:

```ts
import { assetsRegistrar } from "./assets/routes";

// Inside main() / createApp registrars array:
registrars: [
  placesRegistrar({ ... }),
  communityRegistrar({ ... }),
  assetsRegistrar({ config }),
]
```

Exposed routes under `/api/v1/assets`:
- `GET /api/v1/assets/packs` (supports optional `?placeId=<id>` filter)
- `GET /api/v1/assets/packs/:packId/download` (supports full `200 OK` download and `Range: bytes=<start>-<end>` `206 Partial Content` resume with `ETag` + `X-Content-Sha256`)

## 2. Android Navigation Routes (`MainActivity` / Navigation Graph)

Wire two standalone reworked Fragments using existing `placeId` arguments:
1. **`LandmarkViewerFragment.newInstance(placeId)`** (`com.example.julang.rework.landmarks.LandmarkViewerFragment`)
   - Launch from `ReworkDiscoveryFragment` / `ReworkMapFragment` detail CTA (*"Jelajahi Adegan 3D"*) passing `placeId = "borobudur"`.
   - Includes a secondary button hook to open `AssetPacksFragment`.
2. **`AssetPacksFragment.newInstance()`** (`com.example.julang.rework.downloads.AssetPacksFragment`)
   - Accessible from Profile/Offline Packs settings or `LandmarkViewerFragment`.
   - Manages offline download/pause/resume/cancel/delete inside `requireContext().getFilesDir()/rework_packs`.

## 3. Verification After Coordinator Wiring

1. Navigate from `borobudur` place detail to `LandmarkViewerFragment` on API 24 and API 35 emulators; verify horizontal swipe across all 4 cardinal angles, hotspot taps, talkback labels, and reduced-motion switching.
2. Exercise Wi-Fi-only toggle + mid-download pause + HTTP `Range` resume against local backend `GET /api/v1/assets/packs/borobudur_3d_pack/download`.
