package com.example.julang.data;

import android.content.Context;
import android.location.Location;

import com.example.julang.R;
import com.example.julang.util.GeoUtils;

import org.json.JSONArray;
import org.json.JSONObject;
import org.maplibre.android.geometry.LatLng;

import java.util.ArrayList;
import java.util.List;

/** Satu destinasi budaya yang ditampilkan di peta, cuaca, dan ruang diskusi. */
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
    public double lat;
    public double lng;
    public float rating;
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
        p.lat = o.optDouble("lat", 0);
        p.lng = o.optDouble("lng", 0);
        p.rating = (float) o.optDouble("rating", 0);
        JSONArray tagArr = o.optJSONArray("tags");
        if (tagArr != null) {
            for (int i = 0; i < tagArr.length(); i++) {
                String t = tagArr.optString(i, "").trim();
                if (!t.isEmpty()) {
                    p.tags.add(t);
                }
            }
        }
        JSONArray etArr = o.optJSONArray("etiquette");
        if (etArr != null) {
            for (int i = 0; i < etArr.length(); i++) {
                String t = etArr.optString(i, "").trim();
                if (!t.isEmpty()) {
                    p.etiquette.add(t);
                }
            }
        }
        return p;
    }

    public JSONObject toJson() {
        try {
            JSONObject o = new JSONObject();
            o.put("id", id);
            o.put("name", name);
            o.put("region", region);
            o.put("category", category);
            o.put("shortDescription", shortDescription);
            o.put("description", description);
            o.put("funFact", funFact);
            o.put("bestTime", bestTime);
            o.put("image", imageName);
            o.put("photoCredit", photoCredit);
            o.put("lat", lat);
            o.put("lng", lng);
            o.put("rating", rating);
            o.put("tags", new JSONArray(tags));
            o.put("etiquette", new JSONArray(etiquette));
            return o;
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    public LatLng latLng() {
        return new LatLng(lat, lng);
    }

    public double distanceMeters(Location location) {
        if (location == null) {
            return -1;
        }
        return GeoUtils.distance(location.getLatitude(), location.getLongitude(), lat, lng);
    }

    public String distanceLabel(Location location) {
        double d = distanceMeters(location);
        return d < 0 ? "Jarak belum tersedia" : GeoUtils.fmtJarak(d);
    }

    public int imageRes(Context context) {
        if (imageName == null || imageName.trim().isEmpty()) {
            return R.drawable.place_default;
        }
        int res = context.getResources().getIdentifier(
                imageName, "drawable", context.getPackageName());
        return res != 0 ? res : R.drawable.place_default;
    }

    public int categoryColor(Context context) {
        String k = category == null ? "" : category.toLowerCase();
        int color;
        if (k.contains("candi")) {
            color = R.color.map_marker_candi;
        } else if (k.contains("keraton") || k.contains("rumah")) {
            color = R.color.map_marker_rumah;
        } else if (k.contains("situs")) {
            color = R.color.map_marker_situs;
        } else if (k.contains("desa")) {
            color = R.color.map_marker_desa;
        } else if (k.contains("alam")) {
            color = R.color.map_marker_alam;
        } else if (k.contains("pura")) {
            color = R.color.map_marker_pura;
        } else if (k.contains("masjid") || k.contains("religi")) {
            color = R.color.map_marker_masjid;
        } else {
            color = R.color.map_marker_default;
        }
        return context.getColor(color);
    }

    public int categoryIconRes() {
        String k = category == null ? "" : category.toLowerCase();
        if (k.contains("candi")) {
            return R.drawable.ic_temple;
        }
        if (k.contains("keraton") || k.contains("rumah")) {
            return R.drawable.ic_house;
        }
        if (k.contains("situs")) {
            return R.drawable.ic_monument;
        }
        if (k.contains("desa")) {
            return R.drawable.ic_village;
        }
        if (k.contains("alam")) {
            return R.drawable.ic_mountain;
        }
        if (k.contains("pura")) {
            return R.drawable.ic_temple;
        }
        if (k.contains("masjid") || k.contains("religi")) {
            return R.drawable.ic_mosque;
        }
        return R.drawable.ic_pin;
    }

    public String categoryGlyph() {
        String k = category == null ? "" : category.toUpperCase();
        if (k.startsWith("C")) {
            return "C";
        }
        if (k.startsWith("K") || k.startsWith("R")) {
            return "R";
        }
        if (k.startsWith("S")) {
            return "S";
        }
        if (k.startsWith("D")) {
            return "D";
        }
        if (k.startsWith("A")) {
            return "A";
        }
        if (k.startsWith("P")) {
            return "P";
        }
        if (k.startsWith("M") || k.startsWith("B")) {
            return "M";
        }
        return "J";
    }

    public String categoryEmoji() {
        String k = category == null ? "" : category.toLowerCase();
        if (k.contains("candi")) {
            return "🛕";
        }
        if (k.contains("keraton") || k.contains("rumah")) {
            return "🏠";
        }
        if (k.contains("situs")) {
            return "🏛️";
        }
        if (k.contains("desa")) {
            return "🏘️";
        }
        if (k.contains("alam")) {
            return "⛰️";
        }
        if (k.contains("pura")) {
            return "🛕";
        }
        if (k.contains("masjid") || k.contains("religi")) {
            return "🕌";
        }
        return "📍";
    }
}
