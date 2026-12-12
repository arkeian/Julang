# Julang: Aplikasi Peta dan Navigasi Cerdas 3D berbasis AI untuk Pengenalan Budaya Daerah dengan Integrasi Perkiraan Cuaca dan Ruang Diskusi untuk Berbagi Informasi mengenai Destinasi Sekitar

<p align="center">
  <img src="assets/mascot/rig/julang_rig_master.svg" alt="Julang Mascot" width="200" />
</p>

<p align="center">
  <a href="https://developer.android.com/"><img src="https://img.shields.io/badge/Mobile-Android%20(Java)-3DDC84?style=flat-square&logo=android&logoColor=white" alt="Android Java" /></a>
  <a href="https://m3.material.io/"><img src="https://img.shields.io/badge/UI-Material%203-6750A4?style=flat-square&logo=materialdesign&logoColor=white" alt="Material 3" /></a>
  <a href="https://maplibre.org/"><img src="https://img.shields.io/badge/Maps%203D-MapLibre-396CB2?style=flat-square&logo=maplibre&logoColor=white" alt="MapLibre" /></a>
  <a href="https://expressjs.com/"><img src="https://img.shields.io/badge/Backend-Express%20%2B%20TS-3178C6?style=flat-square&logo=typescript&logoColor=white" alt="Express + TypeScript" /></a>
  <br />
  <a href="https://www.sqlite.org/"><img src="https://img.shields.io/badge/Database-SQLite-003B57?style=flat-square&logo=sqlite&logoColor=white" alt="SQLite" /></a>
  <a href="https://ai.google.dev/"><img src="https://img.shields.io/badge/AI-Google%20Gemini-8E75B2?style=flat-square&logo=googlegemini&logoColor=white" alt="Google Gemini" /></a>
  <a href="https://developers.google.com/ml-kit"><img src="https://img.shields.io/badge/On--Device%20ML-ML%20Kit-4285F4?style=flat-square&logo=google&logoColor=white" alt="Google ML Kit" /></a>
  <a href="https://open-meteo.com/"><img src="https://img.shields.io/badge/Weather-Open--Meteo-F59E0B?style=flat-square" alt="Open-Meteo" /></a>
  <a href="https://project-osrm.org/"><img src="https://img.shields.io/badge/Routing-OSRM%20(OSM)-7EBC6F?style=flat-square&logo=openstreetmap&logoColor=white" alt="OSRM OpenStreetMap" /></a>
</p>

---

Proyek Final — **Kelompok 12**

| Anggota | NIM |
|---|---|
| Muhammad Rakha Hananditya Rauf | 5027241015 |
| Ahmad Wildan Fawwaz | 5027241001 |
| Abiyyu Raihan Putra Wikanto | 5027241042 |

---

## 1. Ringkasan aplikasi

Julang adalah aplikasi Android berbahasa **Java** (XML Views + Material 3) yang menggabungkan:

- **Peta 3D** MapLibre + OpenFreeMap dengan bangunan ekstrusi, tilt, rotasi, marker budaya, dan rute.
- **Lima sensor**: kamera, peta, GPS, kompas (accelerometer + magnetometer), dan sensor ketinggian (barometer + fallback altitude GPS).
- **AI pengenalan budaya**: Gemini API (opsional) dengan fallback **ML Kit on-device**, sehingga aplikasi tetap bisa dipakai tanpa API key.
- **Cuaca**: Open-Meteo tanpa API key (saat ini, per jam, 7 hari, cache offline).
- **Ruang diskusi** per destinasi: SQLite lokal secara default, otomatis Firebase Realtime Database jika `google-services.json` tersedia.
- **Navigasi** OSRM: garis rute, jarak, estimasi waktu, daftar belokan, HUD navigasi, dan simulasi perjalanan.
- **Katalog 16 destinasi budaya** di Indonesia, termasuk kawasan sekitar Surabaya untuk demo di kampus.

Tidak ada API key yang wajib diisi untuk menjalankan fitur inti. Peta, cuaca, dan AI on-device tetap berjalan tanpa key. Gemini dan Firebase bersifat opsional.

---

## 2. Persyaratan

- Android Studio versi terbaru yang mendukung **AGP 9.3.3 / compileSdk 37**.
- Android SDK Platform **37** dan Build Tools yang sesuai.
- JDK yang kompatibel dengan Gradle 9.5 (project memakai konfigurasi daemon JVM dari template Gradle awal).
- Perangkat Android **minSdk 24** atau emulator API 24+.
- Internet untuk memuat tile peta, cuaca, rute, dan Gemini.

Project ini menggunakan config Gradle dari template awal, dengan nama project, package, dan isi aplikasi yang sudah diubah menjadi **Julang**.

---

## 3. Cara membuka dan menjalankan

1. Buka Android Studio.
2. Pilih **Open** dan arahkan ke folder project Julang yang sudah kamu simpan di komputermu.
3. Tunggu Gradle Sync selesai.
4. Pastikan device/emulator muncul di device selector.
5. Klik **Run** atau tekan `Shift + F10`.

Atau lewat terminal:

```powershell
cd path\to\Julang
.\gradlew.bat assembleDebug
```

APK debug ada di:

```text
app\build\outputs\apk\debug\app-debug.apk
```

Jika Android Studio meminta lokasi SDK, pastikan `local.properties` berisi:

```properties
sdk.dir=C\:\\Users\\<username>\\AppData\\Local\\Android\\Sdk
```

Ganti `<username>` dengan nama pengguna komputer kamu. File `local.properties` sudah masuk `.gitignore`; jangan dibagikan atau di-commit.

---

## 4. Sensor yang digunakan

| Sensor | Implementasi | Lokasi fitur |
|---|---|---|
| **Kamera** | CameraX `Preview` + `ImageCapture`, izin runtime, galeri, dan contoh foto | Tab **Jelajah** |
| **Peta** | MapLibre OpenGL, OpenFreeMap Liberty, bangunan 3D, tilt/rotate, marker, rute | Tab **Peta** |
| **GPS** | FusedLocationProvider, izin runtime, update 2 detik, jarak + bearing + rute | Peta, Jelajah, Cuaca |
| **Kompas** | Accelerometer + magnetometer → rotation matrix → azimuth, low-pass filter, compass rose | Peta, Jelajah, Tentang |
| **Ketinggian** | Barometer `TYPE_PRESSURE` → altitude; fallback altitude GPS | Peta, Jelajah, Tentang |

Nilai mentah accelerometer dan magnetometer juga ditampilkan di **Tentang → Dashboard Sensor**.

> Catatan: emulator tidak selalu menyediakan barometer. Di perangkat tanpa barometer, Julang otomatis memakai altitude GPS dan menampilkan sumber datanya. Kompas dan barometer paling akurat dites di HP fisik.

---

## 5. Layar aplikasi

### Peta
- Peta Indonesia dengan 16 marker destinasi.
- Pencarian destinasi, filter kategori, dan bottom sheet detail destinasi.
- Detail berisi foto, deskripsi budaya, fakta unik, tata krama, jarak, cuaca mini, rute, Jelajah AR, dan Diskusi.
- Tombol **3D** mengubah tilt kamera; peta mendukung rotasi dan gesture MapLibre.
- Tombol lapisan untuk peta terang/gelap.
- Chip GPS, ketinggian, dan cuaca.
- Kompas dapat mengikuti arah peta (heading mode).
- Rute OSRM dengan mode Motor, Mobil, atau Jalan Kaki.
- HUD navigasi + simulasi perjalanan untuk demo.

### Jelajah
- Preview kamera dengan HUD kompas, GPS, altitude, dan panah arah ke destinasi.
- Ambil foto, pilih dari galeri, atau pilih **Contoh Foto** untuk demo tanpa kamera fisik.
- Analisis AI: Gemini jika key tersedia; fallback ML Kit di perangkat.
- Hasil berisi nama destinasi, kategori, keyakinan, deskripsi, nilai budaya, tata krama, dan spot foto.
- Tombol **Lihat di Peta** dan **Bagikan ke Diskusi**.

### Cuaca
- Cuaca saat ini, per jam (24 jam), dan 7 hari dari Open-Meteo.
- Pilih **Lokasi saya** atau salah satu destinasi.
- Saran waktu menjelajah berdasarkan suhu dan peluang hujan.
- Cache lokal saat koneksi bermasalah.

### Diskusi
- Daftar ruang diskusi untuk setiap destinasi.
- Mode lokal: pesan tersimpan di SQLite perangkat dan sudah diisi contoh percakapan.
- Mode online: Firebase Realtime Database dengan auth anonim jika dikonfigurasi.
- Bisa membuka diskusi langsung dari detail destinasi atau hasil AI.
- Nama tampilan diatur lewat dialog saat pertama membuka chat atau di Tentang.

### Tentang
- Judul lengkap, anggota kelompok, dan NIM.
- Dashboard sensor langsung: azimuth kompas, accelerometer, magnetometer, GPS, altitude/barometer, tekanan, dan status kamera.
- Status AI, cuaca, diskusi, dan peta.
- Pengaturan Gemini API key, nama tampilan, panduan demo, dan pengaturan izin aplikasi.
- Atribusi dan lisensi.

---

## 6. Gemini (opsional, disarankan untuk demo AI)

### Cara mendapatkan key
1. Buka <https://aistudio.google.com/apikey>.
2. Buat API key baru.
3. Ada dua cara memasang key:

**A. Langsung di aplikasi**

Buka **Tentang → Atur Gemini API Key**, tempel key, lalu simpan. Key disimpan di SharedPreferences perangkat.

**B. Melalui `local.properties`**

Tambahkan ke `local.properties`:

```properties
GEMINI_API_KEY=AIza...
GEMINI_MODEL=gemini-3.5-flash-lite
```

Lalu rebuild aplikasi.

### Model
Model default adalah `gemini-3.5-flash-lite`. Jika model berubah atau key tidak mendukung model tersebut, ganti `GEMINI_MODEL` di `local.properties` atau ubah lewat kode konfigurasi.

### Tanpa key
AI memakai **ML Kit Image Labeling** di perangkat. Hasilnya berupa label visual + konteks lokasi/destinasi, bukan identifikasi spesifik yang selalu akurat.

### Keamanan
Key Gemini yang dimasukkan ke `BuildConfig` akan tertanam dalam APK. Untuk proyek produksi, gunakan backend proxy. Untuk demo kelas, penggunaan key pribadi di perangkat cukup; jangan mempublikasikan APK yang berisi key pribadi.

---

## 7. Firebase untuk diskusi online (opsional)

Secara default diskusi berjalan **lokal** dan aplikasi tetap bisa dipakai. Untuk diskusi multi-perangkat:

1. Buka <https://console.firebase.google.com>.
2. Buat project Firebase.
3. Tambahkan aplikasi Android dengan package **`com.example.julang`**.
4. Unduh `google-services.json`.
5. Letakkan file di **`app/google-services.json`**.
6. Aktifkan **Authentication → Anonymous**.
7. Aktifkan **Realtime Database** dan gunakan aturan sederhana berikut untuk demo:

```json
{
  "rules": {
    "rooms": {
      "$placeId": {
        "messages": {
          ".read": "auth != null",
          ".write": "auth != null",
          "$messageId": {
            ".validate": "newData.hasChildren(['sender', 'text', 'timestamp'])"
          }
        }
      }
    }
  }
}
```

8. Sync Gradle dan rebuild. Gradle akan otomatis mengaktifkan plugin Google Services jika `app/google-services.json` ada.

Data chat disimpan di:

```text
rooms/{placeId}/messages/{pushId}
```

Nilai field: `sender`, `text`, `timestamp`.

> Untuk produksi, aturan Firebase harus lebih ketat (validasi ukuran teks, moderasi, dan autentikasi pengguna).

### File lokal dan rahasia

File berikut sudah masuk `.gitignore` dan **jangan di-commit atau dibagikan**:

- `local.properties` — path SDK lokal dan bisa berisi API key Gemini.
- `app/google-services.json` — konfigurasi project Firebase.
- `keystore.properties`, `*.jks`, `*.keystore`, `*.p12`, `*.pem`, `*.key` — signing key.
- `.env`, `secrets.properties`, `api-keys.properties`, `serviceAccountKey.json` — file kredensial lain.
- `screenshots/` — screenshot lokal untuk dokumentasi/demo.

Sebelum push, cek dengan `git status` dan pastikan file-file tersebut tidak muncul.

---

## 8. API gratis yang dipakai

| Layanan | Kegunaan | Key |
|---|---|---|
| OpenFreeMap / OpenStreetMap | Tile peta vektor + data bangunan | Tidak |
| MapLibre Native | Rendering peta 3D | Tidak |
| Nominatim/OSM Routing (OSRM) | Rute | Tidak |
| Open-Meteo | Cuaca dan forecast | Tidak |
| ML Kit Image Labeling | AI on-device | Tidak |
| Gemini Interactions API | AI pengenalan budaya | Opsional |
| Firebase Realtime Database | Diskusi online | Opsional |

---

## 9. Struktur project

```text
app/src/main/java/com/example/julang/
├── MainActivity.java              # 5 tab + izin lokasi
├── SplashActivity.java
├── JulangApplication.java         # MapLibre + repositori
├── data/
│   ├── AppConfig.java
│   ├── AppPrefs.java
│   ├── CulturePlace.java
│   ├── CultureRepository.java
│   ├── WeatherData.java
│   ├── WeatherRepository.java
│   ├── WeatherCodes.java
│   ├── AiResult.java
│   ├── AiCultureService.java
│   ├── GeminiCultureAnalyzer.java
│   ├── MlKitCultureAnalyzer.java
│   ├── RouteService.java
│   ├── ChatMessage.java
│   ├── ChatDbHelper.java
│   ├── LocalDiscussionRepository.java
│   ├── FirebaseDiscussionRepository.java
│   └── DiscussionRepositoryFactory.java
├── sensor/
│   ├── CompassSensor.java
│   ├── BarometerSensor.java
│   ├── LocationTracker.java
│   ├── SensorHub.java
│   └── SensorSnapshot.java
├── ui/
│   ├── map/MapFragment.java, PlaceSheet.java, RouteSheet.java
│   ├── explore/ExploreFragment.java, AiResultSheet.java
│   ├── weather/WeatherFragment.java, HourlyAdapter.java, DailyAdapter.java
│   ├── discussion/DiscussionFragment.java, ChatActivity.java, ChatAdapter.java, RoomAdapter.java
│   ├── about/AboutFragment.java
│   └── common/CompassRoseView.java, CompassRibbonView.java, DirectionArrowView.java, ScanOverlayView.java
└── util/
    ├── GeoUtils.java
    ├── ImageUtils.java
    ├── DateFormatUtils.java
    └── UiUtils.java
```

Aset budaya ada di `app/src/main/assets/culture_places.json`. Foto destinasi ada di `app/src/main/res/drawable-nodpi/photo_*.jpg`.

---

## 10. Alur demo yang disarankan

1. Buka **Peta**, izinkan lokasi, lalu tekan tombol **3D**.
2. Pilih destinasi, lihat foto, deskripsi budaya, fakta unik, dan cuaca mini.
3. Tekan **Rute**, pilih mode perjalanan, lalu **Mulai Navigasi** dan nyalakan **Simulasi** untuk demonstrasi.
4. Buka **Jelajah**, aktifkan kamera, ambil foto atau pilih **Contoh Foto**, lalu tekan analisis AI.
5. Bagikan hasil AI ke **Ruang Diskusi**.
6. Buka **Tentang** dan tunjukkan dashboard lima sensor.
7. Buka **Cuaca** untuk menunjukkan integrasi prakiraan dan rekomendasi waktu jelajah.

Panduan demo yang sama juga tersedia di **Tentang → Panduan demo**.

---

## 11. Catatan pengujian

- **Peta/weather/AI cloud/rute butuh internet.** Tanpa internet, peta akan menampilkan error, cuaca memakai cache, dan AI beralih ke ML Kit.
- **Kamera** di emulator bisa memakai virtual scene; di HP fisik gunakan kamera belakang.
- **Kompas** perlu kalibrasi dengan gerakan angka 8 jika akurasi rendah.
- **Barometer** tidak tersedia di semua HP/emulator; altitude GPS dipakai sebagai fallback.
- **AI dapat salah.** Hasil AI diberi catatan untuk diverifikasi; bukan sumber akademik.
- Tile peta memakai OpenFreeMap; atribusi OpenStreetMap/OpenFreeMap/MapLibre ditampilkan di aplikasi dan README.

---

## 12. Atribusi

Lihat [CREDITS.md](CREDITS.md) untuk daftar sumber foto dan pustaka.

- Peta: OpenStreetMap contributors, OpenFreeMap, MapLibre Native.
- Cuaca: Open-Meteo.
- AI: Google ML Kit dan Google Gemini.
- Routing: OSRM / FOSSGIS.
- Font: Quicksand (SIL Open Font License).
- Foto destinasi: Wikimedia Commons, dengan lisensi masing-masing. Foto digunakan untuk keperluan edukasi proyek kampus.

---

## 13. Troubleshooting singkat

**Peta kosong / loading terus**  
Pastikan internet aktif, lalu tekan tombol retry di kartu error atau buka ulang tab Peta.

**Kompas tidak berputar**  
Gunakan HP fisik. Kalau di HP, gerakkan perangkat membentuk angka 8 untuk kalibrasi.

**Tidak ada altitude/barometer**  
HP tidak memiliki sensor tekanan. Julang memakai GPS altitude. Ini normal.

**AI tidak mengenali destinasi**  
Tambahkan Gemini key di Tentang, atau pilih destinasi manual. Mode ML Kit hanya memberi label visual umum.

**Diskusi tidak online**  
Pastikan `app/google-services.json` benar, package Firebase `com.example.julang`, Anonymous Auth aktif, dan Realtime Database sudah dibuat. Jika tidak, aplikasi tetap memakai mode lokal.

**Chat online error permission**  
Periksa rules Firebase. Untuk demo, gunakan rules pada bagian 7.

**Build gagal setelah menambahkan google-services.json**  
Pastikan file berada di `app/`, bukan root project, lalu Sync Gradle.

---

## 14. Lisensi dan penggunaan

Project ini dibuat untuk memenuhi tugas akhir mata kuliah Pemrograman Mobile. Silakan gunakan dan kembangkan untuk pembelajaran. Jangan mengumpulkan foto atau data pihak ketiga tanpa atribusi yang sesuai.
