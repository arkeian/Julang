package com.example.julang.data;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Cultural destination record loaded from assets/culture_places.json. */
public class CulturePlace {
    public String id = "";
    public String name = "";
    public String region = "";
    public String category = "";
    public String shortDescription = "";
    public String description = "";
    public String funFact = "";
    public String bestTime = "";
    public String imageName = "";
    public String photoCredit = "";
    public String timezone = "";
    public String coordinateScope = "";
    public String address = "";
    public String visitorNotes = "";
    public String openingHours = "";
    public String admission = "";
    public String accessibility = "";
    public String contact = "";
    public String informationStatus = "";
    public String sourceCheckedAt = "";
    public String photoRights = "";
    public String photoSourceUrl = "";
    public List<String> sourceUrls = new ArrayList<>();
    public double lat;
    public double lng;
    public float rating;
    public int prominence;
    public List<String> tags = new ArrayList<>();
    public List<String> etiquette = new ArrayList<>();

    public static CulturePlace fromJson(JSONObject o) {
        CulturePlace p = new CulturePlace();
        p.id = o.optString("id", "");
        p.name = o.optString("name", "Destinasi");
        p.region = o.optString("region", "");
        p.category = o.optString("category", "Budaya");
        p.shortDescription = o.optString("shortDescription", "");
        p.description = o.optString("description", p.shortDescription);
        p.funFact = o.optString("funFact", "");
        p.bestTime = o.optString("bestTime", "");
        p.imageName = o.optString("image", "");
        p.photoCredit = o.optString("photoCredit", "");
        p.timezone = o.optString("timezone", "");
        p.coordinateScope = o.optString("coordinateScope", "");
        p.address = o.optString("address", "");
        p.visitorNotes = o.optString("visitorNotes", "");
        p.openingHours = o.optString("openingHours", "");
        p.admission = o.optString("admission", "");
        p.accessibility = o.optString("accessibility", "");
        p.contact = o.optString("contact", "");
        p.informationStatus = o.optString("informationStatus", "");
        p.sourceCheckedAt = o.optString("sourceCheckedAt", "");
        p.photoRights = o.optString("photoRights", "");
        p.photoSourceUrl = o.optString("photoSourceUrl", "");
        readList(o.optJSONArray("sourceUrls"), p.sourceUrls);
        p.lat = o.optDouble("lat", 0);
        p.lng = o.optDouble("lng", 0);
        p.rating = (float) o.optDouble("rating", 0);
        p.prominence = Math.max(0, Math.min(100, o.optInt("prominence", 0)));
        readList(o.optJSONArray("tags"), p.tags);
        readList(o.optJSONArray("etiquette"), p.etiquette);
        return p;
    }

    private static void readList(JSONArray arr, List<String> out) {
        if (arr == null) return;
        for (int i = 0; i < arr.length(); i++) {
            String v = arr.optString(i, "").trim();
            if (!v.isEmpty()) out.add(v);
        }
    }
}
