package com.example.julang.data;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Hasil pengenalan budaya dari Gemini atau ML Kit. */
public class AiResult {

    public String placeName = "";
    public String category = "";
    public int confidence;
    public String description = "";
    public String matchedPlaceId = "";
    public String bestPhotoSpot = "";
    public String notes = "";
    public boolean offline;
    public List<String> culturalValues = new ArrayList<>();
    public List<String> etiquette = new ArrayList<>();
    public List<String> rawLabels = new ArrayList<>();

    public static AiResult fromJson(JSONObject o, boolean offline) {
        AiResult r = new AiResult();
        r.placeName = o.optString("placeName", "");
        r.category = o.optString("category", "");
        r.confidence = Math.max(0, Math.min(100, o.optInt("confidence", 0)));
        r.description = o.optString("description", "");
        r.matchedPlaceId = o.optString("matchedPlaceId", "");
        r.bestPhotoSpot = o.optString("bestPhotoSpot", "");
        r.notes = o.optString("notes", "");
        r.offline = offline;
        r.culturalValues = readArray(o.optJSONArray("culturalValues"));
        r.etiquette = readArray(o.optJSONArray("etiquette"));
        return r;
    }

    private static List<String> readArray(JSONArray arr) {
        List<String> out = new ArrayList<>();
        if (arr != null) {
            for (int i = 0; i < arr.length(); i++) {
                String s = arr.optString(i, "").trim();
                if (!s.isEmpty()) {
                    out.add(s);
                }
            }
        }
        return out;
    }

    public boolean hasMatch() {
        return matchedPlaceId != null && !matchedPlaceId.isEmpty();
    }

    public String shareLine() {
        String place = placeName == null || placeName.isEmpty() ? "destinasi budaya" : placeName;
        String desc = description == null ? "" : description;
        if (desc.length() > 220) {
            desc = desc.substring(0, 220) + "…";
        }
        return "Julang AI mengenali " + place + " (" + confidence + "%). " + desc;
    }
}
