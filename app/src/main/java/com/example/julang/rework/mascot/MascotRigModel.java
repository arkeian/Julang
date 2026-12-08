package com.example.julang.rework.mascot;

import com.example.julang.rework.core.contracts.ContractIds;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Pure-Java parser & immutable holder for the articulated Julang vector rig JSON (`julang_rig_v1.json`, schema v2).
 * Includes exact v27 cubic Bezier parts AND matched-topology 19-point cubic Bezier morph keyframes
 * (`near_up`/`mid`/`down`, `far_up`/`mid`/`down`, `wave_a`/`wave_b`).
 */
public final class MascotRigModel {

    public static final String EXPECTED_MASTER_SHA256 =
            "e17e2f55747736e68db8513910ee23384511d75009b30bfd669654567e63e399";
    public static final int EXPECTED_MORPH_VERTEX_COUNT = 19;

    public static final class Pivot {
        public final float x;
        public final float y;

        public Pivot(float x, float y) {
            this.x = x;
            this.y = y;
        }
    }

    public static final class Part {
        public final String id;
        public final String pathData;
        public final int fillArgb;
        public final String clipId;

        public Part(String id, String pathData, int fillArgb, String clipId) {
            this.id = ContractIds.requireNonBlank("id", id);
            this.pathData = ContractIds.requireNonBlank("pathData", pathData);
            this.fillArgb = fillArgb;
            this.clipId = clipId == null || clipId.trim().isEmpty() ? null : clipId.trim();
        }
    }

    public static final class WingTierKeyframe {
        public final float[] primaryFlat;   // 19 * 2 floats [x0,y0, x1,y1, ...]
        public final float[] secondaryFlat;
        public final float[] coverFlat;

        public WingTierKeyframe(float[] primaryFlat, float[] secondaryFlat, float[] coverFlat) {
            this.primaryFlat = primaryFlat;
            this.secondaryFlat = secondaryFlat;
            this.coverFlat = coverFlat;
        }
    }

    private final int schemaVersion;
    private final String masterSvgSha256;
    private final float viewBoxMinX;
    private final float viewBoxMinY;
    private final float viewBoxWidth;
    private final float viewBoxHeight;
    private final Map<String, Pivot> pivots;
    private final Map<String, String> clipPaths;
    private final Map<String, Part> parts;
    private final Map<String, Part> reconstructedParts;
    private final Map<String, WingTierKeyframe> morphWings;

    private MascotRigModel(
            int schemaVersion,
            String masterSvgSha256,
            float viewBoxMinX,
            float viewBoxMinY,
            float viewBoxWidth,
            float viewBoxHeight,
            Map<String, Pivot> pivots,
            Map<String, String> clipPaths,
            Map<String, Part> parts,
            Map<String, Part> reconstructedParts,
            Map<String, WingTierKeyframe> morphWings) {
        this.schemaVersion = schemaVersion;
        this.masterSvgSha256 = masterSvgSha256;
        this.viewBoxMinX = viewBoxMinX;
        this.viewBoxMinY = viewBoxMinY;
        this.viewBoxWidth = viewBoxWidth;
        this.viewBoxHeight = viewBoxHeight;
        this.pivots = Collections.unmodifiableMap(pivots);
        this.clipPaths = Collections.unmodifiableMap(clipPaths);
        this.parts = Collections.unmodifiableMap(parts);
        this.reconstructedParts = Collections.unmodifiableMap(reconstructedParts);
        this.morphWings = Collections.unmodifiableMap(morphWings);
    }

    public static MascotRigModel fromStream(InputStream stream) {
        try (InputStreamReader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
            return fromJsonObject(root);
        } catch (Exception ex) {
            throw new IllegalArgumentException("Failed to parse mascot rig JSON", ex);
        }
    }

    public static MascotRigModel fromJsonString(String rawJson) {
        JsonObject root = JsonParser.parseString(rawJson).getAsJsonObject();
        return fromJsonObject(root);
    }

    private static MascotRigModel fromJsonObject(JsonObject root) {
        int schemaVersion = root.get("schemaVersion").getAsInt();
        String sha = root.get("masterSvgSha256").getAsString();
        if (!EXPECTED_MASTER_SHA256.equals(sha)) {
            throw new IllegalArgumentException("Unexpected masterSvgSha256 in rig: " + sha);
        }
        JsonObject vb = root.getAsJsonObject("viewBox");
        float minX = vb.get("minX").getAsFloat();
        float minY = vb.get("minY").getAsFloat();
        float w = vb.get("width").getAsFloat();
        float h = vb.get("height").getAsFloat();
        if (w <= 0f || h <= 0f) {
            throw new IllegalArgumentException("Rig viewBox dimensions must be > 0");
        }

        Map<String, Pivot> pivots = new LinkedHashMap<>();
        JsonObject pivObj = root.getAsJsonObject("pivots");
        for (Map.Entry<String, JsonElement> e : pivObj.entrySet()) {
            JsonObject p = e.getValue().getAsJsonObject();
            pivots.put(e.getKey(), new Pivot(p.get("x").getAsFloat(), p.get("y").getAsFloat()));
        }

        Map<String, String> clips = new LinkedHashMap<>();
        JsonObject clipObj = root.getAsJsonObject("clipPaths");
        for (Map.Entry<String, JsonElement> e : clipObj.entrySet()) {
            clips.put(e.getKey(), e.getValue().getAsString());
        }

        Map<String, Part> parts = parseParts(root.getAsJsonObject("parts"));
        Map<String, Part> reconstructed = parseParts(root.getAsJsonObject("reconstructedParts"));
        Map<String, WingTierKeyframe> morphs = parseMorphWings(root.getAsJsonObject("morphWings"));
        if (!parts.containsKey("body") || !parts.containsKey("wing_folded")
                || !morphs.containsKey("near_up") || !morphs.containsKey("far_up")
                || !morphs.containsKey("wave_a")) {
            throw new IllegalArgumentException("Missing mandatory hornbill rig geometry");
        }
        return new MascotRigModel(
                schemaVersion, sha, minX, minY, w, h, pivots, clips, parts, reconstructed, morphs);
    }

    private static Map<String, Part> parseParts(JsonObject obj) {
        Map<String, Part> out = new LinkedHashMap<>();
        if (obj == null) {
            return out;
        }
        for (Map.Entry<String, JsonElement> e : obj.entrySet()) {
            JsonObject item = e.getValue().getAsJsonObject();
            String d = item.get("d").getAsString();
            int fill = parseHexColor(item.get("fill").getAsString());
            String clip = item.has("clip") && !item.get("clip").isJsonNull()
                    ? item.get("clip").getAsString() : null;
            out.put(e.getKey(), new Part(e.getKey(), d, fill, clip));
        }
        return out;
    }

    private static Map<String, WingTierKeyframe> parseMorphWings(JsonObject obj) {
        Map<String, WingTierKeyframe> out = new LinkedHashMap<>();
        if (obj == null) {
            return out;
        }
        for (Map.Entry<String, JsonElement> e : obj.entrySet()) {
            JsonObject tiers = e.getValue().getAsJsonObject();
            out.put(e.getKey(), new WingTierKeyframe(
                    parsePointArray(tiers.getAsJsonArray("primary")),
                    parsePointArray(tiers.getAsJsonArray("secondary")),
                    parsePointArray(tiers.getAsJsonArray("cover"))));
        }
        return out;
    }

    private static float[] parsePointArray(JsonArray arr) {
        if (arr == null || arr.size() != EXPECTED_MORPH_VERTEX_COUNT) {
            throw new IllegalArgumentException("Morph wing tier must contain exactly 19 vertices");
        }
        float[] flat = new float[EXPECTED_MORPH_VERTEX_COUNT * 2];
        for (int i = 0; i < EXPECTED_MORPH_VERTEX_COUNT; i++) {
            JsonArray pair = arr.get(i).getAsJsonArray();
            flat[i * 2] = pair.get(0).getAsFloat();
            flat[i * 2 + 1] = pair.get(1).getAsFloat();
        }
        return flat;
    }

    static int parseHexColor(String hex) {
        String clean = hex.trim();
        if (!clean.startsWith("#")) {
            throw new IllegalArgumentException("Invalid color: " + hex);
        }
        String digits = clean.substring(1);
        long parsed = Long.parseLong(digits, 16);
        if (digits.length() == 6) {
            return (int) (0xFF000000L | parsed);
        }
        if (digits.length() == 8) {
            return (int) parsed;
        }
        throw new IllegalArgumentException("Unsupported hex color length: " + hex);
    }

    public int getSchemaVersion() { return schemaVersion; }
    public String getMasterSvgSha256() { return masterSvgSha256; }
    public float getViewBoxMinX() { return viewBoxMinX; }
    public float getViewBoxMinY() { return viewBoxMinY; }
    public float getViewBoxWidth() { return viewBoxWidth; }
    public float getViewBoxHeight() { return viewBoxHeight; }
    public Map<String, Pivot> getPivots() { return pivots; }
    public Map<String, String> getClipPaths() { return clipPaths; }
    public Map<String, Part> getParts() { return parts; }
    public Map<String, Part> getReconstructedParts() { return reconstructedParts; }
    public Map<String, WingTierKeyframe> getMorphWings() { return morphWings; }
}
