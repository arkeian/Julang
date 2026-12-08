# Animation Architecture Decision Record (`W02` — `[C007]`, `[L001]`–`[L012]`)

## 1. Perbandingan Pendekatan: Lottie/Hybrid vs Morphable Native Android Canvas Vector Rig

`feature-tools/mascot/build_mascot_assets.py` menghasilkan dua artefak nyata yang sebanding:
1. **Lottie Prototype (`assets/mascot/lottie/julang_idle_prototype.json` & `julang_fly_prototype.json`)**: Format Lottie `5.7.4` 60fps.
2. **Morphable Procedural Native Canvas Vector Rig (`julang_rig_v1.json` schema `v2` + `JulangMascotView`)**: Merender seluruh path kubik Bezier `julang-color-v27.svg` + melakukan **interpolasi kubik Bezier per-simpul (`19` titik x 3 tier)** di atas `android.graphics.Canvas` dengan alokasi memori nol per frame (`Path.rewind()` + `cubicTo(...)` ke `Path` yang sudah dialokasikan di awal).

| Kriteria Evaluasi | Lottie / Native Hybrid (`lottie-android`) | Morphable Native Canvas Rig (Dipilih) |
|---|---|---|
| **Ketergantungan Gradle & APK** | Memerlukan dependensi `com.airbnb.android:lottie` via `INTEGRATION_REQUEST.md`. | **Nol dependensi baru** (100% Android `Canvas`, `Path`, `Matrix`, + Gson). |
| **Fidelity & Deformasi Sayap (`[C005]`, `[C011]`)** | Rotasi kaku membuat pangkal sayap menonjol keluar dari dada. | **Morphing simpul kubik Bezier** (`near_up`/`mid`/`down`, `far_up`/`mid`/`down`, `wave_a`/`b`) menghasilkan lentur bulu sayap halus tanpa tonjolan bahu. |
| **State Blending Mid-Animasi (`[C014]`)** | Terjadi *snap* antar file JSON atau perlu komposisi kompleks. | `MascotStateMachine` mengevaluasi pose asal & tujuan dan memadukan seluruh sudut + fase morph dengan *smoothstep*. |
| **Alokasi Per Frame & Reduced Motion (`[C017]`–`[C019]`)** | Traversal JSON layer pada setiap tick. | **Nol alokasi di `onDraw()`**; `ValueAnimator` berhenti seketika saat detached/offscreen/lowPower/reducedMotion. |

## 2. Arsitektur Nusantara Startup Scene (`[L001]`–`[L012]`)
- `assets/startup/scene/startup_parallax_layers.svg` dan `app/src/main/assets/rework/startup/startup_scene_v1.json` dibangun dari satu sumber kebenaran di `build_mascot_assets.py`.
- `JulangStartupSceneView` mengkompilasi keempat lapisan (`distant`: Merapi + Prambanan + Meru/Candi Bentar; `midground`: bukit hutan + palem melengkung; `edgeTrees`: beringin & sulur liana kiri/kanan; `foreground`: monstera, pakis, talas, dan *bottom scrim* `#002613`) sekali saat inisialisasi.
- Maskot Julang mengarah ke kanan (`facingRight = true`), mengepak di tengah horizontal (`birdXRatio = 0.5f`), sementara lanskap bergulir dari kanan ke kiri seiring progres nyata `StartupCoordinator`.
