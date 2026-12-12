package com.example.julang.data;

import android.content.Context;
import android.util.Log;

import org.json.JSONArray;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Loads the bundled cultural place metadata from assets/culture_places.json. */
public class CultureRepository {
    private static final String TAG = "CultureRepository";
    private final List<CulturePlace> places = new ArrayList<>();
    private final Map<String, CulturePlace> byId = new LinkedHashMap<>();

    public CultureRepository(Context context) {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                context.getApplicationContext().getAssets().open("culture_places.json"),
                StandardCharsets.UTF_8))) {
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) sb.append(line);
            JSONArray arr = new JSONArray(sb.toString());
            for (int i = 0; i < arr.length(); i++) {
                CulturePlace p = CulturePlace.fromJson(arr.getJSONObject(i));
                if (p.id != null && !p.id.isEmpty()) {
                    places.add(p);
                    byId.put(p.id, p);
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "Gagal memuat katalog budaya", e);
        }
    }

    public List<CulturePlace> getPlaces() {
        return Collections.unmodifiableList(places);
    }

    public CulturePlace byId(String id) {
        return id == null ? null : byId.get(id);
    }
}
