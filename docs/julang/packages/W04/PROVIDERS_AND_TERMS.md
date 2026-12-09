# Register Penyedia Data, Ketentuan Penggunaan, Atribusi & Fallback — W04

Tanggal: 2026-12-08
Cakupan: `[MAP004]`, `[MAP006]`, `[MAP008]`, `[MAP010]`, `[MAP013]`, `[MAP014]`, `[WTH001]`, `[WTH010]`, `[WTH013]`

## 1. Peta Dasar & Rendering (`[MAP004]`, `[MAP006]`, `[MAP007]`, `[MAP008]`)

| Komponen | Versi / Endpoint | Lisensi & Ketentuan | Atribusi Wajib (Tidak Boleh Ditutupi) | Fallback & Mitigasi |
|---|---|---|---|---|
| **MapLibre Native Android** | `org.maplibre.gl:android-sdk-opengl:13.7.1` | BSD-2-Clause (tanpa API key berbayar / tanpa ketergantungan Google Maps SDK) | Dipertahankan di UI bawah peta | Jika gaya daring gagal dimuat, tetap tampilkan daftar tempat & kontrol aksesibel (`[MAP003]`) |
| **OpenFreeMap** | `https://tiles.openfreemap.org/styles/liberty` (terang/kontras) & `.../dark` (gelap) | Layanan ubin vektor publik gratis tanpa API key; hindari unduhan massal/scraping tile | `© OpenStreetMap contributors · OpenFreeMap` | Mode peta disederhanakan (`simplifiedMapStyle`) mengurangi lapisan dekoratif; daftar destinasi lokal tetap tersedia luring |
| **OpenStreetMap (OSM)** | Data dasar OpenFreeMap & OSRM | ODbL 1.0 (Open Data Commons Open Database License) | `© OpenStreetMap contributors` wajib selalu terlihat di setiap status peta | Teks atribusi terpisah dari kontrol bawah agar tidak tertutup tombol atau lembar |
| **EOX Terrain Light** | `https://tiles.maps.eox.at/wmts/1.0.0/terrain-light_3857/default/g/{z}/{y}/{x}.jpg` | Data OSM dan sumber lain, rendering EOX; atribusi wajib | `© OpenStreetMap contributors · EOX` | Mode raster opsional; jika ubin gagal dimuat, pengguna tetap dapat kembali ke Peta Standar |
| **Esri World Imagery (Satelit Hybrid)** | `https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}` | Citra satelit Esri/Maxar; atribusi wajib | `Imagery © Esri, Maxar, Earthstar Geographics, and the GIS User Community` | Mode Satelit Hybrid memakai label/jalan OpenFreeMap di atas citra; kembali ke Peta Standar bila tidak tersedia |

## 2. Pencarian Tempat & Geocoding (`[MAP009]`, `[MAP010]`, `[MAP011]`)

- **Kebijakan Nominatim Publik (`[MAP010]`)**: Nominatim publik (`nominatim.openstreetmap.org`) **melarang** *keystroke-by-keystroke autocomplete*, permintaan massal, dan penggunaan tanpa `User-Agent` yang valid (batas keras maks 1 permintaan/detik untuk geocoding langsung sesekali). Oleh karena itu, **Julang W04 TIDAK memanggil Nominatim publik untuk pencarian ketik langsung**.
- **Implementasi Patuh**: `CanonicalPlaceSearchEngine` mencari secara lokal di atas sumber `PlaceCatalogSource` berbasis kontrak kanonis `PlaceRef` (`LegacyCulturePlaceAdapter` dari `assets/culture_places.json` dan/atau direktori W05 saat terintegrasi). Tidak ada direktori tempat persisten duplikat (`[MAP011]`).
- **Pencarian Lokasi Eksplisit**: `LocationSearchService` hanya memanggil Nominatim setelah pengguna menekan tombol cari (bukan autocomplete per ketikan), memakai `User-Agent` aplikasi, jarak minimal 1,1 detik antarpanggilan, cache per kueri, dan atribusi OSM tetap terlihat. Hasil lokal tetap tampil lebih dahulu dan pencarian daring gagal dengan pesan luring yang jelas.
- **Opsi Masa Depan**: Jika pencarian alamat penuh diperlukan dalam skala besar di W09+, gunakan layanan self-hosted (Photon/Pelias) atau backend proxy tercache dengan batas laju eksplisit.

## 3. Routing & Navigasi (`[MAP012]`, `[MAP013]`, `[MAP014]`)

| Profil UI | Endpoint OSRM FOSSGIS | Parameter | Kejujuran Profil & Catatan Ketidakpastian | Fallback |
|---|---|---|---|---|
| `CAR` (Mobil) | `https://routing.openstreetmap.de/routed-car/route/v1/driving/` | `overview=full&geometries=geojson&steps=true&alternatives=2` | Profil resmi `car` FOSSGIS | Menampilkan kesalahan ramah jika OSRM gagal/luring |
| `MOTOR_CAR_APPROX` (Motor - perkiraan) | `https://routing.openstreetmap.de/routed-car/route/v1/driving/` | Sama + `&exclude=toll` | **Tidak pernah dilabeli sebagai rute motor murni.** Catatan wajib: perkiraan berbasis profil mobil dengan `exclude=toll` | Bila server menolak `exclude=toll`, ulangi tanpa `exclude=toll` dan tandai `fallback = true` + peringatan jelas bahwa rute dapat melewati jalan tol |
| `FOOT` (Jalan Kaki) | `https://routing.openstreetmap.de/routed-foot/route/v1/foot/` | `overview=full&geometries=geojson&steps=true` | Profil `foot` resmi | Menangani rute tidak ditemukan atau koordinat tidak valid tanpa crash |

- **Batas Kecepatan Jalan (`[MAP014]`)**: Julang **tidak mengarang** batas kecepatan. Batas kecepatan hanya boleh ditampilkan bila tersedia dari anotasi data OSM berizin yang valid; jika tidak tersedia, UI tidak menampilkan angka batas kecepatan palsu dan menyatakan ketidakpastian.
- **Keselamatan Navigasi (`[MAP019]`, `[MAP020]`)**: Maskot dekoratif ditekan saat navigasi aktif (`NavigationSessionController.shouldSuppressDecorativeMascot() == true`), dan opsi audio (`MUTE`, `ESSENTIAL_ALERTS`, `FULL_GUIDANCE`) serta haptik mengikuti preferensi pengguna.

## 4. Cuaca & Peringatan Resmi (`[WTH001]`, `[WTH010]`, `[WTH013]`)

| Penyedia | Endpoint / Format | Lisensi & Ketentuan | Minimasi Privasi Koordinat (`[WTH010]`) | Pemisahan & Fallback |
|---|---|---|---|---|
| **Open-Meteo** | `https://api.open-meteo.com/v1/forecast` | CC BY 4.0 untuk penggunaan non-komersial (wajib atribusi `Open-Meteo`); komersial memerlukan paket berbayar | `CoordinatePrivacyMinimizer` membulatkan lintang/bujur menjadi **2 desimal (~1,1 km)** sebelum permintaan cuaca | Cache lokal (`WeatherCacheStore`) dengan batas kesegaran eksplisit (`30 menit`); data kadaluarsa ditandai `STALE` dan tidak pernah disebut "terkini" |
| **BMKG Indonesia** | Adapter JSON peringatan resmi (`data.bmkg.go.id` / feed publik BMKG) | Data resmi pemerintah Indonesia; wajib atribusi `BMKG` dan tautan sumber aman `https://` (`ContractIds.requireSafeUri`) | Menggunakan wilayah administratif / koordinat terbulatkan 2 desimal | `BmkgWarningParser` terhubung sebagai *seam* peringatan resmi (`WeatherSnapshot.Kind.WARNING`); jika tidak tersedia/gagal, aplikasi tetap berjalan dengan Open-Meteo + catatan mengacu ke situs resmi BMKG |

- **Kejujuran Observasi vs Prakiraan (`[WTH002]`, `[WTH006]`)**: `OpenMeteoParser` memisahkan `Kind.OBSERVATION` (blok `current` pada waktu terbit model) dari `Kind.FORECAST` (`hourly`/`daily`), sedangkan peringatan BMKG berjenis `Kind.WARNING`. Ringkasan selalu menyatakan bahwa prakiraan bersifat indikatif, bukan jaminan cuaca.
