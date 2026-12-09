package com.example.julang.rework.settings;

import com.example.julang.rework.core.contracts.PreferencesContract;
import com.example.julang.rework.notifications.NotificationPreferences;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Grouped Settings catalog in Bahasa Indonesia covering all [AX003] categories.
 * Every control maps either to live observable state or an explicit adapter status (no fake toggles).
 */
public final class SettingsCatalog {

    public enum Category {
        ACCOUNT("Akun & Profil"),
        APPEARANCE("Tampilan"),
        ACCESSIBILITY("Aksesibilitas"),
        MOTION_MASCOT("Gerak & Maskot"),
        MAP_NAVIGATION("Peta & Navigasi"),
        WEATHER("Cuaca"),
        DATA_OFFLINE("Data & Luring"),
        AI_ASSISTANT("Asisten AI"),
        NOTIFICATIONS("Notifikasi"),
        PRIVACY_PERMISSIONS("Privasi & Izin"),
        HELP_DIAGNOSTICS("Bantuan, Kredit & Diagnostik");

        public final String titleIndonesian;

        Category(String titleIndonesian) {
            this.titleIndonesian = titleIndonesian;
        }
    }

    public enum ControlKind {
        TOGGLE,
        CHOICE,
        ACTION,
        STATUS_ONLY
    }

    public static final class Item {
        public final String id;
        public final Category category;
        public final String title;
        public final String subtitle;
        public final String keywords;
        public final ControlKind controlKind;
        public final boolean supportedNow;
        public final boolean toggleValue;
        public final String statusBadge;
        public final String iconName;

        public Item(
                String id,
                Category category,
                String title,
                String subtitle,
                String keywords,
                ControlKind controlKind,
                boolean supportedNow,
                boolean toggleValue,
                String statusBadge,
                String iconName) {
            this.id = id;
            this.category = category;
            this.title = title;
            this.subtitle = subtitle;
            this.keywords = keywords;
            this.controlKind = controlKind;
            this.supportedNow = supportedNow;
            this.toggleValue = toggleValue;
            this.statusBadge = statusBadge;
            this.iconName = iconName;
        }
    }

    private SettingsCatalog() {
    }

    public static List<Item> build(
            PreferencesContract.PreferencesSnapshot prefs,
            SettingsAdapterRegistry adapters,
            String permissionSummary) {
        return build(prefs, adapters, permissionSummary, null);
    }

    public static List<Item> build(
            PreferencesContract.PreferencesSnapshot prefs,
            SettingsAdapterRegistry adapters,
            String permissionSummary,
            NotificationPreferences notifPrefs) {
        PreferencesContract.PreferencesSnapshot s = prefs == null
                ? PreferencesContract.PreferencesSnapshot.defaults() : prefs;
        SettingsAdapterRegistry reg = adapters == null ? new SettingsAdapterRegistry() : adapters;

        List<Item> out = new ArrayList<>();

        // 1. Akun & Profil
        boolean hasAccount = reg.isConnected(SettingsAdapterRegistry.AdapterSlot.ACCOUNT_SESSION);
        out.add(new Item(
                "account_session",
                Category.ACCOUNT,
                "Akun & Profil",
                reg.statusFor(SettingsAdapterRegistry.AdapterSlot.ACCOUNT_SESSION,
                        "Sedang menjelajah sebagai tamu · Masuk atau buat akun Julang"),
                "akun profil masuk google tamu sinkronisasi",
                hasAccount ? ControlKind.ACTION : ControlKind.STATUS_ONLY,
                hasAccount,
                false,
                hasAccount ? "Terhubung" : "Mode Tamu",
                "privacy"));

        // 2. Tampilan
        out.add(new Item(
                "theme_mode",
                Category.APPEARANCE,
                "Tema Aplikasi",
                themeLabel(s.themeMode) + " (" + overrideLabel(s.themeOverrideState) + ")",
                "tema gelap terang sistem tampilan warna",
                ControlKind.CHOICE,
                true,
                false,
                themeLabel(s.themeMode),
                "layers"));
        out.add(new Item(
                "high_contrast",
                Category.APPEARANCE,
                "Kontras Tinggi",
                "Tingkatkan batas garis dan rasio kontras teks serta tombol utama",
                "kontras tinggi aksesibilitas warna terang gelap",
                ControlKind.TOGGLE,
                true,
                s.highContrast,
                s.highContrast ? "Aktif" : "Nonaktif",
                "accessibility"));
        out.add(new Item(
                "density",
                Category.APPEARANCE,
                "Kerapatan Tata Letak",
                "Atur jarak daftar tanpa mengecilkan area sentuh minimum 48 dp",
                "kerapatan padat nyaman tata letak jarak",
                ControlKind.CHOICE,
                true,
                false,
                s.density == PreferencesContract.Density.COMPACT ? "Ringkas (≥48 dp)" : "Nyaman",
                "layers"));

        // 3. Aksesibilitas
        out.add(new Item(
                "text_scale",
                Category.ACCESSIBILITY,
                "Ukuran Teks",
                "Skala teks aplikasi aman hingga 200% (" + s.textScalePercent + "%)",
                "ukuran huruf font skala teks besar baca",
                ControlKind.CHOICE,
                true,
                false,
                s.textScalePercent + "%",
                "accessibility"));
        out.add(new Item(
                "bold_readability",
                Category.ACCESSIBILITY,
                "Teks Lebih Tegas",
                "Pertebal bobot huruf keterbacaan pada daftar dan tombol",
                "tebal bold baca huruf aksesibilitas",
                ControlKind.TOGGLE,
                true,
                s.boldReadability,
                null,
                "accessibility"));
        out.add(new Item(
                "larger_targets",
                Category.ACCESSIBILITY,
                "Target Sentuh Lebih Besar",
                "Perbesar tinggi minimum kontrol dari 48 dp menjadi 56 dp",
                "tombol besar sentuh 48dp 56dp motorik",
                ControlKind.TOGGLE,
                true,
                s.largerTouchTargets,
                s.largerTouchTargets ? "56 dp" : "48 dp",
                "accessibility"));
        out.add(new Item(
                "handedness",
                Category.ACCESSIBILITY,
                "Tata Letak Satu Tangan",
                "Sesuaikan sisi kontrol utama untuk penggunaan tangan kanan atau kiri",
                "tangan kiri kanan kidal satu tangan jempol",
                ControlKind.CHOICE,
                true,
                false,
                s.handedness == PreferencesContract.Handedness.LEFT ? "Tangan Kiri" : "Tangan Kanan",
                "accessibility"));
        out.add(new Item(
                "sound_feedback",
                Category.ACCESSIBILITY,
                "Umpan Balik Suara",
                "Efek suara ringan untuk konfirmasi tindakan penting",
                "suara audio efek bunyi",
                ControlKind.TOGGLE,
                true,
                s.soundFeedbackEnabled,
                null,
                "info_help"));
        out.add(new Item(
                "haptics",
                Category.ACCESSIBILITY,
                "Getar Taktil (Haptik)",
                "Getaran singkat saat menekan tombol taktil dan kontrol utama",
                "getar haptik sentuh getaran",
                ControlKind.TOGGLE,
                true,
                s.hapticsEnabled,
                null,
                "accessibility"));

        // 4. Gerak & Maskot
        out.add(new Item(
                "reduced_motion",
                Category.MOTION_MASCOT,
                "Kurangi Gerakan",
                "Hentikan transisi gerak dekoratif dan hormati setelan animator sistem",
                "kurangi gerak animasi motion aksesibilitas pusing",
                ControlKind.TOGGLE,
                true,
                s.reducedMotion,
                overrideLabel(s.reducedMotionOverrideState),
                "accessibility"));
        out.add(new Item(
                "decorative_animation",
                Category.MOTION_MASCOT,
                "Animasi Dekoratif",
                "Gerakan visual tambahan saat tidak dalam mode Kurangi Gerakan",
                "animasi dekoratif maskot",
                ControlKind.TOGGLE,
                true,
                s.decorativeAnimationEnabled,
                null,
                "nav_ai_outline"));
        out.add(new Item(
                "mascot_snippets",
                Category.MOTION_MASCOT,
                "Cuplikan Bantuan Proaktif",
                "Izinkan maskot menampilkan sapaan kontekstual singkat secara lokal",
                "cuplikan tips maskot proaktif",
                ControlKind.TOGGLE,
                true,
                s.mascotProactiveSnippets,
                null,
                "nav_community_outline"));

        // 5. Peta & Navigasi
        out.add(new Item(
                "simplified_map",
                Category.MAP_NAVIGATION,
                "Gaya Peta Sederhana",
                "Kurangi detail latar peta untuk keterbacaan lebih jelas",
                "peta sederhana kontras label besar navigasi",
                ControlKind.TOGGLE,
                true,
                s.simplifiedMapStyle,
                null,
                "nav_map_outline"));
        out.add(new Item(
                "route_audio",
                Category.MAP_NAVIGATION,
                "Panduan Suara Navigasi",
                "Atur frekuensi instruksi suara saat navigasi aktif",
                "rute navigasi suara arahan belok",
                ControlKind.CHOICE,
                true,
                false,
                routeAudioLabel(s.routeAudioMode),
                "navigation"));

        // 6. Cuaca
        boolean hasWeather = reg.isConnected(SettingsAdapterRegistry.AdapterSlot.WEATHER_PROVIDER);
        out.add(new Item(
                "weather_provider",
                Category.WEATHER,
                "Prakiraan Cuaca",
                reg.statusFor(SettingsAdapterRegistry.AdapterSlot.WEATHER_PROVIDER,
                        "Prakiraan Open-Meteo & peringatan dini BMKG"),
                "cuaca prakiraan bmkg open-meteo",
                hasWeather ? ControlKind.ACTION : ControlKind.STATUS_ONLY,
                hasWeather,
                false,
                hasWeather ? "Aktif" : "Tersedia",
                "weather"));

        // 7. Data & Luring
        out.add(new Item(
                "wifi_only_downloads",
                Category.DATA_OFFLINE,
                "Unduh Hanya via Wi-Fi",
                "Gunakan Wi-Fi saat mengunduh paket peta atau aset 3D luring",
                "wifi unduhan paket luring kuota offline",
                ControlKind.TOGGLE,
                true,
                s.wifiOnlyDownloads,
                null,
                "download"));
        boolean hasPacks = reg.isConnected(SettingsAdapterRegistry.AdapterSlot.OFFLINE_PACKS);
        out.add(new Item(
                "offline_packs",
                Category.DATA_OFFLINE,
                "Paket Luring & 3D",
                reg.statusFor(SettingsAdapterRegistry.AdapterSlot.OFFLINE_PACKS,
                        "Kelola aset tempat budaya untuk akses luring"),
                "3d paket luring hapus penyimpanan cache",
                hasPacks ? ControlKind.ACTION : ControlKind.STATUS_ONLY,
                hasPacks,
                false,
                hasPacks ? "Tersedia" : "Belum siap",
                "offline"));

        // 8. Asisten AI
        out.add(new Item(
                "remote_ai_consent",
                Category.AI_ASSISTANT,
                "Asisten AI Awan",
                "Izinkan jawaban AI generatif saat masuk akun",
                "ai gemini persetujuan privasi daring",
                ControlKind.TOGGLE,
                true,
                s.remoteAiConsent,
                s.remoteAiConsent ? "Aktif" : "Hanya luring",
                "nav_ai_outline"));
        boolean hasLocalAi = reg.isConnected(SettingsAdapterRegistry.AdapterSlot.LOCAL_AI_MODELS);
        out.add(new Item(
                "local_ai_packs",
                Category.AI_ASSISTANT,
                "Kemampuan Perangkat & AI",
                reg.statusFor(SettingsAdapterRegistry.AdapterSlot.LOCAL_AI_MODELS,
                        "Ringkasan lokal dan riwayat percakapan"),
                "ai model lokal riwayat hapus",
                hasLocalAi ? ControlKind.ACTION : ControlKind.STATUS_ONLY,
                hasLocalAi,
                false,
                hasLocalAi ? "Tersedia" : "Lokal",
                "nav_ai_outline"));

        // 9. Notifikasi
        boolean weatherNotif = notifPrefs == null || notifPrefs.isWeatherAlertsEnabled();
        boolean communityNotif = notifPrefs == null || notifPrefs.isCommunityRepliesEnabled();
        boolean generalNotif = notifPrefs == null || notifPrefs.isGeneralTipsEnabled();
        out.add(new Item(
                "notif_weather",
                Category.NOTIFICATIONS,
                "Peringatan Cuaca",
                "Kabarkan perubahan cuaca atau peringatan dini di destinasi",
                "notifikasi cuaca peringatan hujan",
                ControlKind.TOGGLE,
                true,
                weatherNotif,
                null,
                "notifications"));
        out.add(new Item(
                "notif_community",
                Category.NOTIFICATIONS,
                "Balasan Komunitas",
                "Beri tahu saat ada komentar baru pada diskusi Anda",
                "notifikasi komunitas balasan komentar",
                ControlKind.TOGGLE,
                true,
                communityNotif,
                null,
                "notifications"));
        out.add(new Item(
                "notif_general",
                Category.NOTIFICATIONS,
                "Panduan Perjalanan",
                "Pengingat ringan saat membuka rute atau situs baru",
                "notifikasi perjalanan panduan tips",
                ControlKind.TOGGLE,
                true,
                generalNotif,
                null,
                "notifications"));
        boolean hasNotif = reg.isConnected(SettingsAdapterRegistry.AdapterSlot.NOTIFICATIONS);
        out.add(new Item(
                "notif_test",
                Category.NOTIFICATIONS,
                "Kirim Notifikasi Uji",
                reg.statusFor(SettingsAdapterRegistry.AdapterSlot.NOTIFICATIONS,
                        "Periksa tampilan notifikasi di perangkat ini"),
                "notifikasi uji tes izin",
                ControlKind.ACTION,
                true,
                false,
                hasNotif ? "Uji Sekarang" : "Aktifkan Izin",
                "notifications"));

        // 9. Privasi & Izin
        out.add(new Item(
                "system_permissions",
                Category.PRIVACY_PERMISSIONS,
                "Izin Lokasi & Kamera",
                permissionSummary != null && !permissionSummary.isEmpty()
                        ? permissionSummary : "Ketuk untuk membuka setelan izin sistem Android",
                "izin lokasi gps kamera privasi sistem",
                ControlKind.ACTION,
                true,
                false,
                "Buka Setelan",
                "privacy"));

        // 10. Bantuan, Kredit & Diagnostik
        out.add(new Item(
                "sensor_diagnostics",
                Category.HELP_DIAGNOSTICS,
                "Diagnostik Sensor Perangkat",
                "Periksa ketersediaan GPS, kompas, barometer, dan kamera perangkat",
                "sensor kompas barometer gps diagnostik perangkat",
                ControlKind.ACTION,
                true,
                false,
                "Periksa",
                "sensor_diag"));
        out.add(new Item(
                "credits_sources",
                Category.HELP_DIAGNOSTICS,
                "Kredit, Lisensi & Atribusi Data",
                "OpenStreetMap, OpenFreeMap, MapLibre, OSRM, Open-Meteo, Wikimedia Commons",
                "kredit lisensi atribusi bantuan tentang",
                ControlKind.ACTION,
                true,
                false,
                "Lihat",
                "info_help"));
        out.add(new Item(
                "reset_defaults",
                Category.HELP_DIAGNOSTICS,
                "Kembalikan ke Bawaan Sistem",
                "Atur ulang preferensi perangkat dan persetujuan AI ke kondisi awal",
                "reset ulang bawaan default sistem",
                ControlKind.ACTION,
                true,
                false,
                "Atur Ulang",
                "reset"));

        return Collections.unmodifiableList(out);
    }

    private static String themeLabel(PreferencesContract.ThemeMode mode) {
        if (mode == PreferencesContract.ThemeMode.LIGHT) {
            return "Terang";
        }
        if (mode == PreferencesContract.ThemeMode.DARK) {
            return "Gelap";
        }
        return "Ikuti Sistem";
    }

    private static String overrideLabel(PreferencesContract.OverrideState state) {
        return state == PreferencesContract.OverrideState.USER_OVERRIDE
                ? "Pilihan pengguna" : "Bawaan sistem";
    }

    private static String routeAudioLabel(PreferencesContract.RouteAudioMode mode) {
        if (mode == PreferencesContract.RouteAudioMode.MUTE) {
            return "Bisukan";
        }
        if (mode == PreferencesContract.RouteAudioMode.FULL_GUIDANCE) {
            return "Panduan Lengkap";
        }
        return "Peringatan Penting";
    }
}
