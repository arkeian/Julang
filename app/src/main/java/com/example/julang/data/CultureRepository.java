package com.example.julang.data;

import android.content.Context;
import android.location.Location;
import android.util.Log;

import org.json.JSONArray;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Memuat katalog destinasi budaya dari assets/culture_places.json. */
public class CultureRepository {

    private static final String TAG = "CultureRepository";
    private static final String ASSET = "culture_places.json";

    private final List<CulturePlace> places = new ArrayList<>();
    private final List<String> categories = new ArrayList<>();
    private final Context context;

    public CultureRepository(Context context) {
        this.context = context.getApplicationContext();
        load();
    }

    private void load() {
        try {
            InputStream is = context.getAssets().open(ASSET);
            BufferedReader reader = new BufferedReader(
                    new InputStreamReader(is, StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line);
            }
            reader.close();
            JSONArray arr = new JSONArray(sb.toString());
            Set<String> cats = new LinkedHashSet<>();
            for (int i = 0; i < arr.length(); i++) {
                CulturePlace p = CulturePlace.fromJson(arr.getJSONObject(i));
                if (p.id != null && !p.id.isEmpty()) {
                    places.add(p);
                    if (p.category != null && !p.category.isEmpty()) {
                        cats.add(p.category);
                    }
                }
            }
            categories.addAll(cats);
        } catch (Exception e) {
            Log.e(TAG, "Gagal memuat katalog budaya", e);
        }
    }

    public Context getContext() {
        return context;
    }

    public List<CulturePlace> getPlaces() {
        return Collections.unmodifiableList(places);
    }

    public List<String> getCategories() {
        return Collections.unmodifiableList(categories);
    }

    public CulturePlace byId(String id) {
        if (id == null) {
            return null;
        }
        for (CulturePlace p : places) {
            if (id.equals(p.id)) {
                return p;
            }
        }
        return null;
    }

    public List<CulturePlace> search(String query) {
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        if (q.isEmpty()) {
            return new ArrayList<>(places);
        }
        List<CulturePlace> out = new ArrayList<>();
        for (CulturePlace p : places) {
            String hay = (p.name + " " + p.region + " " + p.category + " "
                    + p.shortDescription + " " + join(p.tags)).toLowerCase(Locale.ROOT);
            if (hay.contains(q)) {
                out.add(p);
            }
        }
        return out;
    }

    public List<CulturePlace> byCategory(String category) {
        if (category == null || category.isEmpty() || "Semua".equalsIgnoreCase(category)) {
            return new ArrayList<>(places);
        }
        List<CulturePlace> out = new ArrayList<>();
        for (CulturePlace p : places) {
            if (category.equalsIgnoreCase(p.category)) {
                out.add(p);
            }
        }
        return out;
    }

    /** Destinasi terdekat; jika lokasi null mengembalikan daftar kosong. */
    public List<CulturePlace> nearest(Location location, int limit) {
        return nearest(location, limit, -1);
    }

    public List<CulturePlace> nearest(Location location, int limit, double maxMeters) {
        if (location == null) {
            return new ArrayList<>();
        }
        List<CulturePlace> copy = new ArrayList<>(places);
        copy.sort((a, b) -> Double.compare(a.distanceMeters(location), b.distanceMeters(location)));
        List<CulturePlace> out = new ArrayList<>();
        for (CulturePlace p : copy) {
            double d = p.distanceMeters(location);
            if (maxMeters > 0 && d > maxMeters) {
                break;
            }
            out.add(p);
            if (limit > 0 && out.size() >= limit) {
                break;
            }
        }
        return out;
    }

    public CulturePlace nearestOne(Location location) {
        List<CulturePlace> n = nearest(location, 1);
        return n.isEmpty() ? null : n.get(0);
    }

    private static String join(List<String> values) {
        StringBuilder sb = new StringBuilder();
        for (String v : values) {
            sb.append(v).append(' ');
        }
        return sb.toString();
    }
}
