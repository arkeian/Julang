# Julang Sulawesi — Character Bible & Motion Guide (`W02` — Reworked v2)

**Master Vector Reference**: `/home/fedora/Cofiles/Julang Rework Project/julang-color-v27.svg`
**Master SHA-256**: `e17e2f55747736e68db8513910ee23384511d75009b30bfd669654567e63e399` (preserved byte-identical)
**Editable Rig Source**: `assets/mascot/rig/julang_rig_master.svg` (`viewBox="100 65 1140 1265"`)
**Runtime Rig Asset**: `app/src/main/assets/rework/mascot/julang_rig_v1.json` (`schemaVersion: 2`)

## 1. Visual Proportions & Authentic Palette (`julang-color-v27.svg` 1:1 Fidelity)
Julang adalah burung rangkong Sulawesi muda bergaya vektor bersih (*Nusantara Canopy Craft* / Duolingo craft benchmark):
- **Keaslian Pose Siaga (`IDLE`)**: Tubuh, kepala, paruh, kantung tenggorokan, lipatan dada, ekor 3-helai, dan sayap terlipat identik 1:1 dengan `julang-color-v27.svg`. Sayap jauh **selalu tersembunyi di belakang dada** pada pose diam/siaga/berpikir/berbicara agar siluet perut navy tetap mulus.
- **Palet Resmi v27**:
  - Casque merah: `#F44F53` / `#DE414D`
  - Paruh & lipatan leher: `#FFCA3E` / `#F0A536` / `#CC6437` + `#7A2E2E`/`#E87C68` (rongga mulut saat terbuka `> 2°`)
  - Kepala & leher emas: `#F6C575` / `#FFE5AB` (+ rekonstruksi pangkal leher `neck_reconstructed_base` di bawah `clip_body`)
  - Sian mata & tenggorokan: `#43BFD7` / `#2FA6C3`
  - Navy tubuh & sayap: `#243448` / `#344F6B` / `#466D88` / `#628EA7` (depan) dan `#2B4159` / `#395B74` / `#517A92` (sayap jauh saat terbang/merayakan)
  - Ekor & kaki: `#BED3DF` / `#D2E1EB` / `#E5EEF4` / `#62859D` dan `#7D99A9` / `#6C879B` / `#4D687D`

## 2. Morphable Feathered Wing Rig (`v2`) & Eye Acting
Alih-alih memutar sayap terlipat kaku seperti sirip geometris, rig v2 memakai **kurva kubik Bezier ber-topologi identik (`19` titik per tier)** pada:
- `near_up` <-> `near_mid` <-> `near_down` (sayap depan membulat berujung bulu halus di bahu belakang `(736, 710)`)
- `far_up` <-> `far_mid` <-> `far_down` (sayap jauh terangkat halus dari bahu atas `(672, 605)`)
- `wave_a` <-> `wave_b` (lambaian hangat dari bahu kanan `(742, 704)`)

Ekspresi mata menggunakan `eye_white` + `clip_eye_white` dengan garis kelopak bulat `#243448` (`stroke-linecap="round"`):
- `OPEN`: pupil & kilau putih bebas melirik
- `BLINK` / `REST`: lengkung bulu mata menutup tenang (`◡`)
- `HAPPY_ARC`: lengkung senyum hangat (`^`) pada `WELCOME`, `WAVE`, `CELEBRATE`
- `CURIOUS`: pupil melirik + kelopak atas miring & alis halus `#B87E2A` pada `THINK` / `REASSURE`

## 3. State Catalog & Visual Previews
- [mascot_poses_sheet.png](file:///home/fedora/Cofiles/Julang%20Rework%20Project/.julang-worktrees-Julang/W02/docs/julang/packages/W02/previews/mascot_poses_sheet.png): 12 pose berpersendian penuh
- [mascot_fly_filmstrip.png](file:///home/fedora/Cofiles/Julang%20Rework%20Project/.julang-worktrees-Julang/W02/docs/julang/packages/W02/previews/mascot_fly_filmstrip.png): 8 frame berurutan terbang menghadap kanan (siklus kepakan penuh)
- [startup_scene_frames.png](file:///home/fedora/Cofiles/Julang%20Rework%20Project/.julang-worktrees-Julang/W02/docs/julang/packages/W02/previews/startup_scene_frames.png): pemandangan paralaks `#009353` Candi Prambanan, Meru Bali, palem, beringin, & monstera
- [companion_variants.png](file:///home/fedora/Cofiles/Julang%20Rework%20Project/.julang-worktrees-Julang/W02/docs/julang/packages/W02/previews/companion_variants.png): potret setengah badan pendamping AI bulat (kanan/kiri/tema gelap/kontras tinggi)
