package com.example.julang.rework.startup;

import com.example.julang.rework.core.contracts.ContractIds;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Pure-Java parser for the reworked #009353 Nusantara startup parallax scene (`startup_scene_v1.json`).
 */
public final class StartupSceneModel {

    public static final class LayerPath {
        public final String id;
        public final int fillArgb;
        public final String pathData;

        public LayerPath(String id, int fillArgb, String pathData) {
            this.id = ContractIds.requireNonBlank("id", id);
            this.fillArgb = fillArgb;
            this.pathData = ContractIds.requireNonBlank("pathData", pathData);
        }
    }

    public final float viewBoxWidth;
    public final float viewBoxHeight;
    public final int skyTopArgb;
    public final int skyMidArgb;
    public final int skyHorizonArgb;
    public final List<LayerPath> distant;
    public final List<LayerPath> midground;
    public final List<LayerPath> edgeTrees;
    public final List<LayerPath> foreground;

    private StartupSceneModel(
            float viewBoxWidth,
            float viewBoxHeight,
            int skyTopArgb,
            int skyMidArgb,
            int skyHorizonArgb,
            List<LayerPath> distant,
            List<LayerPath> midground,
            List<LayerPath> edgeTrees,
            List<LayerPath> foreground) {
        this.viewBoxWidth = viewBoxWidth;
        this.viewBoxHeight = viewBoxHeight;
        this.skyTopArgb = skyTopArgb;
        this.skyMidArgb = skyMidArgb;
        this.skyHorizonArgb = skyHorizonArgb;
        this.distant = Collections.unmodifiableList(distant);
        this.midground = Collections.unmodifiableList(midground);
        this.edgeTrees = Collections.unmodifiableList(edgeTrees);
        this.foreground = Collections.unmodifiableList(foreground);
    }

    public static StartupSceneModel fromStream(InputStream stream) {
        try (InputStreamReader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            return fromJsonObject(JsonParser.parseReader(reader).getAsJsonObject());
        } catch (Exception ex) {
            throw new IllegalArgumentException("Failed to parse startup scene JSON", ex);
        }
    }

    public static StartupSceneModel fromJsonString(String rawJson) {
        return fromJsonObject(JsonParser.parseString(rawJson).getAsJsonObject());
    }

    private static StartupSceneModel fromJsonObject(JsonObject root) {
        JsonObject vb = root.getAsJsonObject("viewBox");
        float w = vb.get("width").getAsFloat();
        float h = vb.get("height").getAsFloat();
        JsonObject pal = root.getAsJsonObject("palette");
        int skyTop = parseHex(pal.get("skyTop").getAsString());
        int skyMid = parseHex(pal.get("skyMid").getAsString());
        int skyHor = parseHex(pal.get("skyHorizon").getAsString());
        JsonObject layers = root.getAsJsonObject("layers");
        List<LayerPath> dist = parseLayer(layers.getAsJsonArray("distant"));
        List<LayerPath> mid = parseLayer(layers.getAsJsonArray("midground"));
        List<LayerPath> trees = parseLayer(layers.getAsJsonArray("edgeTrees"));
        List<LayerPath> fg = parseLayer(layers.getAsJsonArray("foreground"));
        if (dist.isEmpty() || mid.isEmpty() || trees.isEmpty() || fg.isEmpty()) {
            throw new IllegalArgumentException("All 4 parallax layers are required in startup scene");
        }
        return new StartupSceneModel(w, h, skyTop, skyMid, skyHor, dist, mid, trees, fg);
    }

    private static List<LayerPath> parseLayer(JsonArray arr) {
        List<LayerPath> out = new ArrayList<>();
        if (arr == null) {
            return out;
        }
        for (JsonElement el : arr) {
            JsonObject o = el.getAsJsonObject();
            out.add(new LayerPath(
                    o.get("id").getAsString(),
                    parseHex(o.get("fill").getAsString()),
                    o.get("d").getAsString()));
        }
        return out;
    }

    private static int parseHex(String hex) {
        String clean = hex.trim();
        if (!clean.startsWith("#")) {
            throw new IllegalArgumentException("Invalid color: " + hex);
        }
        return (int) (0xFF000000L | Long.parseLong(clean.substring(1), 16));
    }
}
