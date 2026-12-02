package com.example.julang.data;

import android.content.Context;
import android.location.Location;
import android.os.Handler;
import android.os.Looper;

import com.example.julang.util.GeoUtils;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.label.ImageLabel;
import com.google.mlkit.vision.label.ImageLabeler;
import com.google.mlkit.vision.label.ImageLabeling;
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/** Fallback AI on-device memakai ML Kit Image Labeling. */
public class MlKitCultureAnalyzer {

    public interface Callback {
        void onSuccess(AiResult result);

        void onError(String message);
    }

    private static final Set<String> HERITAGE_WORDS = new HashSet<>(Arrays.asList(
            "temple", "monument", "historic", "heritage", "architecture", "palace",
            "mosque", "shrine", "church", "building", "stone", "ruin", "tourist",
            "attraction", "landmark", "traditional", "village", "house", "tower",
            "castle", "fort", "statue", "archaeological", "culture"));

    private final Context context;
    private final CultureRepository repository;
    private final Handler main = new Handler(Looper.getMainLooper());

    public MlKitCultureAnalyzer(Context context, CultureRepository repository) {
        this.context = context.getApplicationContext();
        this.repository = repository;
    }

    public void analyze(android.graphics.Bitmap bitmap, CulturePlace nearest,
                        Location location, WeatherData weather, String fallbackReason,
                        Callback callback) {
        if (bitmap == null) {
            callback.onError("Foto tidak tersedia");
            return;
        }
        ImageLabelerOptions options = new ImageLabelerOptions.Builder()
                .setConfidenceThreshold(0.35f)
                .build();
        ImageLabeler labeler = ImageLabeling.getClient(options);
        labeler.process(InputImage.fromBitmap(bitmap, 0))
                .addOnSuccessListener(labels -> {
                    labeler.close();
                    AiResult result = build(labels, nearest, location, weather, fallbackReason);
                    main.post(() -> callback.onSuccess(result));
                })
                .addOnFailureListener(e -> {
                    labeler.close();
                    main.post(() -> callback.onError(
                            "ML Kit gagal: " + (e.getMessage() == null
                                    ? e.getClass().getSimpleName() : e.getMessage())));
                });
    }

    private AiResult build(List<ImageLabel> labels, CulturePlace nearest, Location location,
                           WeatherData weather, String fallbackReason) {
        labels.sort((a, b) -> Float.compare(b.getConfidence(), a.getConfidence()));
        AiResult r = new AiResult();
        r.offline = true;
        r.rawLabels = new ArrayList<>();
        StringBuilder labelText = new StringBuilder();
        boolean heritageVisual = false;
        float topConfidence = 0;
        for (int i = 0; i < labels.size() && i < 8; i++) {
            ImageLabel l = labels.get(i);
            int pct = Math.round(l.getConfidence() * 100);
            r.rawLabels.add(l.getText() + " (" + pct + "%)");
            if (i == 0) {
                topConfidence = l.getConfidence();
            }
            labelText.append(translate(l.getText())).append(", ");
            if (HERITAGE_WORDS.contains(l.getText().toLowerCase(Locale.ROOT))) {
                heritageVisual = true;
            }
        }
        if (labelText.length() > 2) {
            labelText.setLength(labelText.length() - 2);
        }

        CulturePlace match = null;
        double distance = -1;
        if (nearest != null && location != null) {
            distance = nearest.distanceMeters(location);
        }
        // Destinasi yang dipilih pengguna tetap dipakai sebagai konteks jika GPS belum ada.
        if (nearest != null && (location == null || distance <= 5000)
                && (heritageVisual || labels.isEmpty() || location == null)) {
            match = nearest;
        } else if (nearest != null && distance >= 0 && distance <= 1000) {
            match = nearest;
        }

        r.confidence = match != null
                ? Math.max(45, Math.min(85, Math.round(topConfidence * 100)))
                : Math.max(20, Math.round(topConfidence * 100));

        if (match != null) {
            r.matchedPlaceId = match.id;
            r.placeName = match.name;
            r.category = match.category;
            r.description = match.description;
            r.culturalValues = new ArrayList<>(match.tags);
            r.etiquette = new ArrayList<>(match.etiquette);
            r.bestPhotoSpot = match.bestTime == null || match.bestTime.isEmpty()
                    ? "Cari sudut yang memperlihatkan detail arsitektur dan cahaya alami."
                    : "Waktu terbaik: " + match.bestTime + ". Cari sudut dengan cahaya alami.";
        } else {
            r.placeName = "Belum teridentifikasi";
            r.category = heritageVisual ? "Arsitektur / situs bersejarah" : "Budaya";
            r.description = "Foto ini menampilkan " +
                    (labelText.length() == 0 ? "objek yang belum bisa dikenali" : labelText.toString())
                    + ". Dari label visual, objek ini tampak berkaitan dengan bangunan, "
                    + "arsitektur, atau lanskap budaya. " + nearestSuggestion(location);
            r.culturalValues = new ArrayList<>(Arrays.asList("Arsitektur", "Sejarah", "Lanskap budaya"));
            r.etiquette = new ArrayList<>(Arrays.asList("Hormati area sekitar", "Jangan menyentuh artefak",
                    "Ikuti arahan pemandu lokal"));
            r.bestPhotoSpot = "Ambil foto dari jarak yang aman dengan cahaya alami.";
        }

        if (weather != null) {
            r.notes = "Analisis on-device (ML Kit). Cuaca " + weather.currentLabel()
                    + " " + Math.round(weather.temperature) + "°C. ";
        } else {
            r.notes = "Analisis on-device (ML Kit). ";
        }
        if (fallbackReason != null && !fallbackReason.isEmpty()) {
            r.notes += fallbackReason + " ";
        }
        r.notes += "Hasil ini perkiraan visual, bukan identifikasi resmi. "
                + "Verifikasi dengan pemandu atau sumber budaya terpercaya.";
        return r;
    }

    private String nearestSuggestion(Location location) {
        if (location == null) {
            return "Aktifkan GPS agar Julang bisa menyarankan destinasi terdekat.";
        }
        List<CulturePlace> nearest = repository.nearest(location, 3);
        if (nearest.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder("Destinasi budaya terdekat: ");
        for (int i = 0; i < nearest.size(); i++) {
            CulturePlace p = nearest.get(i);
            sb.append(p.name).append(" (").append(GeoUtils.fmtJarak(p.distanceMeters(location)))
                    .append(")");
            if (i < nearest.size() - 1) {
                sb.append(", ");
            }
        }
        sb.append(".");
        return sb.toString();
    }

    private String translate(String label) {
        String l = label == null ? "" : label.toLowerCase(Locale.ROOT);
        switch (l) {
            case "temple":
                return "candi/kuil";
            case "monument":
                return "monumen";
            case "historic site":
            case "historic":
                return "situs sejarah";
            case "architecture":
                return "arsitektur";
            case "palace":
                return "istana/keraton";
            case "mosque":
                return "masjid";
            case "shrine":
                return "tempat suci";
            case "building":
                return "bangunan";
            case "stone":
                return "batu";
            case "wood":
                return "kayu";
            case "mountain":
                return "gunung/pegunungan";
            case "lake":
                return "danau";
            case "village":
                return "desa";
            case "traditional":
                return "tradisional";
            case "landmark":
                return "landmark";
            case "tourist attraction":
                return "objek wisata";
            case "statue":
                return "patung";
            case "ruin":
                return "reruntuhan";
            case "fort":
                return "benteng";
            default:
                return l;
        }
    }
}

