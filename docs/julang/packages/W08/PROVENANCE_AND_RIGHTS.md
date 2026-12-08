# W08 Provenance, Rights & Reconstruction Disclosure

- **Scope:** `[3D005]`, `[3D006]`, `[3D007]`, `[3D008]`, `[3D009]`, `[3D021]`

## 1. Original Authored Pipeline & Ownership

Every visual and structural 3D artifact in W08 was authored from scratch for Julang without scraping third-party 3D marketplaces, proprietary photogrammetry, or unlicensed stock meshes:

- **Reproducible 3D Scene Builder (`feature-tools/landmarks/blender_borobudur_scene.py`)**: Procedural headless Blender 4.x Python generator creating a 6-tier terraced pyramid plinth, central Bell Stupa silhouette, surrounding perforated dagoba grid, limestone material shaders, warm golden-hour Nusantara directional lighting, and 4 cardinal cameras (`North 0°`, `East 90°`, `South 180°`, `West 270°`).
- **Pure-Python Deterministic Z-Buffer Renderer (`feature-tools/landmarks/render_landmark_views.py`)**: Renders the exact same triangle geometry offline (using `numpy` + `Pillow` where Blender GUI/headless binary is absent on CI/build hosts) to four `960x540` RGB PNGs, produces `docs/julang/packages/W08/previews/borobudur_contact_sheet.png`, calculates exact `SHA-256` digests, emits `landmark_catalog_v1.json` and `pack_catalog_v1.json`, and builds `assets/downloads/packs/borobudur_v1.pack.zip` (`61,250` bytes).

## 2. Classification & Accuracy Disclosure (`[3D009]`)

- **Classification Token:** `"ILLUSTRATIVE_3D_RECONSTRUCTION"`
- **User-Facing Notice:** `LandmarkViewerFragment` visibly displays `@string/rw_landmarks_badge_illustrative` (*"Rekonstruksi 3D Ilustratif"*) alongside provenance details in Indonesian (`@string/rw_landmarks_provenance_note`), explicitly informing users that the scene is an educational artistic reconstruction rather than an exact LiDAR/heritage survey.
- **License & Attribution:** `CC-BY-4.0 (Julang Original Reconstruction)` — attributed to `"Julang Cultural Studio · Rekonstruksi Ilustratif"`.
- **Coordinate System:** Right-handed Y-up meters (`"RIGHT_HANDED_Y_UP_METERS"`), matching both Blender export conventions and normalized `[0..1]` projected hotspot anchors (`xRatio`, `yRatio`).

## 3. Environment Note on Blender Binary

The Linux build workstation does not have `/usr/bin/blender` installed (`which blender` exited non-zero), so rendered PNGs and `borobudur_v1.pack.zip` were generated deterministically from the triangle mesh via `render_landmark_views.py`. When Blender 4.x is installed on a workstation, `blender --background --python feature-tools/landmarks/blender_borobudur_scene.py` generates the corresponding `.blend` / glTF master scene directly from the same stepped-monument dimensions.
