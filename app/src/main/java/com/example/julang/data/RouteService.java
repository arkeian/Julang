package com.example.julang.data;

import com.example.julang.data.AppConfig;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.maplibre.android.geometry.LatLng;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Layanan rute menggunakan routing engine eksternal OSRM (instance publik FOSSGIS,
 * server yang sama dengan fitur rute situs openstreetmap.org).
 * MapLibre HANYA untuk visualisasi peta dan rute - perhitungan rute dari OSRM.
 *
 * Rute diurutkan menurut jarak: rute terdekat menjadi rute utama.
 * Untuk motor & jalan kaki dikirim parameter exclude=toll ke OSRM
 * (bila server tidak mendukung, permintaan diulang tanpa parameter itu).
 */
public final class RouteService {

    private RouteService() {
    }

    /** Mode perjalanan yang dipilih pengguna. */
    public static final String MODE_MOTOR = "Motor";
    public static final String MODE_MOBIL = "Mobil";
    public static final String MODE_JALAN = "Jalan Kaki";

    public interface RouteCallback {
        void onSuccess(RouteResult hasil);

        void onError(String pesan);
    }

    /** Hasil rute: titik geometri, jarak, ETA, rute alternatif, dan langkah navigasi. */
    public static class RouteResult {
        public List<LatLng> points = new ArrayList<>();
        public double distanceM;
        public double durationS;
        public List<List<LatLng>> alternatif = new ArrayList<>();
        /** Metadata tiap alternatif: {jarak meter, durasi detik}. */
        public List<double[]> altMeta = new ArrayList<>();
        public List<RouteStep> langkah = new ArrayList<>();
        public String mode;
        public String catatan = "";
    }

    /** Satu langkah belokan (turn-by-turn). */
    public static class RouteStep {
        public String instruksi;
        public String namaJalan;
        public double jarakM;
        public LatLng lokasi;
    }

    /** Minta rute melalui beberapa titik (asal, lintasan..., tujuan). */
    public static void cariRute(String mode, List<LatLng> titik, RouteCallback cb) {
        if (titik.size() < 2) {
            cb.onError("Butuh minimal 2 titik (asal dan tujuan)");
            return;
        }
        String endpoint = MODE_JALAN.equals(mode) ? AppConfig.OSRM_FOOT : AppConfig.OSRM_CAR;
        StringBuilder koordinat = new StringBuilder();
        for (LatLng p : titik) {
            if (koordinat.length() > 0) {
                koordinat.append(";");
            }
            koordinat.append(String.format(Locale.US, "%.6f,%.6f", p.getLongitude(), p.getLatitude()));
        }
        boolean bolehAlternatif = titik.size() == 2 && !MODE_JALAN.equals(mode);
        // Motor & jalan kaki tidak boleh melewati jalan tol (exclude=toll pada OSRM)
        boolean hindariTol = MODE_MOTOR.equals(mode) || MODE_JALAN.equals(mode);
        mintaRute(endpoint, koordinat.toString(), bolehAlternatif, hindariTol, true, mode, cb);
    }

    /** Kirim permintaan rute; bila parameter exclude ditolak server, ulangi tanpa exclude. */
    private static void mintaRute(String endpoint, String koordinat, boolean bolehAlternatif,
                                  boolean hindariTol, boolean bolehRetry, String mode,
                                  RouteCallback cb) {
        String url = endpoint + koordinat
                + "?overview=full&geometries=geojson&steps=true"
                + (bolehAlternatif ? "&alternatives=2" : "")
                + (hindariTol ? "&exclude=toll" : "");

        HttpFetcher.get(url, new HttpFetcher.Callback() {
            @Override
            public void onSuccess(String body) {
                try {
                    RouteResult hasil = parse(body, mode, hindariTol);
                    if (hasil == null) {
                        cb.onError("Rute tidak ditemukan untuk mode " + mode);
                    } else {
                        cb.onSuccess(hasil);
                    }
                } catch (Exception e) {
                    cb.onError("Gagal membaca respons rute: " + e.getMessage());
                }
            }

            @Override
            public void onError(String pesan) {
                // Server mungkin tidak mendukung parameter exclude -> ulangi tanpa itu
                if (hindariTol && bolehRetry) {
                    mintaRute(endpoint, koordinat, bolehAlternatif, false, false, mode, cb);
                } else {
                    cb.onError("Server rute gagal: " + pesan);
                }
            }
        });
    }

    private static RouteResult parse(String body, String mode, boolean hindariTol)
            throws JSONException {
        JSONObject root = new JSONObject(body);
        JSONArray routes = root.optJSONArray("routes");
        if (!"Ok".equals(root.optString("code")) || routes == null || routes.length() == 0) {
            return null;
        }
        // Pilih rute TERDEKAT (jarak terkecil) sebagai rute utama; sisanya jadi alternatif
        List<JSONObject> daftar = new ArrayList<>();
        for (int i = 0; i < routes.length(); i++) {
            daftar.add(routes.getJSONObject(i));
        }
        daftar.sort((a, b) -> Double.compare(a.optDouble("distance", 0),
                b.optDouble("distance", 0)));

        RouteResult hasil = new RouteResult();
        hasil.mode = mode;
        JSONObject utama = daftar.get(0);
        isiGeometry(utama, hasil.points);
        hasil.distanceM = utama.getDouble("distance");
        hasil.durationS = utama.getDouble("duration");

        // Rute alternatif (setelah diurutkan menurut jarak)
        for (int i = 1; i < daftar.size(); i++) {
            JSONObject altRoute = daftar.get(i);
            List<LatLng> alt = new ArrayList<>();
            isiGeometry(altRoute, alt);
            hasil.alternatif.add(alt);
            hasil.altMeta.add(new double[]{altRoute.getDouble("distance"),
                    altRoute.getDouble("duration")});
        }

        // Langkah belokan turn-by-turn dari semua legs
        JSONArray legs = utama.optJSONArray("legs");
        if (legs != null) {
            for (int i = 0; i < legs.length(); i++) {
                JSONArray steps = legs.getJSONObject(i).optJSONArray("steps");
                if (steps == null) {
                    continue;
                }
                for (int j = 0; j < steps.length(); j++) {
                    hasil.langkah.add(bacaStep(steps.getJSONObject(j)));
                }
            }
        }

        String dasar;
        if (MODE_MOTOR.equals(mode)) {
            dasar = hindariTol
                    ? "Motor: profil mobil + exclude=toll (menghindari jalan tol)."
                    : "Motor: profil mobil (server tidak mendukung penghindaran tol).";
        } else if (MODE_JALAN.equals(mode)) {
            dasar = "Jalan kaki: profil foot, otomatis tidak melewati jalan tol.";
        } else {
            dasar = "Mobil: profil car.";
        }
        hasil.catatan = dasar + " Rute terdekat dipilih; alternatif lain ditampilkan bila ada.";
        return hasil;
    }

    private static void isiGeometry(JSONObject route, List<LatLng> keluar) throws JSONException {
        JSONArray coords = route.getJSONObject("geometry").getJSONArray("coordinates");
        for (int i = 0; i < coords.length(); i++) {
            JSONArray c = coords.getJSONArray(i);
            keluar.add(new LatLng(c.getDouble(1), c.getDouble(0))); // GeoJSON: [bujur, lintang]
        }
    }

    private static RouteStep bacaStep(JSONObject step) throws JSONException {
        RouteStep s = new RouteStep();
        s.namaJalan = step.optString("name", "");
        s.jarakM = step.optDouble("distance", 0);
        JSONObject mv = step.optJSONObject("maneuver");
        if (mv != null) {
            JSONArray loc = mv.optJSONArray("location");
            if (loc != null) {
                s.lokasi = new LatLng(loc.getDouble(1), loc.getDouble(0));
            }
            s.instruksi = instruksi(mv.optString("type", ""),
                    mv.optString("modifier", ""), s.namaJalan,
                    mv.optInt("exit", 0), s.jarakM);
        } else {
            s.instruksi = "Lanjutkan";
        }
        return s;
    }

    /** Buat instruksi belokan berbahasa Indonesia dari type/modifier OSRM. */
    private static String instruksi(String type, String modifier, String jalan,
                                    int exit, double jarak) {
        String target = jalan == null || jalan.isEmpty() ? "" : " ke " + jalan;
        String jarakStr = " (" + com.example.julang.util.GeoUtils.fmtJarak(jarak) + ")";
        switch (type) {
            case "depart":
                return "Mulai berangkat" + target;
            case "arrive":
                return "Tiba di tujuan";
            case "turn":
                return "Belok " + arah(modifier) + target + jarakStr;
            case "new name":
                return "Lanjut di jalan " + (jalan.isEmpty() ? "berikutnya" : jalan) + jarakStr;
            case "merge":
                return "Gabung ke arah " + arah(modifier) + target + jarakStr;
            case "on ramp":
                return "Masuk jalur on-ramp " + arah(modifier) + jarakStr;
            case "off ramp":
                return "Keluar jalur " + arah(modifier) + target + jarakStr;
            case "fork":
                return "Ambil percabangan " + arah(modifier) + jarakStr;
            case "end of road":
                return "Di ujung jalan belok " + arah(modifier) + target + jarakStr;
            case "roundabout":
            case "rotary":
                return "Masuk roundabout, ambil exit " + Math.max(1, exit) + jarakStr;
            case "roundabout turn":
                return "Di roundabout belok " + arah(modifier) + jarakStr;
            case "continue":
                return "putar balik".equals(arah(modifier)) ? "Putar balik" + target
                        : "Lanjutkan" + jarakStr;
            case "use lane":
                return "Gunakan jalur " + arah(modifier);
            default:
                return "Lanjut" + (jalan.isEmpty() ? "" : " di " + jalan) + jarakStr;
        }
    }

    private static String arah(String modifier) {
        switch (modifier == null ? "" : modifier) {
            case "left":
                return "kiri";
            case "right":
                return "kanan";
            case "slight left":
                return "sedikit kiri";
            case "slight right":
                return "sedikit kanan";
            case "sharp left":
                return "tajam kiri";
            case "sharp right":
                return "tajam kanan";
            case "straight":
                return "lurus";
            case "uturn":
                return "putar balik";
            default:
                return "ke depan";
        }
    }
}


