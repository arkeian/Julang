package com.example.julang.data;

import android.content.Context;
import android.location.Location;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.example.julang.util.GeoUtils;
import com.example.julang.util.ImageUtils;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Analisis budaya dengan Gemini Interactions API.
 * Key tidak pernah dicatat ke log.
 */
public class GeminiCultureAnalyzer {

    private static final String TAG = "GeminiCulture";
    private static final ExecutorService EXEC = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());

    public interface Callback {
        void onSuccess(AiResult result);

        void onError(String message);
    }

    private final Context context;
    private final String apiKey;
    private final String model;
    private final CultureRepository repository;

    public GeminiCultureAnalyzer(Context context, String apiKey, String model,
                                 CultureRepository repository) {
        this.context = context.getApplicationContext();
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.model = model == null || model.trim().isEmpty()
                ? AppConfig.DEFAULT_GEMINI_MODEL : model.trim();
        this.repository = repository;
    }

    public void analyze(android.graphics.Bitmap bitmap, CulturePlace nearest,
                        Location location, WeatherData weather, Callback callback) {
        if (apiKey.isEmpty()) {
            callback.onError("Gemini API key belum diatur");
            return;
        }
        EXEC.execute(() -> {
            try {
                String base64 = ImageUtils.toBase64Jpeg(
                        ImageUtils.scaleDown(bitmap, 1024), 82);
                String body = buildBody(base64, nearest, location, weather);
                Map<String, String> headers = new HashMap<>();
                headers.put("x-goog-api-key", apiKey);
                headers.put("Api-Revision", AppConfig.GEMINI_API_REVISION);
                HttpFetcher.postJson(AppConfig.GEMINI_INTERACTIONS, body, headers,
                        new HttpFetcher.Callback() {
                            @Override
                            public void onSuccess(String response) {
                                try {
                                    AiResult result = parse(response);
                                    main.post(() -> callback.onSuccess(result));
                                } catch (Exception e) {
                                    String msg = friendlyError(e.getMessage());
                                    Log.w(TAG, msg);
                                    main.post(() -> callback.onError(msg));
                                }
                            }

                            @Override
                            public void onError(String message) {
                                String msg = friendlyError(message);
                                Log.w(TAG, msg);
                                main.post(() -> callback.onError(msg));
                            }
                        });
            } catch (Exception e) {
                String msg = "Gagal menyiapkan foto: " + safe(e);
                Log.w(TAG, msg);
                main.post(() -> callback.onError(msg));
            }
        });
    }

    private String buildBody(String base64, CulturePlace nearest, Location location,
                             WeatherData weather) throws Exception {
        String system = "Anda adalah pemandu budaya Indonesia untuk aplikasi Julang. "
                + "Tugas Anda mengenali destinasi budaya atau kategori budaya dari foto pengguna, "
                + "lalu memberi penjelasan singkat yang akurat dan sopan dalam Bahasa Indonesia. "
                + "Jangan mengarang nama tempat jika tidak yakin. Jika ragu, gunakan category "
                + "dan confidence rendah, serta matchedPlaceId kosong. Hasil ini bukan sumber "
                + "akademik; ingatkan pengguna untuk memverifikasi informasi penting.";

        StringBuilder ctx = new StringBuilder();
        if (location != null) {
            ctx.append(String.format(Locale.US, "Lokasi pengguna: %.5f, %.5f.\n",
                    location.getLatitude(), location.getLongitude()));
        }
        if (nearest != null) {
            ctx.append("Destinasi terdekat/terpilih: ").append(nearest.name)
                    .append(" (").append(nearest.region).append(", ")
                    .append(nearest.category).append("), ID: ")
                    .append(nearest.id);
            if (location != null) {
                ctx.append(", jarak ").append(GeoUtils.fmtJarak(nearest.distanceMeters(location)));
            }
            ctx.append(".\n");
        }
        if (weather != null) {
            ctx.append("Cuaca saat ini: ").append(weather.currentLabel())
                    .append(", ").append(Math.round(weather.temperature)).append("°C.\n");
        }
        ctx.append("Daftar ID destinasi yang dikenal: ");
        List<CulturePlace> all = repository.getPlaces();
        for (int i = 0; i < all.size(); i++) {
            CulturePlace p = all.get(i);
            ctx.append(p.id).append("=").append(p.name).append(" (").append(p.region).append(")");
            if (i < all.size() - 1) {
                ctx.append("; ");
            }
        }
        ctx.append("\n\nAnalisis foto ini. Pilih matchedPlaceId dari daftar bila yakin, "
                + "atau kosongkan bila tidak. Jelaskan nilai budaya dan tata krama yang relevan.");

        JSONObject root = new JSONObject();
        root.put("model", model);
        root.put("system_instruction", system);
        JSONArray input = new JSONArray();
        input.put(new JSONObject().put("type", "text").put("text", ctx.toString()));
        input.put(new JSONObject().put("type", "image")
                .put("data", base64)
                .put("mime_type", "image/jpeg"));
        root.put("input", input);
        JSONObject generation = new JSONObject();
        generation.put("thinking_level", "minimal");
        generation.put("max_output_tokens", 900);
        root.put("generation_config", generation);

        JSONObject schema = new JSONObject();
        schema.put("type", "object");
        JSONObject props = new JSONObject();
        props.put("placeName", new JSONObject().put("type", "string"));
        props.put("category", new JSONObject().put("type", "string"));
        props.put("confidence", new JSONObject().put("type", "integer"));
        props.put("description", new JSONObject().put("type", "string"));
        props.put("matchedPlaceId", new JSONObject().put("type", "string"));
        props.put("bestPhotoSpot", new JSONObject().put("type", "string"));
        props.put("notes", new JSONObject().put("type", "string"));
        props.put("culturalValues", new JSONObject()
                .put("type", "array")
                .put("items", new JSONObject().put("type", "string")));
        props.put("etiquette", new JSONObject()
                .put("type", "array")
                .put("items", new JSONObject().put("type", "string")));
        schema.put("properties", props);
        schema.put("required", new JSONArray()
                .put("placeName").put("category").put("confidence")
                .put("description").put("matchedPlaceId").put("culturalValues")
                .put("etiquette").put("bestPhotoSpot").put("notes"));
        root.put("response_format", new JSONObject()
                .put("type", "text")
                .put("mime_type", "application/json")
                .put("schema", schema));
        return root.toString();
    }

    private AiResult parse(String response) throws Exception {
        JSONObject root = new JSONObject(response);
        if (root.has("error")) {
            JSONObject error = root.optJSONObject("error");
            throw new Exception(error == null ? "Gemini error" : error.optString("message"));
        }
        String text = "";
        JSONArray steps = root.optJSONArray("steps");
        if (steps != null) {
            for (int i = steps.length() - 1; i >= 0; i--) {
                JSONObject step = steps.optJSONObject(i);
                if (step == null || !"model_output".equals(step.optString("type"))) {
                    continue;
                }
                JSONArray content = step.optJSONArray("content");
                if (content == null) {
                    continue;
                }
                StringBuilder sb = new StringBuilder();
                for (int j = 0; j < content.length(); j++) {
                    JSONObject part = content.optJSONObject(j);
                    if (part != null && "text".equals(part.optString("type"))) {
                        sb.append(part.optString("text", ""));
                    }
                }
                if (sb.length() > 0) {
                    text = sb.toString();
                    break;
                }
            }
        }
        if (text.trim().isEmpty()) {
            throw new Exception("Gemini tidak mengembalikan teks jawaban");
        }
        String clean = text.trim();
        int first = clean.indexOf('{');
        int last = clean.lastIndexOf('}');
        if (first >= 0 && last > first) {
            clean = clean.substring(first, last + 1);
        }
        AiResult result = AiResult.fromJson(new JSONObject(clean), false);
        CulturePlace matched = repository.byId(result.matchedPlaceId);
        if (matched == null) {
            matched = findByPlaceName(result.placeName);
        }
        if (matched != null) {
            result.matchedPlaceId = matched.id;
            if (result.placeName == null || result.placeName.trim().isEmpty()) {
                result.placeName = matched.name;
            }
            if (result.category == null || result.category.trim().isEmpty()) {
                result.category = matched.category;
            }
        }
        if (result.notes == null || result.notes.trim().isEmpty()) {
            result.notes = "Verifikasi informasi budaya dari sumber resmi sebelum digunakan.";
        }
        return result;
    }

    private CulturePlace findByPlaceName(String name) {
        if (name == null) {
            return null;
        }
        String n = name.toLowerCase(Locale.ROOT).trim();
        for (CulturePlace p : repository.getPlaces()) {
            if (n.equals(p.name.toLowerCase(Locale.ROOT))
                    || n.contains(p.name.toLowerCase(Locale.ROOT))) {
                return p;
            }
        }
        return null;
    }

    private String friendlyError(String raw) {
        String m = raw == null ? "" : raw.toLowerCase(Locale.ROOT);
        if (m.contains("401") || m.contains("403") || m.contains("permission")
                || m.contains("api key")) {
            return "API key Gemini tidak valid atau tidak punya izin.";
        }
        if (m.contains("429") || m.contains("quota")) {
            return "Kuota Gemini habis. Coba lagi nanti.";
        }
        if (m.contains("404") || m.contains("not found")) {
            return "Model Gemini tidak ditemukan. Periksa nama model.";
        }
        if (m.contains("timeout") || m.contains("failed to connect")
                || m.contains("unable to resolve") || m.contains("network")) {
            return "Tidak dapat menghubungi Gemini. Periksa internet.";
        }
        return "Gemini gagal: " + (raw == null || raw.isEmpty() ? "kesalahan tidak diketahui" : raw);
    }

    private String safe(Exception e) {
        return e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
    }
}
