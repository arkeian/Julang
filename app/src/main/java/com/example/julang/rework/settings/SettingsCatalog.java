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

        public String localizedTitle(String languageTag) {
            String l = languageTag == null ? "id" : languageTag.toLowerCase(java.util.Locale.ROOT);
            if (l.startsWith("en")) {
                switch (this) {
                    case ACCOUNT: return "Account & Profile";
                    case APPEARANCE: return "Appearance & Language";
                    case ACCESSIBILITY: return "Accessibility";
                    case MOTION_MASCOT: return "Motion & Mascot";
                    case MAP_NAVIGATION: return "Maps & Navigation";
                    case WEATHER: return "Weather";
                    case DATA_OFFLINE: return "Data & Offline";
                    case AI_ASSISTANT: return "AI Assistant";
                    case NOTIFICATIONS: return "Notifications";
                    case PRIVACY_PERMISSIONS: return "Privacy & Permissions";
                    case HELP_DIAGNOSTICS: return "Help, Credits & Diagnostics";
                }
            } else if (l.startsWith("ms")) {
                switch (this) {
                    case ACCOUNT: return "Akaun & Profil";
                    case APPEARANCE: return "Paparan & Bahasa";
                    case ACCESSIBILITY: return "Kebolehcapaian";
                    case MOTION_MASCOT: return "Gerakan & Maskot";
                    case MAP_NAVIGATION: return "Peta & Navigasi";
                    case WEATHER: return "Cuaca";
                    case DATA_OFFLINE: return "Data & Luar Talian";
                    case AI_ASSISTANT: return "Pembantu AI";
                    case NOTIFICATIONS: return "Notifikasi";
                    case PRIVACY_PERMISSIONS: return "Privasi & Kebenaran";
                    case HELP_DIAGNOSTICS: return "Bantuan, Kredit & Diagnostik";
                }
            } else if (l.startsWith("es")) {
                switch (this) {
                    case ACCOUNT: return "Cuenta y perfil";
                    case APPEARANCE: return "Apariencia e idioma";
                    case ACCESSIBILITY: return "Accesibilidad";
                    case MOTION_MASCOT: return "Movimiento y mascota";
                    case MAP_NAVIGATION: return "Mapas y navegación";
                    case WEATHER: return "Clima";
                    case DATA_OFFLINE: return "Datos y sin conexión";
                    case AI_ASSISTANT: return "Asistente IA";
                    case NOTIFICATIONS: return "Notificaciones";
                    case PRIVACY_PERMISSIONS: return "Privacidad y permisos";
                    case HELP_DIAGNOSTICS: return "Ayuda, créditos y diagnóstico";
                }
            } else if (l.startsWith("fr")) {
                switch (this) {
                    case ACCOUNT: return "Compte et profil";
                    case APPEARANCE: return "Apparence et langue";
                    case ACCESSIBILITY: return "Accessibilité";
                    case MOTION_MASCOT: return "Mouvement et mascotte";
                    case MAP_NAVIGATION: return "Cartes et navigation";
                    case WEATHER: return "Météo";
                    case DATA_OFFLINE: return "Données et hors ligne";
                    case AI_ASSISTANT: return "Assistant IA";
                    case NOTIFICATIONS: return "Notifications";
                    case PRIVACY_PERMISSIONS: return "Confidentialité et autorisations";
                    case HELP_DIAGNOSTICS: return "Aide, crédits et diagnostics";
                }
            } else if (l.startsWith("nl")) {
                switch (this) {
                    case ACCOUNT: return "Account & profiel";
                    case APPEARANCE: return "Weergave & taal";
                    case ACCESSIBILITY: return "Toegankelijkheid";
                    case MOTION_MASCOT: return "Beweging & mascotte";
                    case MAP_NAVIGATION: return "Kaarten & navigatie";
                    case WEATHER: return "Weer";
                    case DATA_OFFLINE: return "Gegevens & offline";
                    case AI_ASSISTANT: return "AI-assistent";
                    case NOTIFICATIONS: return "Meldingen";
                    case PRIVACY_PERMISSIONS: return "Privacy & toestemmingen";
                    case HELP_DIAGNOSTICS: return "Hulp, bronnen & diagnostiek";
                }
            }
            return titleIndonesian;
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
        return build(prefs, adapters, permissionSummary, null, "id");
    }

    public static List<Item> build(
            PreferencesContract.PreferencesSnapshot prefs,
            SettingsAdapterRegistry adapters,
            String permissionSummary,
            NotificationPreferences notifPrefs) {
        return build(prefs, adapters, permissionSummary, notifPrefs, "id");
    }

    public static List<Item> build(
            PreferencesContract.PreferencesSnapshot prefs,
            SettingsAdapterRegistry adapters,
            String permissionSummary,
            NotificationPreferences notifPrefs,
            String activeLanguageTag) {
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
                themeLabel(s.themeMode) + " · " + overrideLabel(s.themeOverrideState),
                "tema gelap terang sistem tampilan warna",
                ControlKind.CHOICE,
                true,
                false,
                themeLabel(s.themeMode),
                "layers"));
        out.add(new Item(
                "app_language",
                Category.APPEARANCE,
                "Bahasa Aplikasi",
                "Pilih bahasa antarmuka Julang dan panduan suara",
                "bahasa language indonesia english melayu espanyol french dutch",
                ControlKind.CHOICE,
                true,
                false,
                languageLabel(activeLanguageTag),
                "info_help"));
        out.add(new Item(
                "high_contrast",
                Category.APPEARANCE,
                "Kontras Tinggi",
                "Tingkatkan ketegasan batas dan keterbacaan teks serta tombol utama",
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
                "Atur jarak antar baris daftar agar terasa lebih lega atau ringkas",
                "kerapatan padat nyaman tata letak jarak",
                ControlKind.CHOICE,
                true,
                false,
                s.density == PreferencesContract.Density.COMPACT ? "Ringkas" : "Nyaman",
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
                "Perbesar area sentuh tombol dan sakelar agar lebih mudah diketuk",
                "tombol besar sentuh area mudah motorik",
                ControlKind.TOGGLE,
                true,
                s.largerTouchTargets,
                s.largerTouchTargets ? "Lebih besar" : "Standar",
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
                "mascot_floating",
                Category.MOTION_MASCOT,
                "Tampilkan Pendamping Julang",
                "Tampilkan tombol maskot di peta untuk membuka Julang AI",
                "maskot pendamping tampil sembunyikan aktif nonaktif",
                ControlKind.TOGGLE,
                true,
                s.mascotFloatingEnabled,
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
                        "Prakiraan cuaca destinasi dan peringatan dini BMKG"),
                "cuaca prakiraan bmkg destinasi",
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
        out.add(new Item(
                "legacy_conversations",
                Category.DATA_OFFLINE,
                "Arsip Diskusi Lama",
                "Baca percakapan lama yang tersimpan hanya di perangkat ini",
                "arsip diskusi percakapan pesan lama lokal luring",
                ControlKind.ACTION,
                true,
                false,
                null,
                "nav_community_outline"));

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
                "Izin Lokasi, Kamera & Mikrofon",
                permissionSummary != null && !permissionSummary.isEmpty()
                        ? permissionSummary : "Ketuk untuk membuka setelan izin ponsel",
                "izin lokasi gps kamera mikrofon privasi sistem",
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
                "Periksa status GPS, kompas, barometer, jaringan, suara, langkah, dan perangkat sekitar",
                "sensor kompas barometer gps kamera mikrofon langkah jaringan sekitar diagnostik",
                ControlKind.ACTION,
                true,
                false,
                "Periksa",
                "sensor_diag"));
        out.add(new Item(
                "credits_sources",
                Category.HELP_DIAGNOSTICS,
                "Kredit, Lisensi & Atribusi Data",
                "OpenStreetMap Contributors, OpenFreeMap, MapLibre, dan Wikimedia Commons",
                "kredit lisensi atribusi bantuan tentang",
                ControlKind.ACTION,
                true,
                false,
                "Lihat",
                "info_help"));
        out.add(new Item(
                "reset_defaults",
                Category.HELP_DIAGNOSTICS,
                "Pulihkan Pengaturan Awal",
                "Atur ulang tampilan, aksesibilitas, dan preferensi ke kondisi semula",
                "reset ulang bawaan default awal",
                ControlKind.ACTION,
                true,
                false,
                "Atur Ulang",
                "reset"));

        String lang = activeLanguageTag == null ? "id" : activeLanguageTag.toLowerCase(java.util.Locale.ROOT);
        if (!lang.startsWith("id") && !lang.startsWith("in")) {
            return Collections.unmodifiableList(localizeItems(out, lang));
        }
        return Collections.unmodifiableList(out);
    }

    private static List<Item> localizeItems(List<Item> source, String lang) {
        int l = lang.startsWith("en") ? 0
                : lang.startsWith("ms") ? 1
                : lang.startsWith("es") ? 2
                : lang.startsWith("fr") ? 3
                : lang.startsWith("nl") ? 4 : -1;
        if (l < 0) return source;
        List<Item> out = new ArrayList<>(source.size());
        for (Item it : source) {
            String t = it.title;
            String sub = it.subtitle;
            String badge = it.statusBadge;
            String kw = it.keywords;
            switch (it.id) {
                case "account_session":
                    t = new String[]{"Account & Profile", "Akaun & Profil", "Cuenta y perfil", "Compte et profil", "Account & profiel"}[l];
                    boolean isGuestSummary = !it.supportedNow
                            || (sub != null && sub.contains("Mode Tamu"))
                            || "Tamu".equalsIgnoreCase(badge)
                            || "Guest".equalsIgnoreCase(badge);
                    if (badge != null) {
                        badge = isGuestSummary
                                ? new String[]{"Guest Mode", "Mod Tetamu", "Invitado", "Invité", "Gastmodus"}[l]
                                : new String[]{"Connected", "Disambung", "Conectado", "Connecté", "Verbonden"}[l];
                    }
                    if (isGuestSummary) {
                        sub = new String[]{
                                "Guest mode · Sign in to sync discussions, reviews & profile",
                                "Mod tetamu · Log masuk untuk segerak perbincangan, ulasan & profil",
                                "Modo invitado · Inicia sesión para sincronizar debates, reseñas y perfil",
                                "Mode invité · Connectez-vous pour synchroniser discussions, avis et profil",
                                "Gastmodus · Log in om discussies, reviews & profiel te synchroniseren"
                        }[l];
                    } else if (sub != null && sub.startsWith("Masuk sebagai ")) {
                        String handle = sub.substring("Masuk sebagai ".length());
                        sub = new String[]{
                                "Signed in as " + handle,
                                "Log masuk sebagai " + handle,
                                "Conectado como " + handle,
                                "Connecté en tant que " + handle,
                                "Ingelogd als " + handle
                        }[l];
                    }
                    kw += " account profile login";
                    break;
                case "theme_mode":
                    t = new String[]{"App Theme", "Tema Aplikasi", "Tema de la app", "Thème de l'application", "App-thema"}[l];
                    sub = new String[]{
                            "Light, dark, or match your phone display setting",
                            "Cerah, gelap atau ikut tetapan telefon anda",
                            "Claro, oscuro o según los ajustes del teléfono",
                            "Clair, sombre ou selon les réglages du téléphone",
                            "Licht, donker of volgens je telefooninstelling"
                    }[l];
                    badge = localizeBadgeValue(badge, l);
                    kw += " theme dark light system";
                    break;
                case "app_language":
                    t = new String[]{"App Language", "Bahasa Aplikasi", "Idioma de la app", "Langue de l'application", "App-taal"}[l];
                    sub = new String[]{
                            "Choose interface and voice guidance language",
                            "Pilih bahasa paparan Julang dan panduan suara",
                            "Elige el idioma de la interfaz y guía de voz",
                            "Choisissez la langue de l'interface et de la voix",
                            "Kies de taal voor weergave en spraakbegeleiding"
                    }[l];
                    kw += " language idioma langue taal";
                    break;
                case "high_contrast":
                    t = new String[]{"High Contrast", "Kontras Tinggi", "Alto contraste", "Contraste élevé", "Hoog contrast"}[l];
                    sub = new String[]{
                            "Sharpen borders and readability on text and primary buttons",
                            "Tingkatkan kejelasan sempadan serta teks dan butang utama",
                            "Refuerza bordes y contraste de textos y botones principales",
                            "Renforce les bordures et la lisibilité des textes et boutons",
                            "Verscherp randen en leesbaarheid van tekst en knoppen"
                    }[l];
                    badge = localizeToggleBadge(it.toggleValue, l);
                    kw += " contrast high accessibility";
                    break;
                case "density":
                    t = new String[]{"Layout Density", "Ketumpatan Susunan", "Densidad de diseño", "Densité d'affichage", "Indelingsdichtheid"}[l];
                    sub = new String[]{
                            "Adjust list spacing while preserving comfortable touch targets",
                            "Laraskan jarak senarai tanpa mengecilkan sasaran sentuhan",
                            "Ajusta el espaciado de listas manteniendo controles cómodos",
                            "Ajustez l'espacement des listes tout en gardant des cibles faciles",
                            "Pas lijstafstand aan met ruime aanraakvlakken"
                    }[l];
                    badge = it.statusBadge != null && it.statusBadge.contains("Ringkas")
                            ? new String[]{"Compact", "Padat", "Compacto", "Compact", "Compact"}[l]
                            : new String[]{"Comfortable", "Selesa", "Cómodo", "Confortable", "Comfortabel"}[l];
                    break;
                case "text_scale":
                    t = new String[]{"Text Size", "Saiz Teks", "Tamaño del texto", "Taille du texte", "Tekstgrootte"}[l];
                    sub = new String[]{
                            "Scale app text safely up to 200%",
                            "Skala teks aplikasi dengan selamat hingga 200%",
                            "Escala el texto hasta un 200%",
                            "Agrandissez le texte jusqu'à 200 %",
                            "Vergroot apptekst veilig tot 200%"
                    }[l];
                    break;
                case "bold_readability":
                    t = new String[]{"Bold Text", "Teks Tebal", "Texto en negrita", "Texte en gras", "Vette tekst"}[l];
                    sub = new String[]{
                            "Increase font weight across lists and buttons",
                            "Tebalkan fon untuk bacaan lebih jelas",
                            "Aumenta el grosor de las fuentes en listas y botones",
                            "Épaississez les polices pour une lecture plus nette",
                            "Maak tekst dikker in lijsten en knoppen"
                    }[l];
                    break;
                case "larger_targets":
                    t = new String[]{"Larger Touch Targets", "Sasaran Sentuhan Besar", "Controles más grandes", "Cibles tactiles agrandies", "Grotere aanraakvlakken"}[l];
                    sub = new String[]{
                            "Enlarge buttons and switches for easier tapping",
                            "Besarkan butang dan suis agar lebih mudah ditekan",
                            "Amplía botones e interruptores para tocar más fácil",
                            "Agrandissez boutons et interrupteurs pour un appui plus sûr",
                            "Vergroot knoppen en schakelaars voor makkelijker tikken"
                    }[l];
                    badge = it.toggleValue
                            ? new String[]{"Larger", "Lebih besar", "Más grande", "Agrandie", "Groter"}[l]
                            : new String[]{"Standard", "Biasa", "Estándar", "Standard", "Standaard"}[l];
                    break;
                case "handedness":
                    t = new String[]{"One-Handed Layout", "Susunan Satu Tangan", "Diseño a una mano", "Disposition à une main", "Bediening met één hand"}[l];
                    sub = new String[]{
                            "Align primary controls to your right or left thumb",
                            "Laraskan kawalan utama ke sisi kanan atau kiri",
                            "Alinea controles principales a tu mano derecha o izquierda",
                            "Placez les commandes principales côté droit ou gauche",
                            "Zet hoofdbediening aan je linker- of rechterduim"
                    }[l];
                    badge = it.statusBadge != null && it.statusBadge.contains("Kiri")
                            ? new String[]{"Left Hand", "Tangan Kiri", "Mano izquierda", "Main gauche", "Linkerhand"}[l]
                            : new String[]{"Right Hand", "Tangan Kanan", "Mano derecha", "Main droite", "Rechterhand"}[l];
                    break;
                case "sound_feedback":
                    t = new String[]{"Sound Feedback", "Maklum Balas Bunyi", "Sonidos táctiles", "Retours sonores", "Geluidsfeedback"}[l];
                    sub = new String[]{
                            "Subtle audio cues for primary actions",
                            "Kesan bunyi ringan untuk tindakan penting",
                            "Sonidos breves para acciones clave",
                            "Sons discrets lors des actions principales",
                            "Subtiele geluiden bij belangrijke acties"
                    }[l];
                    break;
                case "haptics":
                    t = new String[]{"Tactile Haptics", "Getaran Taktil", "Vibración háptica", "Retour haptique", "Voelbare trilling"}[l];
                    sub = new String[]{
                            "Gentle vibration when tapping tactile buttons",
                            "Getaran halus semasa menekan butang taktil",
                            "Vibración suave al pulsar botones",
                            "Légère vibration sur les boutons tactiles",
                            "Lichte trilling bij tactiele knoppen"
                    }[l];
                    break;
                case "reduced_motion":
                    t = new String[]{"Reduce Motion", "Kurangkan Gerakan", "Reducir movimiento", "Réduire les animations", "Beweging verminderen"}[l];
                    sub = new String[]{
                            "Pause decorative animations and follow system animator scale",
                            "Hentikan animasi hiasan dan ikut tetapan pergerakan peranti",
                            "Detiene animaciones decorativas y sigue el ajuste del sistema",
                            "Désactive les animations décoratives selon l'appareil",
                            "Pauzeer decoratieve animaties en volg systeembeweging"
                    }[l];
                    badge = localizeOverrideBadge(badge, l);
                    break;
                case "decorative_animation":
                    t = new String[]{"Decorative Motion", "Animasi Hiasan", "Animación decorativa", "Animations décoratives", "Decoratieve animatie"}[l];
                    sub = new String[]{
                            "Extra expressive animations when Reduce Motion is off",
                            "Animasi tambahan apabila mod Kurangkan Gerakan dimatikan",
                            "Animaciones extra cuando Reducir movimiento está desactivado",
                            "Animations expressives quand la réduction est désactivée",
                            "Extra animaties wanneer Beweging verminderen uit staat"
                    }[l];
                    break;
                case "mascot_floating":
                    t = new String[]{"Show Julang Companion", "Tunjukkan Pendamping Julang", "Mostrar compañero Julang", "Afficher la mascotte Julang", "Julang-mascotte tonen"}[l];
                    sub = new String[]{
                            "Show the mascot button on the map to open Julang AI",
                            "Tunjukkan butang maskot pada peta untuk membuka Julang AI",
                            "Muestra el botón de la mascota en el mapa para abrir Julang AI",
                            "Affiche le bouton de la mascotte sur la carte pour ouvrir Julang AI",
                            "Toon de mascotteknop op de kaart om Julang AI te openen"
                    }[l];
                    break;
                case "mascot_snippets":
                    t = new String[]{"Proactive Companion Tips", "Tip Proaktif Maskot", "Consejos del compañero", "Conseils de la mascotte", "Proactieve tips van mascotte"}[l];
                    sub = new String[]{
                            "Show brief contextual travel tips next to Julang",
                            "Paparkan tip perjalanan ringkas di sisi Julang",
                            "Muestra breves consejos contextuales junto a Julang",
                            "Affiche de brefs conseils contextuels avec Julang",
                            "Toon korte contextuele tips naast Julang"
                    }[l];
                    break;
                case "simplified_map":
                    t = new String[]{"Simplified Map Style", "Gaya Peta Ringkas", "Mapa simplificado", "Carte simplifiée", "Vereenvoudigde kaart"}[l];
                    sub = new String[]{
                            "Reduce map background clutter for clearer labels",
                            "Kurangkan butiran latar peta untuk paparan lebih jelas",
                            "Reduce detalles de fondo para ver las etiquetas mejor",
                            "Allégez le fond de carte pour plus de lisibilité",
                            "Minder achtergronddetails voor duidelijkere labels"
                    }[l];
                    break;
                case "route_audio":
                    t = new String[]{"Navigation Voice Guidance", "Panduan Suara Laluan", "Guía de voz en ruta", "Guidage vocal", "Spraakbegeleiding"}[l];
                    sub = new String[]{
                            "Control turn-by-turn spoken instruction frequency",
                            "Atur kekerapan arahan suara semasa navigasi aktif",
                            "Controla la frecuencia de indicaciones habladas",
                            "Réglez la fréquence des instructions vocales",
                            "Stel in hoe vaak gesproken instructies klinken"
                    }[l];
                    badge = localizeRouteBadge(badge, l);
                    break;
                case "weather_provider":
                    t = new String[]{"Weather Forecast", "Ramalan Cuaca", "Pronóstico del tiempo", "Prévisions météo", "Weersverwachting"}[l];
                    sub = new String[]{
                            "Destination weather forecasts and BMKG early warnings",
                            "Ramalan cuaca destinasi dan amaran awal BMKG",
                            "Pronósticos locales y alertas tempranas BMKG",
                            "Prévisions météo des sites et alertes BMKG",
                            "Lokale weersvoorspellingen en BMKG-waarschuwingen"
                    }[l];
                    badge = it.supportedNow
                            ? new String[]{"Active", "Aktif", "Activo", "Actif", "Actief"}[l]
                            : new String[]{"Available", "Tersedia", "Disponible", "Disponible", "Beschikbaar"}[l];
                    break;
                case "wifi_only_downloads":
                    t = new String[]{"Wi-Fi Only Downloads", "Muat Turun Wi-Fi Sahaja", "Solo descargas por Wi-Fi", "Téléchargements Wi-Fi uniquement", "Alleen downloaden via Wi-Fi"}[l];
                    sub = new String[]{
                            "Use Wi-Fi for offline map and 3D landmark packs",
                            "Gunakan Wi-Fi semasa memuat turun peta dan aset 3D",
                            "Usa Wi-Fi al descargar mapas sin conexión y paquetes 3D",
                            "Utilisez le Wi-Fi pour les cartes et packs 3D hors ligne",
                            "Gebruik Wi-Fi voor offline kaarten en 3D-pakketten"
                    }[l];
                    break;
                case "offline_packs":
                    t = new String[]{"Offline & 3D Packs", "Pek Luar Talian & 3D", "Paquetes sin conexión y 3D", "Packs hors ligne et 3D", "Offline & 3D-pakketten"}[l];
                    sub = new String[]{
                            "Manage cultural landmark assets for offline travel",
                            "Urus aset tapak budaya untuk akses luar talian",
                            "Gestiona recursos culturales para usar sin conexión",
                            "Gérez les ressources 3D des sites hors ligne",
                            "Beheer culturele 3D-bestanden voor offline gebruik"
                    }[l];
                    badge = it.supportedNow
                            ? new String[]{"Available", "Tersedia", "Disponible", "Disponible", "Beschikbaar"}[l]
                            : new String[]{"Not ready", "Belum sedia", "No listo", "Indisponible", "Niet gereed"}[l];
                    break;
                case "legacy_conversations":
                    t = new String[]{"Older Discussion Archive", "Arkib Perbincangan Lama", "Archivo de conversaciones anteriores", "Archives des anciennes discussions", "Archief van eerdere gesprekken"}[l];
                    sub = new String[]{
                            "Read older conversations stored only on this device",
                            "Baca perbualan lama yang disimpan hanya pada peranti ini",
                            "Lee conversaciones anteriores guardadas solo en este dispositivo",
                            "Lisez les anciennes conversations conservées sur cet appareil",
                            "Lees eerdere gesprekken die alleen op dit apparaat staan"
                    }[l];
                    break;
                case "remote_ai_consent":
                    t = new String[]{"Cloud AI Assistant", "Pembantu AI Awan", "Asistente IA en la nube", "Assistant IA cloud", "Cloud-AI-assistent"}[l];
                    sub = new String[]{
                            "Allow generative AI replies while signed in",
                            "Benarkan jawapan AI generatif semasa log masuk",
                            "Permite respuestas de IA en la nube al iniciar sesión",
                            "Autorisez les réponses IA cloud lorsque connecté",
                            "Sta generatieve AI-antwoorden toe indien ingelogd"
                    }[l];
                    badge = it.toggleValue
                            ? new String[]{"Active", "Aktif", "Activo", "Actif", "Actief"}[l]
                            : new String[]{"Offline only", "Luar talian sahaja", "Solo sin conexión", "Hors ligne", "Alleen offline"}[l];
                    break;
                case "local_ai_packs":
                    t = new String[]{"On-Device AI & History", "AI Peranti & Sejarah", "IA en dispositivo e historial", "IA locale et historique", "Lokale AI & geschiedenis"}[l];
                    sub = new String[]{
                            "Local summaries and conversation history",
                            "Ringkasan setempat dan sejarah perbualan",
                            "Resúmenes locales e historial de chat",
                            "Résumés locaux et historique des conversations",
                            "Lokale samenvattingen en gespreksgeschiedenis"
                    }[l];
                    badge = new String[]{"Available", "Tersedia", "Disponible", "Disponible", "Beschikbaar"}[l];
                    break;
                case "notif_weather":
                    t = new String[]{"Weather Alerts", "Amaran Cuaca", "Alertas de clima", "Alertes météo", "Weerswaarschuwingen"}[l];
                    sub = new String[]{"Notify on weather changes at destinations", "Maklumkan perubahan cuaca di destinasi", "Avisa sobre cambios de clima en destinos", "Prévenir des changements météo à destination", "Waarschuw bij weersverandering op bestemming"}[l];
                    break;
                case "notif_community":
                    t = new String[]{"Community Replies", "Balasan Komuniti", "Respuestas del foro", "Réponses communauté", "Forumreacties"}[l];
                    sub = new String[]{"Notify on new replies to your posts", "Maklumkan komen baharu pada kiriman anda", "Avisa cuando respondan a tus hilos", "Prévenir des nouvelles réponses à vos sujets", "Meld nieuwe reacties op je berichten"}[l];
                    break;
                case "notif_general":
                    t = new String[]{"Travel Tips", "Panduan Perjalanan", "Guías de viaje", "Conseils de voyage", "Reistips"}[l];
                    sub = new String[]{"Light reminders for new routes and sites", "Peringatan ringan untuk laluan atau tapak baharu", "Recordatorios leves para rutas y sitios", "Rappels légers pour itinéraires et sites", "Lichte meldingen voor routes en locaties"}[l];
                    break;
                case "notif_test":
                    t = new String[]{"Send Test Notification", "Hantar Notifikasi Uji", "Enviar notificación de prueba", "Envoyer une notification test", "Testmelding verzenden"}[l];
                    sub = new String[]{"Preview notification delivery on this phone", "Semak paparan notifikasi di peranti ini", "Comprueba notificaciones en este dispositivo", "Vérifiez l'affichage des notifications", "Controleer meldingen op dit apparaat"}[l];
                    badge = new String[]{"Test Now", "Uji Sekarang", "Probar ahora", "Tester", "Nu testen"}[l];
                    break;
                case "system_permissions":
                    t = new String[]{"Location, Camera & Mic Permissions", "Kebenaran Lokasi, Kamera & Mikrofon", "Permisos de ubicación, cámara y mic", "Autorisations position, caméra et micro", "Toestemmingen locatie, camera & microfoon"}[l];
                    badge = new String[]{"Open Settings", "Buka Tetapan", "Abrir ajustes", "Ouvrir réglages", "Instellingen"}[l];
                    break;
                case "sensor_diagnostics":
                    t = new String[]{"Device Sensor Diagnostics", "Diagnostik Sensor Peranti", "Diagnóstico de sensores", "Diagnostic des capteurs", "Sensordiagnostiek"}[l];
                    sub = new String[]{"Inspect GPS, compass, barometer, network, mic, steps, and nearby", "Semak status GPS, kompas, barometer, rangkaian, suara dan langkah", "Comprueba GPS, brújula, barómetro, red, voz y pasos", "Vérifiez GPS, boussole, baromètre, réseau, voix et pas", "Controleer GPS, kompas, barometer, netwerk, mic en stappen"}[l];
                    badge = new String[]{"Inspect", "Semak", "Comprobar", "Vérifier", "Controleren"}[l];
                    break;
                case "credits_sources":
                    t = new String[]{"Credits & Data Licenses", "Kredit & Lesen Data", "Créditos y licencias", "Crédits et licences", "Bronnen & licenties"}[l];
                    badge = new String[]{"View", "Lihat", "Ver", "Voir", "Bekijken"}[l];
                    break;
                case "reset_defaults":
                    t = new String[]{"Restore Default Settings", "Pulihkan Tetapan Awal", "Restablecer valores", "Rétablir les réglages", "Standaardwaarden herstellen"}[l];
                    sub = new String[]{"Reset display, accessibility, and preferences", "Tetapkan semula paparan, kebolehcapaian dan keutamaan", "Restablece apariencia, accesibilidad y preferencias", "Réinitialise l'affichage, l'accessibilité et les préférences", "Herstel weergave, toegankelijkheid en voorkeuren"}[l];
                    badge = new String[]{"Reset", "Tetap Semula", "Restablecer", "Réinitialiser", "Herstellen"}[l];
                    break;
                default:
                    break;
            }
            out.add(new Item(it.id, it.category, t, sub, kw, it.controlKind, it.supportedNow, it.toggleValue, badge, it.iconName));
        }
        return out;
    }

    private static String localizeToggleBadge(boolean on, int l) {
        return on
                ? new String[]{"On", "Aktif", "Activado", "Activé", "Aan"}[l]
                : new String[]{"Off", "Dimatikan", "Desactivado", "Désactivé", "Uit"}[l];
    }

    private static String localizeBadgeValue(String badge, int l) {
        if ("Terang".equals(badge)) return new String[]{"Light", "Cerah", "Claro", "Clair", "Licht"}[l];
        if ("Gelap".equals(badge)) return new String[]{"Dark", "Gelap", "Oscuro", "Sombre", "Donker"}[l];
        return new String[]{"Follow Phone", "Ikut Telefon", "Seguir teléfono", "Suivre l'appareil", "Volg apparaat"}[l];
    }

    private static String localizeOverrideBadge(String badge, int l) {
        if ("Pilihanmu".equals(badge)) return new String[]{"Custom", "Pilihan anda", "Personalizado", "Personnalisé", "Aangepast"}[l];
        return new String[]{"Phone default", "Ikut telefon", "Del sistema", "Par défaut", "Apparaatstandaard"}[l];
    }

    private static String localizeRouteBadge(String badge, int l) {
        if ("Bisukan".equals(badge)) return new String[]{"Muted", "Bisukan", "Silenciado", "Muet", "Gedempt"}[l];
        if ("Panduan Lengkap".equals(badge)) return new String[]{"Full Guidance", "Panduan Lengkap", "Guía completa", "Guidage complet", "Volledig advies"}[l];
        return new String[]{"Essential Alerts", "Amaran Penting", "Alertas clave", "Alertes essentielles", "Belangrijke meldingen"}[l];
    }

    private static String languageLabel(String tag) {
        if (tag == null) return "Bahasa Indonesia";
        String lower = tag.toLowerCase(java.util.Locale.ROOT);
        if (lower.startsWith("en")) return "English";
        if (lower.startsWith("ms")) return "Bahasa Melayu";
        if (lower.startsWith("es")) return "Español";
        if (lower.startsWith("fr")) return "Français";
        if (lower.startsWith("nl")) return "Nederlands";
        return "Bahasa Indonesia";
    }

    private static String themeLabel(PreferencesContract.ThemeMode mode) {
        if (mode == PreferencesContract.ThemeMode.LIGHT) {
            return "Terang";
        }
        if (mode == PreferencesContract.ThemeMode.DARK) {
            return "Gelap";
        }
        return "Ikuti Ponsel";
    }

    private static String overrideLabel(PreferencesContract.OverrideState state) {
        return state == PreferencesContract.OverrideState.USER_OVERRIDE
                ? "Pilihanmu" : "Ikuti ponsel";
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
