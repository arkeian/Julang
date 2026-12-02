package com.example.julang.ui.map;

import android.location.Location;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.example.julang.R;
import com.example.julang.data.AppPrefs;
import com.example.julang.data.CulturePlace;
import com.example.julang.data.RouteService;
import com.example.julang.databinding.SheetRouteBinding;
import com.example.julang.util.GeoUtils;
import com.example.julang.util.UiUtils;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;

import org.maplibre.android.geometry.LatLng;

import java.util.ArrayList;
import java.util.List;

/** Bottom sheet rute OSRM + daftar belokan. */
public final class RouteSheet {

    public interface Listener {
        void onRouteComputed(RouteService.RouteResult route);

        void onStartNavigation(RouteService.RouteResult route);
    }

    private RouteSheet() {
    }

    public static void show(AppCompatActivity activity, CulturePlace place, Location origin,
                            Listener listener) {
        if (activity == null || activity.isFinishing() || place == null) {
            return;
        }
        BottomSheetDialog dialog = new BottomSheetDialog(activity);
        SheetRouteBinding binding = SheetRouteBinding.inflate(
                LayoutInflater.from(activity), null, false);
        dialog.setContentView(binding.getRoot());
        BottomSheetBehavior<?> behavior = dialog.getBehavior();
        behavior.setSkipCollapsed(true);
        behavior.setState(BottomSheetBehavior.STATE_EXPANDED);

        binding.tvRouteTitle.setText(activity.getString(R.string.route_title, place.name));
        binding.tvRouteSubtitle.setText(R.string.route_mode_note);
        String savedMode = AppPrefs.getRouteMode(activity);
        if (RouteService.MODE_JALAN.equals(savedMode)) {
            binding.chipWalk.setChecked(true);
        } else if (RouteService.MODE_MOBIL.equals(savedMode)) {
            binding.chipCar.setChecked(true);
        } else {
            binding.chipMotor.setChecked(true);
        }

        final RouteService.RouteResult[] route = {null};
        final String[] mode = {normalizeMode(savedMode)};

        binding.chipMotor.setOnClickListener(v -> {
            binding.chipMotor.setChecked(true);
            mode[0] = RouteService.MODE_MOTOR;
            AppPrefs.setRouteMode(activity, mode[0]);
            load(activity, binding, place, origin, mode[0], route, listener);
        });
        binding.chipCar.setOnClickListener(v -> {
            binding.chipCar.setChecked(true);
            mode[0] = RouteService.MODE_MOBIL;
            AppPrefs.setRouteMode(activity, mode[0]);
            load(activity, binding, place, origin, mode[0], route, listener);
        });
        binding.chipWalk.setOnClickListener(v -> {
            binding.chipWalk.setChecked(true);
            mode[0] = RouteService.MODE_JALAN;
            AppPrefs.setRouteMode(activity, mode[0]);
            load(activity, binding, place, origin, mode[0], route, listener);
        });

        binding.btnStartNav.setOnClickListener(v -> {
            if (route[0] != null) {
                dialog.dismiss();
                listener.onStartNavigation(route[0]);
            }
        });
        binding.btnRouteExternal.setOnClickListener(v -> {
            UiUtils.openExternalMap(activity, place.lat, place.lng, place.name);
        });

        dialog.setOnShowListener(d -> load(
                activity, binding, place, origin, mode[0], route, listener));
        dialog.show();
    }

    private static String normalizeMode(String mode) {
        if (RouteService.MODE_JALAN.equals(mode) || RouteService.MODE_MOBIL.equals(mode)
                || RouteService.MODE_MOTOR.equals(mode)) {
            return mode;
        }
        return RouteService.MODE_MOTOR;
    }

    private static void load(AppCompatActivity activity, SheetRouteBinding binding,
                             CulturePlace place, Location origin, String mode,
                             RouteService.RouteResult[] route, Listener listener) {
        binding.routeLoading.setVisibility(View.VISIBLE);
        binding.tvRouteError.setVisibility(View.GONE);
        binding.cardRouteSummary.setVisibility(View.GONE);
        binding.tvRouteStepsTitle.setVisibility(View.GONE);
        binding.stepsContainer.removeAllViews();
        binding.btnStartNav.setVisibility(View.GONE);
        binding.chipMotor.setEnabled(false);
        binding.chipCar.setEnabled(false);
        binding.chipWalk.setEnabled(false);

        LatLng start = origin == null
                ? new LatLng(-7.28197, 112.79532)
                : new LatLng(origin.getLatitude(), origin.getLongitude());
        List<LatLng> points = new ArrayList<>();
        points.add(start);
        points.add(place.latLng());

        RouteService.cariRute(mode, points, new RouteService.RouteCallback() {
            @Override
            public void onSuccess(RouteService.RouteResult hasil) {
                activity.runOnUiThread(() -> {
                    binding.chipMotor.setEnabled(true);
                    binding.chipCar.setEnabled(true);
                    binding.chipWalk.setEnabled(true);
                    binding.routeLoading.setVisibility(View.GONE);
                    route[0] = hasil;
                    binding.cardRouteSummary.setVisibility(View.VISIBLE);
                    binding.tvRouteDistance.setText(GeoUtils.fmtJarak(hasil.distanceM));
                    binding.tvRouteDuration.setText(GeoUtils.fmtDurasi(hasil.durationS));
                    binding.tvRouteStepsTitle.setVisibility(View.VISIBLE);
                    binding.btnStartNav.setVisibility(View.VISIBLE);
                    fillSteps(activity, binding.stepsContainer, hasil.langkah);
                    if (origin == null) {
                        binding.tvRouteSubtitle.setText(
                                "Rute dimulai dari area kampus (GPS belum tersedia).");
                    }
                    if (listener != null) {
                        listener.onRouteComputed(hasil);
                    }
                });
            }

            @Override
            public void onError(String pesan) {
                activity.runOnUiThread(() -> {
                    binding.chipMotor.setEnabled(true);
                    binding.chipCar.setEnabled(true);
                    binding.chipWalk.setEnabled(true);
                    binding.routeLoading.setVisibility(View.GONE);
                    binding.tvRouteError.setVisibility(View.VISIBLE);
                    binding.tvRouteError.setText(pesan);
                    binding.cardRouteSummary.setVisibility(View.GONE);
                    binding.btnStartNav.setVisibility(View.GONE);
                });
            }
        });
    }

    private static void fillSteps(AppCompatActivity activity, LinearLayout container,
                                  List<RouteService.RouteStep> steps) {
        container.removeAllViews();
        if (steps == null || steps.isEmpty()) {
            TextView tv = new TextView(activity);
            tv.setText(R.string.route_no_steps);
            tv.setTextSize(12);
            tv.setTextColor(activity.getColor(R.color.text_muted));
            tv.setPadding(0, UiUtils.dp(activity, 4), 0, UiUtils.dp(activity, 4));
            container.addView(tv);
            return;
        }
        int max = Math.min(10, steps.size());
        for (int i = 0; i < max; i++) {
            RouteService.RouteStep step = steps.get(i);
            TextView tv = new TextView(activity);
            tv.setText("• " + step.instruksi + "  ·  "
                    + GeoUtils.fmtJarak(step.jarakM));
            tv.setTextSize(12);
            tv.setTextColor(activity.getColor(R.color.text_muted));
            tv.setPadding(0, UiUtils.dp(activity, 5), 0, UiUtils.dp(activity, 5));
            container.addView(tv);
        }
    }
}

