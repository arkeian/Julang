package com.example.julang.ui.explore;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.location.Location;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.Bundle;
import android.provider.Settings;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.camera.core.Camera;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ImageCapture;
import androidx.camera.core.ImageCaptureException;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.example.julang.MainActivity;
import com.example.julang.R;
import com.example.julang.data.AiCultureService;
import com.example.julang.data.AiResult;
import com.example.julang.data.CulturePlace;
import com.example.julang.data.CultureRepository;
import com.example.julang.data.WeatherData;
import com.example.julang.data.WeatherRepository;
import com.example.julang.databinding.FragmentExploreBinding;
import com.example.julang.sensor.SensorHub;
import com.example.julang.sensor.SensorSnapshot;
import com.example.julang.util.GeoUtils;
import com.example.julang.util.ImageUtils;
import com.example.julang.util.UiUtils;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.common.util.concurrent.ListenableFuture;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;

/** Kamera + HUD sensor + pengenalan budaya AI. */
public class ExploreFragment extends Fragment implements SensorHub.Listener {

    private FragmentExploreBinding binding;
    private CultureRepository repository;
    private WeatherRepository weatherRepository;
    private AiCultureService aiService;
    private SensorHub sensorHub;
    private SensorSnapshot snapshot = new SensorSnapshot();
    private CulturePlace destination;

    private ProcessCameraProvider cameraProvider;
    private ImageCapture imageCapture;
    private Camera camera;
    private boolean cameraActive;
    private boolean cameraBound;
    private boolean torchOn;
    private boolean analyzing;
    private boolean placeholderWasVisible;
    private Bitmap lastBitmap;

    private ActivityResultLauncher<String> cameraPermissionLauncher;
    private ActivityResultLauncher<PickVisualMediaRequest> galleryLauncher;

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentExploreBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        MainActivity main = (MainActivity) requireActivity();
        repository = main.getCultureRepository();
        weatherRepository = main.getWeatherRepository();
        aiService = main.getAiService();
        sensorHub = main.getSensorHub();
        destination = main.getSelectedPlace();

        cameraPermissionLauncher = registerForActivityResult(
                new ActivityResultContracts.RequestPermission(), granted -> {
                    if (granted) {
                        cameraActive = true;
                        showCameraUi();
                        bindCamera();
                    } else {
                        cameraActive = false;
                        UiUtils.toast(requireContext(), R.string.camera_permission_denied);
                        showPlaceholder();
                        if (!ActivityCompat.shouldShowRequestPermissionRationale(
                                requireActivity(), Manifest.permission.CAMERA)) {
                            new MaterialAlertDialogBuilder(requireContext())
                                    .setTitle(R.string.camera_permission_title)
                                    .setMessage(R.string.camera_permission_denied)
                                    .setPositiveButton(R.string.open_settings, (d, w) -> {
                                        Intent intent = new Intent(
                                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                                Uri.parse("package:"
                                                        + requireContext().getPackageName()));
                                        startActivity(intent);
                                    })
                                    .setNegativeButton(R.string.close, null)
                                    .show();
                        }
                    }
                });
        galleryLauncher = registerForActivityResult(
                new ActivityResultContracts.PickVisualMedia(), uri -> {
                    if (uri != null) {
                        Bitmap bitmap = ImageUtils.decodeSampledBitmap(
                                requireContext(), uri, 1400);
                        if (bitmap != null) {
                            analyzeBitmap(bitmap);
                        } else {
                            UiUtils.toast(requireContext(), R.string.explore_image_error);
                        }
                    }
                });

        setupButtons();
        setupSensorUi();
        updateAiMode();
        updateDestinationUi();
        if (hasCameraHardware() && hasCameraPermission()) {
            cameraActive = true;
            showCameraUi();
        } else {
            showPlaceholder();
        }
    }

    private void setupButtons() {
        binding.btnEnableCamera.setOnClickListener(v -> requestCameraPermission());
        binding.btnGalleryPlaceholder.setOnClickListener(v -> openGallery());
        binding.btnGallery.setOnClickListener(v -> openGallery());
        binding.btnCapture.setOnClickListener(v -> capturePhoto());
        binding.btnTorch.setOnClickListener(v -> toggleTorch());
        binding.btnSample.setOnClickListener(v -> showSamplePicker());
        binding.destinationCard.setOnClickListener(v -> showDestinationPicker());
        binding.btnTorch.setEnabled(false);
    }

    private void setupSensorUi() {
        binding.compassRibbon.setAzimuth(0);
        binding.directionOverlay.clearDirection();
    }

    private void updateAiMode() {
        if (binding == null || aiService == null) {
            return;
        }
        binding.tvAiMode.setText(aiService.modeLabel());
    }

    /** Dipanggil MainActivity saat pengguna memilih destinasi dari peta. */
    public void setDestination(CulturePlace place) {
        destination = place;
        if (binding != null) {
            updateDestinationUi();
        }
    }

    // ==================== Camera ====================

    private boolean hasCameraHardware() {
        return requireContext().getPackageManager()
                .hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY);
    }

    private boolean hasCameraPermission() {
        return ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED;
    }

    private void requestCameraPermission() {
        if (!hasCameraHardware()) {
            UiUtils.toast(requireContext(), R.string.sensor_camera_missing);
            return;
        }
        if (hasCameraPermission()) {
            cameraActive = true;
            showCameraUi();
            bindCamera();
            return;
        }
        if (ActivityCompat.shouldShowRequestPermissionRationale(
                requireActivity(), Manifest.permission.CAMERA)) {
            new MaterialAlertDialogBuilder(requireContext())
                    .setTitle(R.string.camera_permission_title)
                    .setMessage(R.string.camera_permission_message)
                    .setPositiveButton(R.string.allow,
                            (d, w) -> cameraPermissionLauncher.launch(Manifest.permission.CAMERA))
                    .setNegativeButton(R.string.not_now, null)
                    .show();
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA);
        }
    }

    private void showCameraUi() {
        if (binding == null) {
            return;
        }
        binding.cameraPlaceholder.setVisibility(View.GONE);
        binding.cameraControls.setVisibility(View.VISIBLE);
        binding.btnTorch.setEnabled(true);
    }

    private void showPlaceholder() {
        if (binding == null) {
            return;
        }
        binding.cameraPlaceholder.setVisibility(View.VISIBLE);
        binding.cameraControls.setVisibility(View.GONE);
        binding.btnTorch.setEnabled(false);
        binding.scanOverlay.setScanning(false);
    }

    private void bindCamera() {
        if (binding == null || !isAdded() || isHidden() || cameraBound
                || !hasCameraPermission()) {
            return;
        }
        ListenableFuture<ProcessCameraProvider> future =
                ProcessCameraProvider.getInstance(requireContext());
        future.addListener(() -> {
            if (binding == null || !isAdded() || isHidden()) {
                return;
            }
            try {
                cameraProvider = future.get();
                Preview preview = new Preview.Builder().build();
                imageCapture = new ImageCapture.Builder()
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                        .build();
                CameraSelector selector = CameraSelector.DEFAULT_BACK_CAMERA;
                if (!cameraProvider.hasCamera(selector)) {
                    selector = CameraSelector.DEFAULT_FRONT_CAMERA;
                }
                if (!cameraProvider.hasCamera(selector)) {
                    UiUtils.toast(requireContext(), R.string.error_camera);
                    showPlaceholder();
                    return;
                }
                cameraProvider.unbindAll();
                camera = cameraProvider.bindToLifecycle(
                        getViewLifecycleOwner(), selector, preview, imageCapture);
                preview.setSurfaceProvider(binding.cameraPreview.getSurfaceProvider());
                cameraBound = true;
                showCameraUi();
            } catch (Exception e) {
                UiUtils.toast(requireContext(),
                        getString(R.string.explore_camera_error, safe(e)));
                cameraBound = false;
                showPlaceholder();
            }
        }, ContextCompat.getMainExecutor(requireContext()));
    }

    private void unbindCamera() {
        if (cameraProvider != null) {
            cameraProvider.unbindAll();
        }
        cameraBound = false;
        camera = null;
        imageCapture = null;
        torchOn = false;
        if (binding != null) {
            binding.btnTorch.setIconTint(ColorStateList.valueOf(
                    requireContext().getColor(R.color.white)));
        }
    }

    private void toggleTorch() {
        if (camera == null) {
            UiUtils.toast(requireContext(), R.string.explore_camera_off);
            return;
        }
        torchOn = !torchOn;
        try {
            camera.getCameraControl().enableTorch(torchOn);
            int color = requireContext().getColor(torchOn ? R.color.gold : R.color.white);
            binding.btnTorch.setIconTint(ColorStateList.valueOf(color));
        } catch (Exception e) {
            UiUtils.toast(requireContext(), R.string.error_camera);
        }
    }

    private void capturePhoto() {
        if (!cameraBound || imageCapture == null) {
            requestCameraPermission();
            return;
        }
        if (analyzing) {
            return;
        }
        binding.btnCapture.setEnabled(false);
        File file = new File(requireContext().getCacheDir(),
                "julang_capture_" + System.currentTimeMillis() + ".jpg");
        ImageCapture.OutputFileOptions options =
                new ImageCapture.OutputFileOptions.Builder(file).build();
        imageCapture.takePicture(options, ContextCompat.getMainExecutor(requireContext()),
                new ImageCapture.OnImageSavedCallback() {
                    @Override
                    public void onImageSaved(
                            @NonNull ImageCapture.OutputFileResults outputFileResults) {
                        Bitmap bitmap = ImageUtils.decodeSampledBitmap(
                                requireContext(), file, 1400);
                        if (bitmap != null) {
                            analyzeBitmap(bitmap);
                        } else {
                            binding.btnCapture.setEnabled(true);
                            UiUtils.toast(requireContext(), R.string.explore_image_error);
                        }
                    }

                    @Override
                    public void onError(@NonNull ImageCaptureException exception) {
                        binding.btnCapture.setEnabled(true);
                        UiUtils.toast(requireContext(),
                                getString(R.string.explore_camera_error,
                                        exception.getMessage() == null
                                                ? "unknown" : exception.getMessage()));
                    }
                });
    }

    private void openGallery() {
        galleryLauncher.launch(new PickVisualMediaRequest.Builder()
                .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE)
                .build());
    }

    private void showSamplePicker() {
        List<CulturePlace> samples = new ArrayList<>();
        for (String id : new String[]{"borobudur", "prambanan", "tana_toraja",
                "kota_lama_surabaya", "ampel", "tirta_empul"}) {
            CulturePlace p = repository.byId(id);
            if (p != null) {
                samples.add(p);
            }
        }
        if (samples.isEmpty()) {
            samples.addAll(repository.getPlaces());
            if (samples.size() > 6) {
                samples = new ArrayList<>(samples.subList(0, 6));
            }
        }
        String[] names = new String[samples.size()];
        for (int i = 0; i < samples.size(); i++) {
            names[i] = samples.get(i).categoryEmoji() + "  " + samples.get(i).name;
        }
        final List<CulturePlace> sampleList = samples;
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.explore_sample_title)
                .setItems(names, (dialog, which) -> {
                    CulturePlace place = sampleList.get(which);
                    destination = place;
                    ((MainActivity) requireActivity()).setSelectedPlace(place);
                    updateDestinationUi();
                    Bitmap bitmap = ImageUtils.loadDrawable(requireContext(),
                            place.imageRes(requireContext()), 1200);
                    if (bitmap != null) {
                        analyzeBitmap(bitmap);
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    // ==================== AI ====================

    private void analyzeBitmap(Bitmap bitmap) {
        if (bitmap == null || analyzing || binding == null) {
            return;
        }
        analyzing = true;
        lastBitmap = bitmap;
        placeholderWasVisible = binding.cameraPlaceholder.getVisibility() == View.VISIBLE;
        binding.cameraPlaceholder.setVisibility(View.GONE);
        binding.aiLoadingCard.setVisibility(View.VISIBLE);
        binding.scanOverlay.setScanning(true);
        binding.btnCapture.setEnabled(false);
        binding.btnGallery.setEnabled(false);
        binding.btnSample.setEnabled(false);
        binding.destinationCard.setEnabled(false);

        CulturePlace analysisPlace = destination;
        if (analysisPlace == null && snapshot != null && snapshot.location != null) {
            analysisPlace = repository.nearestOne(snapshot.location);
        }
        final boolean[] done = {false};
        WeatherRepository.Callback weatherCallback = new WeatherRepository.Callback() {
            @Override
            public void onSuccess(WeatherData data) {
                if (!done[0]) {
                    done[0] = true;
                    runAi(bitmap, data);
                }
            }

            @Override
            public void onError(String message, WeatherData cached) {
                if (!done[0]) {
                    done[0] = true;
                    runAi(bitmap, cached);
                }
            }
        };
        if (analysisPlace != null) {
            weatherRepository.fetch(analysisPlace, weatherCallback);
        } else if (snapshot != null && snapshot.location != null) {
            weatherRepository.fetch(snapshot.location, "Lokasi saya", weatherCallback);
        } else {
            done[0] = true;
            runAi(bitmap, null);
        }
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            if (!done[0] && isAdded() && binding != null) {
                done[0] = true;
                runAi(bitmap, null);
            }
        }, 3500);
    }

    private void runAi(Bitmap bitmap, WeatherData weather) {
        if (!isAdded() || binding == null) {
            return;
        }
        CulturePlace analysisPlace = destination;
        if (analysisPlace == null && snapshot != null && snapshot.location != null) {
            analysisPlace = repository.nearestOne(snapshot.location);
        }
        aiService.analyze(bitmap, analysisPlace,
                snapshot == null ? null : snapshot.location, weather,
                new AiCultureService.Callback() {
                    @Override
                    public void onResult(AiResult result) {
                        if (!isAdded() || binding == null) {
                            return;
                        }
                        finishAnalysis();
                        AiResultSheet.show((AppCompatActivity) requireActivity(),
                                bitmap, result, new AiResultSheet.Listener() {
                                    @Override
                                    public void onSeeOnMap(AiResult r) {
                                        String id = r.matchedPlaceId;
                                        if (id == null || id.isEmpty()) {
                                            CulturePlace nearest = destination != null
                                                    ? destination
                                                    : (snapshot != null && snapshot.location != null
                                                    ? repository.nearestOne(snapshot.location) : null);
                                            id = nearest == null ? null : nearest.id;
                                        }
                                        if (id != null) {
                                            ((MainActivity) requireActivity()).openPlaceOnMap(id);
                                        } else {
                                            UiUtils.toast(requireContext(), R.string.ai_no_match);
                                        }
                                    }

                                    @Override
                                    public void onDiscuss(AiResult r) {
                                        CulturePlace room = null;
                                        if (r.matchedPlaceId != null) {
                                            room = repository.byId(r.matchedPlaceId);
                                        }
                                        if (room == null) {
                                            room = destination;
                                        }
                                        if (room == null && snapshot != null && snapshot.location != null) {
                                            room = repository.nearestOne(snapshot.location);
                                        }
                                        if (room != null) {
                                            ((MainActivity) requireActivity()).openChat(
                                                    room.id, r.shareLine());
                                        } else {
                                            UiUtils.toast(requireContext(), R.string.ai_no_match);
                                        }
                                    }
                                });
                    }

                    @Override
                    public void onError(String message) {
                        if (!isAdded() || binding == null) {
                            return;
                        }
                        finishAnalysis();
                        new MaterialAlertDialogBuilder(requireContext())
                                .setTitle(R.string.explore_analysis_failed)
                                .setMessage(message == null ? getString(R.string.error_generic) : message)
                                .setPositiveButton(R.string.retry, (d, w) -> {
                                    if (lastBitmap != null) {
                                        analyzeBitmap(lastBitmap);
                                    }
                                })
                                .setNegativeButton(R.string.close, null)
                                .show();
                    }
                });
    }

    private void finishAnalysis() {
        analyzing = false;
        if (binding == null) {
            return;
        }
        binding.aiLoadingCard.setVisibility(View.GONE);
        binding.scanOverlay.setScanning(false);
        binding.btnCapture.setEnabled(true);
        binding.btnGallery.setEnabled(true);
        binding.btnSample.setEnabled(true);
        binding.destinationCard.setEnabled(true);
        if (placeholderWasVisible) {
            binding.cameraPlaceholder.setVisibility(View.VISIBLE);
        }
        placeholderWasVisible = false;
    }

    // ==================== Destination & sensors ====================

    private void updateDestinationUi() {
        if (binding == null) {
            return;
        }
        CulturePlace current = destination;
        if (current == null && snapshot != null && snapshot.location != null) {
            current = repository.nearestOne(snapshot.location);
        }
        if (current == null) {
            binding.tvDestinationName.setText(R.string.explore_no_destination);
            binding.tvDestinationMeta.setText(R.string.explore_choose_destination);
            binding.directionOverlay.clearDirection();
            return;
        }
        binding.tvDestinationName.setText(current.name);
        if (snapshot != null && snapshot.location != null) {
            double distance = current.distanceMeters(snapshot.location);
            binding.tvDestinationMeta.setText(GeoUtils.fmtJarak(distance) + " · "
                    + current.category);
            float bearing = GeoUtils.bearing(
                    snapshot.location.getLatitude(), snapshot.location.getLongitude(),
                    current.lat, current.lng);
            binding.directionOverlay.setDirection(bearing,
                    snapshot.azimuth, current.name);
        } else {
            binding.tvDestinationMeta.setText(current.region + " · " + current.category);
            binding.directionOverlay.clearDirection();
        }
    }

    private void showDestinationPicker() {
        List<CulturePlace> places;
        if (snapshot != null && snapshot.location != null) {
            places = repository.nearest(snapshot.location, 20);
        } else {
            places = new ArrayList<>(repository.getPlaces());
        }
        String[] names = new String[places.size()];
        for (int i = 0; i < places.size(); i++) {
            CulturePlace p = places.get(i);
            String distance = snapshot != null && snapshot.location != null
                    ? " · " + GeoUtils.fmtJarak(p.distanceMeters(snapshot.location)) : "";
            names[i] = p.categoryEmoji() + "  " + p.name + distance;
        }
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.explore_choose_destination)
                .setItems(names, (dialog, which) -> {
                    destination = places.get(which);
                    ((MainActivity) requireActivity()).setSelectedPlace(destination);
                    updateDestinationUi();
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    @Override
    public void onSensorChanged(SensorSnapshot s) {
        if (binding == null || !isAdded()) {
            return;
        }
        snapshot = s;
        binding.compassRibbon.setAzimuth(s.azimuth);
        binding.tvHudAzimuth.setText(s.compassDirection() + " · "
                + Math.round(s.azimuth) + "°");
        if (s.altitudeAvailable()) {
            binding.tvHudAltitude.setText(Math.round(s.altitudeMeters()) + " m · "
                    + s.altitudeSource());
        } else {
            binding.tvHudAltitude.setText(R.string.sensor_altitude_none);
        }
        if (s.location != null) {
            binding.tvHudGps.setText("GPS ±" + Math.round(s.location.getAccuracy()) + " m");
        } else if (s.locationPermission) {
            binding.tvHudGps.setText(R.string.gps_searching);
        } else {
            binding.tvHudGps.setText(R.string.location_disabled);
        }
        MainActivity main = (MainActivity) requireActivity();
        CulturePlace selected = main.getSelectedPlace();
        if (selected != null) {
            destination = selected;
        }
        updateDestinationUi();
    }

    // ==================== Lifecycle ====================

    @Override
    public void onResume() {
        super.onResume();
        if (sensorHub != null && !isHidden()) {
            sensorHub.addListener(this);
            updateDestinationUi();
        }
        if (cameraActive && !hasCameraPermission()) {
            cameraActive = false;
            showPlaceholder();
        } else if (cameraActive) {
            bindCamera();
        }
    }

    @Override
    public void onPause() {
        if (sensorHub != null) {
            sensorHub.removeListener(this);
        }
        unbindCamera();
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
            unbindCamera();
        } else {
            sensorHub.addListener(this);
            updateDestinationUi();
            if (cameraActive && hasCameraPermission()) {
                bindCamera();
            }
        }
    }

    @Override
    public void onDestroyView() {
        unbindCamera();
        if (sensorHub != null) {
            sensorHub.removeListener(this);
        }
        binding = null;
        super.onDestroyView();
    }

    private String safe(Exception e) {
        return e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
    }
}


