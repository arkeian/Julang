package com.example.julang.ui.about;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.example.julang.BuildConfig;
import com.example.julang.MainActivity;
import com.example.julang.R;
import com.example.julang.data.AiCultureService;
import com.example.julang.data.AppPrefs;
import com.example.julang.data.DiscussionRepository;
import com.example.julang.databinding.FragmentAboutBinding;
import com.example.julang.sensor.SensorHub;
import com.example.julang.sensor.SensorSnapshot;
import com.example.julang.util.UiUtils;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.Locale;

/** Tentang aplikasi, anggota, dashboard sensor, dan pengaturan pengembang. */
public class AboutFragment extends Fragment implements SensorHub.Listener {

    private FragmentAboutBinding binding;
    private SensorHub sensorHub;
    private AiCultureService aiService;
    private DiscussionRepository discussionRepository;

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentAboutBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        MainActivity main = (MainActivity) requireActivity();
        sensorHub = main.getSensorHub();
        aiService = main.getAiService();
        discussionRepository = main.getDiscussionRepository();

        binding.btnGeminiKey.setOnClickListener(v -> showGeminiDialog());
        binding.btnDisplayName.setOnClickListener(v -> showDisplayNameDialog());
        binding.btnDemoGuide.setOnClickListener(v -> new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.about_demo_title)
                .setMessage(R.string.about_demo_body)
                .setPositiveButton(R.string.ok, null)
                .show());
        binding.btnAppSettings.setOnClickListener(v -> openAppSettings());

        updateFeatureStatus();
        updateCameraStatus();
        updateSensorValues(sensorHub.getSnapshot());
        binding.aboutCompass.setAzimuth(0);
    }

    private void updateFeatureStatus() {
        if (binding == null) {
            return;
        }
        binding.tvStatusAi.setText(aiService == null ? "—" : aiService.modeLabel());
        binding.tvStatusWeather.setText(UiUtils.isOnline(requireContext())
                ? "Open-Meteo · online" : "Open-Meteo · cache offline");
        binding.tvStatusChat.setText(discussionRepository != null
                && discussionRepository.isOnline() ? "Firebase · online" : "SQLite · lokal");
        binding.tvStatusMap.setText("MapLibre · OpenFreeMap · 3D");
    }

    private void updateCameraStatus() {
        if (binding == null) {
            return;
        }
        boolean hardware = requireContext().getPackageManager()
                .hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY);
        boolean permission = ContextCompat.checkSelfPermission(
                requireContext(), Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED;
        if (!hardware) {
            binding.tvCameraValue.setText(R.string.sensor_camera_missing);
        } else if (permission) {
            binding.tvCameraValue.setText(R.string.sensor_camera_ready);
        } else {
            binding.tvCameraValue.setText(R.string.sensor_camera_permission);
        }
    }

    private void updateSensorValues(SensorSnapshot s) {
        if (binding == null || s == null) {
            return;
        }
        binding.aboutCompass.setAzimuth(s.azimuth);
        binding.tvAboutAzimuth.setText(Math.round(s.azimuth) + "° "
                + s.compassDirection());
        binding.tvAboutCompassState.setText(s.hasCompass
                ? s.compassAccuracyLabel() : getString(R.string.about_sensor_unavailable));
        binding.tvAccelValue.setText(String.format(Locale.getDefault(),
                "%.1f, %.1f, %.1f", s.accelerometer[0], s.accelerometer[1], s.accelerometer[2]));
        binding.tvMagnetValue.setText(String.format(Locale.getDefault(),
                "%.1f, %.1f, %.1f", s.magnetometer[0], s.magnetometer[1], s.magnetometer[2]));
        if (s.location != null) {
            binding.tvGpsValue.setText(String.format(Locale.getDefault(),
                    "%.5f, %.5f · ±%.0f m",
                    s.location.getLatitude(), s.location.getLongitude(),
                    s.location.getAccuracy()));
        } else if (s.locationPermission) {
            binding.tvGpsValue.setText(R.string.gps_searching);
        } else {
            binding.tvGpsValue.setText(R.string.sensor_gps_permission);
        }
        if (s.altitudeAvailable()) {
            binding.tvAltitudeValue.setText(Math.round(s.altitudeMeters()) + " m · "
                    + s.altitudeSource());
        } else {
            binding.tvAltitudeValue.setText(R.string.sensor_altitude_none);
        }
        if (s.hasBarometer) {
            binding.tvPressureValue.setText(String.format(Locale.getDefault(),
                    "%.1f hPa", s.pressureHpa));
        } else {
            binding.tvPressureValue.setText(R.string.sensor_barometer_missing);
        }
        updateCameraStatus();
    }

    private void showGeminiDialog() {
        EditText input = new EditText(requireContext());
        input.setHint(R.string.gemini_key_hint);
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        String current = AppPrefs.getGeminiKey(requireContext());
        if (!current.isEmpty()) {
            input.setHint("Key tersimpan · " + mask(current));
        }
        FrameLayout wrapper = new FrameLayout(requireContext());
        int pad = UiUtils.dp(requireContext(), 22);
        wrapper.setPadding(pad, 0, pad, 0);
        wrapper.addView(input, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.gemini_key_title)
                .setMessage(R.string.gemini_key_message
                        + "\n\nModel aktif: " + AppPrefs.getGeminiModel(requireContext())
                        + (BuildConfig.GEMINI_API_KEY.isEmpty()
                        ? "\nBelum ada key default di BuildConfig." : ""))
                .setView(wrapper)
                .setPositiveButton(R.string.save, (d, w) -> {
                    String key = input.getText().toString().trim();
                    if (key.isEmpty()) {
                        AppPrefs.clearGeminiKeyOverride(requireContext());
                        UiUtils.toast(requireContext(), R.string.gemini_key_removed);
                    } else {
                        AppPrefs.setGeminiKey(requireContext(), key);
                        UiUtils.toast(requireContext(), R.string.gemini_key_saved);
                    }
                    updateFeatureStatus();
                })
                .setNeutralButton("Hapus key lokal", (d, w) -> {
                    AppPrefs.clearGeminiKeyOverride(requireContext());
                    UiUtils.toast(requireContext(), R.string.gemini_key_removed);
                    updateFeatureStatus();
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void showDisplayNameDialog() {
        EditText input = new EditText(requireContext());
        input.setHint(R.string.discussion_name_hint);
        input.setText(AppPrefs.getDisplayName(requireContext()));
        input.setSingleLine(true);
        FrameLayout wrapper = new FrameLayout(requireContext());
        int pad = UiUtils.dp(requireContext(), 22);
        wrapper.setPadding(pad, 0, pad, 0);
        wrapper.addView(input, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.discussion_name_title)
                .setView(wrapper)
                .setPositiveButton(R.string.save, (d, w) -> {
                    String name = input.getText().toString().trim();
                    if (!name.isEmpty()) {
                        AppPrefs.setDisplayName(requireContext(), name);
                        UiUtils.toast(requireContext(), "Nama tampilan disimpan.");
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void openAppSettings() {
        Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:" + requireContext().getPackageName()));
        try {
            startActivity(intent);
        } catch (Exception e) {
            UiUtils.toast(requireContext(), R.string.error_generic);
        }
    }

    private String mask(String key) {
        if (key.length() <= 6) {
            return "••••";
        }
        return "••••" + key.substring(key.length() - 4);
    }

    @Override
    public void onResume() {
        super.onResume();
        if (sensorHub != null && !isHidden()) {
            sensorHub.addListener(this);
            updateFeatureStatus();
            updateCameraStatus();
        }
    }

    @Override
    public void onPause() {
        if (sensorHub != null) {
            sensorHub.removeListener(this);
        }
        super.onPause();
    }

    @Override
    public void onHiddenChanged(boolean hidden) {
        super.onHiddenChanged(hidden);
        if (sensorHub == null) {
            return;
        }
        if (hidden) {
            sensorHub.removeListener(this);
        } else {
            sensorHub.addListener(this);
            updateFeatureStatus();
        }
    }

    @Override
    public void onSensorChanged(SensorSnapshot snapshot) {
        updateSensorValues(snapshot);
    }

    @Override
    public void onDestroyView() {
        if (sensorHub != null) {
            sensorHub.removeListener(this);
        }
        binding = null;
        super.onDestroyView();
    }
}
