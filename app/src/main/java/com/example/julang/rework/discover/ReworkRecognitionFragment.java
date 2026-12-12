package com.example.julang.rework.discover;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputFilter;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.camera.core.CameraInfoUnavailableException;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ImageCapture;
import androidx.camera.core.ImageCaptureException;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.graphics.drawable.DrawableCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;

import com.example.julang.JulangApplication;
import com.example.julang.R;
import com.example.julang.rework.core.contracts.AppResult;
import com.example.julang.rework.core.contracts.ContractIds;
import com.example.julang.rework.core.contracts.MascotEvent;
import com.example.julang.rework.design.JulangSubpageHeader;
import com.example.julang.rework.design.JulangTactileButton;
import com.example.julang.rework.mascot.JulangMascotView;
import com.example.julang.rework.reviews.PlacesClient;
import com.google.common.util.concurrent.ListenableFuture;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.label.ImageLabel;
import com.google.mlkit.vision.label.ImageLabeler;
import com.google.mlkit.vision.label.ImageLabeling;
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Visual recognition journey with honest camera hardware/permission gating, gallery fallback, and ML Kit labeling. */
public final class ReworkRecognitionFragment extends Fragment {
    private AndroidDiscoveryUi ui;
    private LinearLayout body, controlsPanel, resultsCard;
    private TextView status;
    private ImageView stagePlaceholder, image;
    private PreviewView preview;
    private JulangMascotView mascotView;
    private ProcessCameraProvider camera;
    private Preview previewUseCase;
    private ImageCapture capture;
    private ImageLabeler labeler;
    private Bitmap bitmap;
    private ExecutorService io;
    private String contextPlace, pickerAccount, lastDescription = "", uploadKey = UUID.randomUUID().toString();
    private boolean busy, demo, cameraActive, created;
    private int generation, pickerGeneration, cameraRequestGeneration, cameraBindingGeneration;
    private Runnable unsubscribe = () -> {};
    private AlertDialog uploadDialog, privacyDialog, consentDialog;
    private JulangTactileButton permissionSettings;

    private final ActivityResultLauncher<String> permission = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(), granted -> {
                if (getView() == null || cameraRequestGeneration != generation) return;
                if (granted) {
                    permissionSettings.setVisibility(View.GONE);
                    startCamera();
                } else {
                    status.setText(ui.s(R.string.rw_discover_camera_denied));
                    permissionSettings.setVisibility(View.VISIBLE);
                }
            });

    private final ActivityResultLauncher<PickVisualMediaRequest> gallery = registerForActivityResult(
            new ActivityResultContracts.PickVisualMedia(), uri -> {
                if (uri == null || getView() == null) return;
                if (pickerGeneration != generation || !Objects.equals(pickerAccount, account())) {
                    status.setText(ui.s(R.string.rw_discover_image_reselect));
                    return;
                }
                if (!"content".equals(uri.getScheme())) {
                    status.setText(ui.s(R.string.rw_discover_picker_only));
                    return;
                }
                stopCamera();
                android.content.ContentResolver resolver = requireContext().getContentResolver();
                load(() -> resolver.openInputStream(uri), false);
            });

    public static ReworkRecognitionFragment create(String placeId) {
        ReworkRecognitionFragment f = new ReworkRecognitionFragment();
        Bundle b = new Bundle();
        if (placeId != null) b.putString("place", ContractIds.requireValidId("place", placeId));
        f.setArguments(b);
        return f;
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup parent, Bundle state) {
        generation++;
        busy = demo = cameraActive = false;
        contextPlace = getArguments() == null ? null : getArguments().getString("place");
        io = Executors.newSingleThreadExecutor();
        ui = new AndroidDiscoveryUi(requireContext(),
                ((JulangApplication) requireActivity().getApplication()).getPreferencesStore().snapshot());

        View root = inflater.inflate(R.layout.rw_discover_recognition_fragment, parent, false);
        root.setBackgroundColor(ui.tokens.canvas);
        body = root.findViewById(R.id.rw_discover_recog_body);
        ViewCompat.setOnApplyWindowInsetsListener(body, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.ime());
            v.setPadding(ui.dp(20), ui.dp(12) + bars.top, ui.dp(20), ui.dp(28) + bars.bottom);
            return insets;
        });

        JulangSubpageHeader header = root.findViewById(R.id.rw_discover_recog_header);
        if (getParentFragmentManager().getBackStackEntryCount() > 0) {
            header.setTitle(ui.s(R.string.rw_discover_recognize));
            header.applyTokens(ui.tokens, ui.profile.fontScaleMultiplier);
            header.setOnBackClickListener(v -> getParentFragmentManager().popBackStack());
        } else {
            header.setVisibility(View.GONE);
        }

        mascotView = root.findViewById(R.id.rw_discover_recog_mascot);
        mascotView.setFacingRight(true);
        mascotView.dispatchMascotEvent(new MascotEvent(
                MascotEvent.Type.WELCOME, 15, MascotEvent.InterruptPolicy.DROP_IF_BUSY,
                ui.profile.reducedMotionEffective, null));

        ((TextView) root.findViewById(R.id.rw_discover_recog_heading)).setTextColor(ui.tokens.ink);
        ((TextView) root.findViewById(R.id.rw_discover_recog_sub)).setTextColor(ui.tokens.inkMuted);
        root.findViewById(R.id.rw_discover_recog_stage).setBackground(ui.tactileCardBg());
        stagePlaceholder = root.findViewById(R.id.rw_discover_recog_placeholder);
        preview = root.findViewById(R.id.rw_discover_recog_preview);
        image = root.findViewById(R.id.rw_discover_recog_image);
        status = root.findViewById(R.id.rw_discover_recog_status);
        status.setTextColor(ui.tokens.inkMuted);
        status.setText(ui.s(!hasCameraHardware() ? R.string.rw_discover_camera_missing
                : (created || state != null ? R.string.rw_discover_image_reselect : R.string.rw_discover_photo_choose)));
        created = true;

        resultsCard = root.findViewById(R.id.rw_discover_recog_results_card);
        resultsCard.setBackground(ui.tactileCardBg());

        permissionSettings = root.findViewById(R.id.rw_discover_recog_permission_btn);
        permissionSettings.setText(ui.s(R.string.rw_discover_permission_settings));
        permissionSettings.setButtonStyle(JulangTactileButton.Style.SECONDARY);
        permissionSettings.applyTokens(ui.tokens, ui.profile.reducedMotionEffective, ui.profile.hapticsAllowed,
                ui.profile.soundAllowed, ui.profile.minTouchTargetDp >= 56, ui.profile.fontScaleMultiplier);
        permissionSettings.setOnClickListener(v -> startActivity(new Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + requireContext().getPackageName()))));

        controlsPanel = root.findViewById(R.id.rw_discover_recog_controls);
        renderControls();

        ImageView privIcon = root.findViewById(R.id.rw_discover_recog_privacy_icon);
        if (privIcon.getDrawable() != null) {
            DrawableCompat.setTint(DrawableCompat.wrap(privIcon.getDrawable().mutate()), ui.tokens.primary);
        }
        ((TextView) root.findViewById(R.id.rw_discover_recog_privacy_text)).setTextColor(ui.tokens.inkMuted);
        TextView privBtn = root.findViewById(R.id.rw_discover_recog_privacy_btn);
        privBtn.setTextColor(ui.tokens.primary);
        privBtn.setOnClickListener(v -> {
            if (privacyDialog != null) privacyDialog.dismiss();
            privacyDialog = new AlertDialog.Builder(requireContext())
                    .setTitle(ui.s(R.string.rw_discover_privacy_info_title))
                    .setMessage(ui.s(R.string.rw_discover_privacy_intro))
                    .setPositiveButton(android.R.string.ok, null).show();
        });

        DiscoveryHost host = requireActivity() instanceof DiscoveryHost ? (DiscoveryHost) requireActivity() : null;
        if (host != null && host.placesClient() != null) {
            unsubscribe = host.placesClient().subscribeAccount(() -> root.post(() -> {
                if (getView() == null) return;
                generation++;
                if (uploadDialog != null) uploadDialog.dismiss();
                stopCamera();
                closeLabeler();
                busy = false;
                bitmap = null;
                image.setImageDrawable(null);
                image.setVisibility(View.GONE);
                stagePlaceholder.setVisibility(View.VISIBLE);
                resultsCard.setVisibility(View.GONE);
                uploadKey = UUID.randomUUID().toString();
                status.setText(ui.s(R.string.rw_discover_account_reset));
                renderControls();
            }));
        }

        File captureDir = requireContext().getNoBackupFilesDir();
        io.execute(() -> {
            File[] files = captureDir.listFiles((dir, name) -> name.startsWith("rw_discover_capture_") && name.endsWith(".jpg"));
            if (files != null) {
                for (File f : files) if (f.lastModified() < System.currentTimeMillis() - 300000L) f.delete();
            }
        });
        return root;
    }

    private boolean hasCameraHardware() {
        PackageManager pm = requireContext().getPackageManager();
        return pm != null && pm.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY);
    }

    @Override
    public void onResume() {
        super.onResume();
        if (permissionSettings != null && hasCameraHardware()
                && ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            permissionSettings.setVisibility(View.GONE);
        }
    }

    private void renderControls() {
        if (controlsPanel == null) return;
        controlsPanel.removeAllViews();
        if (cameraActive) {
            controlsPanel.addView(ui.button(ui.s(R.string.rw_discover_capture), true, this::takePhoto));
            controlsPanel.addView(ui.button(ui.s(R.string.rw_discover_close_camera), false, this::stopCamera));
            return;
        }
        if (bitmap == null) {
            boolean hasCamera = hasCameraHardware();
            if (hasCamera) {
                controlsPanel.addView(ui.button(ui.s(R.string.rw_discover_camera_open), true, this::promptAndOpenCamera));
            }
            controlsPanel.addView(ui.button(ui.s(R.string.rw_discover_gallery), !hasCamera, this::launchGallery));
            TextView demoLink = ui.chip(ui.s(R.string.rw_discover_demo), ui.s(R.string.rw_discover_demo), false, this::demo);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-2, -2);
            dlp.gravity = Gravity.CENTER_HORIZONTAL;
            dlp.topMargin = ui.dp(10);
            controlsPanel.addView(demoLink, dlp);
            return;
        }
        if (!demo && contextPlace != null) {
            controlsPanel.addView(ui.button(ui.s(R.string.rw_discover_upload_action), true, this::upload));
            controlsPanel.addView(ui.button(ui.s(R.string.rw_discover_recognition_retry), false, this::resetToIdle));
        } else {
            controlsPanel.addView(ui.button(ui.s(R.string.rw_discover_recognition_retry), true, this::resetToIdle));
            controlsPanel.addView(ui.button(ui.s(R.string.rw_discover_gallery), false, this::launchGallery));
        }
    }

    private void resetToIdle() {
        if (busy) return;
        bitmap = null;
        demo = false;
        image.setImageDrawable(null);
        image.setVisibility(View.GONE);
        stagePlaceholder.setVisibility(View.VISIBLE);
        resultsCard.setVisibility(View.GONE);
        status.setText(ui.s(hasCameraHardware() ? R.string.rw_discover_photo_choose : R.string.rw_discover_camera_missing));
        renderControls();
    }

    private void launchGallery() {
        if (busy) return;
        pickerGeneration = generation;
        pickerAccount = account();
        gallery.launch(new PickVisualMediaRequest.Builder()
                .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE).build());
    }

    private void promptAndOpenCamera() {
        if (busy) return;
        if (!hasCameraHardware()) {
            status.setText(ui.s(R.string.rw_discover_camera_missing));
            return;
        }
        if (consentDialog != null) consentDialog.dismiss();
        consentDialog = new AlertDialog.Builder(requireContext())
                .setTitle(ui.s(R.string.rw_discover_camera_consent_title))
                .setMessage(ui.s(R.string.rw_discover_camera_consent_body))
                .setNegativeButton(ui.s(R.string.rw_discover_cancel), null)
                .setPositiveButton(ui.s(R.string.rw_discover_continue), (d, w) -> {
                    if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.CAMERA)
                            == PackageManager.PERMISSION_GRANTED) {
                        permissionSettings.setVisibility(View.GONE);
                        startCamera();
                    } else {
                        cameraRequestGeneration = generation;
                        permission.launch(Manifest.permission.CAMERA);
                    }
                }).show();
    }

    private void startCamera() {
        if (getView() == null || !isResumed() || isHidden() || busy) return;
        if (!hasCameraHardware()) {
            status.setText(ui.s(R.string.rw_discover_camera_missing));
            return;
        }
        if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            status.setText(ui.s(R.string.rw_discover_camera_denied));
            permissionSettings.setVisibility(View.VISIBLE);
            return;
        }
        final int g = generation, binding = ++cameraBindingGeneration;
        ListenableFuture<ProcessCameraProvider> future = ProcessCameraProvider.getInstance(requireContext());
        future.addListener(() -> {
            if (g != generation || binding != cameraBindingGeneration || getView() == null || !isResumed() || isHidden()) return;
            try {
                camera = future.get();
                CameraSelector selector = camera.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)
                        ? CameraSelector.DEFAULT_BACK_CAMERA
                        : camera.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) ? CameraSelector.DEFAULT_FRONT_CAMERA : null;
                if (selector == null) {
                    status.setText(ui.s(R.string.rw_discover_camera_missing));
                    return;
                }
                stopCamera();
                previewUseCase = new Preview.Builder().build();
                capture = new ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build();
                previewUseCase.setSurfaceProvider(preview.getSurfaceProvider());
                camera.bindToLifecycle(getViewLifecycleOwner(), selector, previewUseCase, capture);
                cameraActive = true;
                stagePlaceholder.setVisibility(View.GONE);
                image.setVisibility(View.GONE);
                preview.setVisibility(View.VISIBLE);
                status.setText(ui.s(R.string.rw_discover_camera_active));
                renderControls();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                status.setText(ui.s(R.string.rw_discover_camera_canceled));
            } catch (ExecutionException | RuntimeException | CameraInfoUnavailableException e) {
                status.setText(ui.s(R.string.rw_discover_camera_error));
            }
        }, ContextCompat.getMainExecutor(requireContext()));
    }

    private void stopCamera() {
        cameraBindingGeneration++;
        if (camera != null) {
            if (previewUseCase != null) camera.unbind(previewUseCase);
            if (capture != null) camera.unbind(capture);
        }
        previewUseCase = null;
        capture = null;
        cameraActive = false;
        if (preview != null) preview.setVisibility(View.GONE);
        if (bitmap == null && stagePlaceholder != null) stagePlaceholder.setVisibility(View.VISIBLE);
        renderControls();
    }

    private void takePhoto() {
        if (!cameraActive || capture == null || busy) {
            status.setText(ui.s(R.string.rw_discover_camera_first));
            return;
        }
        try {
            File file = File.createTempFile("rw_discover_capture_", ".jpg", requireContext().getNoBackupFilesDir());
            final int g = generation;
            busy = true;
            if (preview.getDisplay() != null) capture.setTargetRotation(preview.getDisplay().getRotation());
            capture.takePicture(new ImageCapture.OutputFileOptions.Builder(file).build(),
                    ContextCompat.getMainExecutor(requireContext()), new ImageCapture.OnImageSavedCallback() {
                        @Override
                        public void onImageSaved(@NonNull ImageCapture.OutputFileResults r) {
                            if (g != generation || getView() == null) { file.delete(); return; }
                            busy = false;
                            stopCamera();
                            load(() -> new FileInputStream(file) {
                                @Override public void close() throws IOException { super.close(); file.delete(); }
                            }, false);
                        }

                        @Override
                        public void onError(@NonNull ImageCaptureException e) {
                            file.delete();
                            if (g == generation && getView() != null) {
                                busy = false;
                                status.setText(ui.s(R.string.rw_discover_capture_error));
                            }
                        }
                    });
        } catch (IOException e) {
            status.setText(ui.s(R.string.rw_discover_storage_error));
        }
    }

    private interface StreamSource {
        InputStream open() throws IOException;
    }

    private void load(StreamSource source, boolean demoMode) {
        if (busy) { status.setText(ui.s(R.string.rw_discover_busy)); return; }
        busy = true;
        status.setText(ui.s(R.string.rw_discover_preparing));
        final int g = generation;
        final View dispatcher = body;
        io.execute(() -> {
            try {
                Bitmap b = LocalImageDecoder.decode(source.open());
                dispatcher.post(() -> {
                    if (g == generation && getView() != null) { busy = false; analyze(b, demoMode); }
                    else b.recycle();
                });
            } catch (IOException | RuntimeException e) {
                dispatcher.post(() -> {
                    if (g == generation && getView() != null) {
                        busy = false;
                        status.setText(ui.s(R.string.rw_discover_image_error));
                    }
                });
            }
        });
    }

    private void demo() {
        if (busy) return;
        stopCamera();
        Bitmap b = Bitmap.createBitmap(480, 320, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        c.drawColor(ui.tokens.primaryContainer);
        Drawable drawable = ContextCompat.getDrawable(requireContext(), R.drawable.rw_discover_demo_candi);
        if (drawable != null) { drawable.setBounds(0, 0, 480, 320); drawable.draw(c); }
        analyze(b, true);
    }

    private void analyze(Bitmap b, boolean isDemo) {
        if (bitmap != b) { uploadKey = UUID.randomUUID().toString(); lastDescription = ""; }
        bitmap = b;
        demo = isDemo;
        stagePlaceholder.setVisibility(View.GONE);
        image.setVisibility(View.VISIBLE);
        image.setImageBitmap(b);
        resultsCard.setVisibility(View.GONE);
        renderControls();

        busy = true;
        status.setText(ui.s(R.string.rw_discover_analyzing));
        emit(MascotEvent.Type.THINK);
        final int g = generation;
        try {
            closeLabeler();
            labeler = ImageLabeling.getClient(new ImageLabelerOptions.Builder().setConfidenceThreshold(0.35F).build());
            final ImageLabeler active = labeler;
            active.process(InputImage.fromBitmap(b, 0)).addOnSuccessListener(labels -> {
                active.close();
                if (g != generation || getView() == null) return;
                busy = false;
                List<RecognitionEvidence.Label> evidence = new ArrayList<>();
                for (ImageLabel l : labels) evidence.add(new RecognitionEvidence.Label(l.getText(), l.getConfidence()));
                showResultsCard(new RecognitionEvidence(evidence, contextPlace, isDemo));
                emit(evidence.isEmpty() ? MascotEvent.Type.REASSURE : MascotEvent.Type.SUCCESS);
            }).addOnFailureListener(error -> {
                active.close();
                if (g == generation && getView() != null) {
                    busy = false;
                    status.setText(ui.s(R.string.rw_discover_model_error));
                    emit(MascotEvent.Type.ERROR);
                }
            });
        } catch (RuntimeException e) {
            busy = false;
            status.setText(ui.s(R.string.rw_discover_model_error));
            emit(MascotEvent.Type.ERROR);
        }
    }

    private void showResultsCard(RecognitionEvidence evidence) {
        resultsCard.removeAllViews();
        resultsCard.setBackground(ui.tactileCardBg());
        resultsCard.setVisibility(View.VISIBLE);
        if (evidence.demo) {
            TextView demoTag = ui.badge(ui.s(R.string.rw_discover_labels_demo_tag), ui.tokens.primaryContainer, ui.tokens.primary);
            LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(-2, -2);
            dLp.bottomMargin = ui.dp(6);
            resultsCard.addView(demoTag, dLp);
        }
        resultsCard.addView(ui.text(ui.s(R.string.rw_discover_labels_heading), 16, true));
        if (evidence.labels.isEmpty()) {
            resultsCard.addView(ui.text(ui.s(R.string.rw_discover_labels_empty), 14, false));
        } else {
            NumberFormat percent = NumberFormat.getPercentInstance();
            for (int i = 0; i < Math.min(4, evidence.labels.size()); i++) {
                RecognitionEvidence.Label label = evidence.labels.get(i);
                LinearLayout row = ui.row();
                LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(-1, -2);
                rLp.topMargin = ui.dp(8);
                TextView labelTv = ui.text(label.text, 14, true);
                labelTv.setPadding(0, 0, 0, 0);
                row.addView(labelTv, new LinearLayout.LayoutParams(0, -2, 1f));
                row.addView(ui.badge(percent.format(label.confidence), ui.tokens.primaryContainer, ui.tokens.primary));
                resultsCard.addView(row, rLp);

                ProgressBar bar = new ProgressBar(requireContext(), null, android.R.attr.progressBarStyleHorizontal);
                bar.setMax(100);
                bar.setProgress(Math.round(label.confidence * 100f));
                bar.setProgressTintList(ColorStateList.valueOf(ui.tokens.primary));
                bar.setProgressBackgroundTintList(ColorStateList.valueOf(ui.tokens.primaryContainer));
                LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(-1, ui.dp(6));
                bLp.topMargin = ui.dp(4);
                resultsCard.addView(bar, bLp);
            }
        }
        TextView note = ui.text(ui.s(R.string.rw_discover_labels_warning), 13, false);
        note.setPadding(0, ui.dp(10), 0, 0);
        resultsCard.addView(note);
        status.setText(ui.s(R.string.rw_discover_labels_heading));
    }

    private void upload() {
        if (uploadDialog != null && uploadDialog.isShowing()) return;
        DiscoveryHost host = requireActivity() instanceof DiscoveryHost ? (DiscoveryHost) requireActivity() : null;
        PlacesClient client = host == null ? null : host.placesClient();
        if (contextPlace == null) { status.setText(ui.s(R.string.rw_discover_place_first)); return; }
        if (bitmap == null || demo || busy) { status.setText(ui.s(R.string.rw_discover_own_photo_first)); return; }
        if (client == null || "guest_local".equals(client.accountId())) { status.setText(ui.s(R.string.rw_discover_upload_signin)); return; }

        LinearLayout form = ui.column();
        form.setPadding(ui.dp(16), ui.dp(8), ui.dp(16), ui.dp(4));
        EditText alt = ui.input(ui.s(R.string.rw_discover_upload_description), true);
        alt.setText(lastDescription);
        alt.setFilters(new InputFilter[]{new InputFilter.LengthFilter(200)});
        form.addView(alt);
        CheckBox consent = new CheckBox(requireContext());
        consent.setTextColor(ui.tokens.ink);
        consent.setText(ui.s(R.string.rw_discover_upload_rights));
        consent.setMinHeight(ui.dp(48));
        form.addView(consent);

        final Bitmap selected = bitmap;
        final String expected = client.accountId();
        final int g = generation;
        AlertDialog dialog = new AlertDialog.Builder(requireContext())
                .setTitle(ui.s(R.string.rw_discover_upload_title))
                .setMessage(ui.s(R.string.rw_discover_upload_body))
                .setView(form)
                .setNegativeButton(ui.s(R.string.rw_discover_cancel), null)
                .setPositiveButton(ui.s(R.string.rw_discover_upload_send), null)
                .create();
        uploadDialog = dialog;
        dialog.setOnShowListener(v -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(button -> {
            if (g != generation || getView() == null || !expected.equals(client.accountId())) { dialog.dismiss(); return; }
            String description = alt.getText().toString().trim();
            if (!consent.isChecked() || description.isEmpty() || description.length() > 200) {
                alt.setError(ui.s(R.string.rw_discover_upload_invalid));
                return;
            }
            if (!description.equals(lastDescription)) { uploadKey = UUID.randomUUID().toString(); lastDescription = description; }
            final String k = uploadKey;
            dialog.dismiss();
            busy = true;
            status.setText(ui.s(R.string.rw_discover_uploading));
            final View dispatcher = body;
            io.execute(() -> {
                AppResult<com.google.gson.JsonObject> r;
                try {
                    byte[] png = LocalImageDecoder.png(selected);
                    r = client.asAccount(expected, () -> client.upload(contextPlace, png, description, "CC-BY-4.0", k));
                } catch (IOException e) {
                    r = AppResult.error(ui.s(R.string.rw_discover_encoded_large), "media_encode", false);
                }
                final AppResult<?> result = r;
                dispatcher.post(() -> {
                    if (g == generation && getView() != null) {
                        busy = false;
                        status.setText(expected.equals(client.accountId())
                                ? (result.hasData() ? ui.s(R.string.rw_discover_upload_received) : result.getUserRecoveryMessage())
                                : ui.s(R.string.rw_discover_upload_account_changed));
                    }
                });
            });
        }));
        dialog.show();
    }

    private String account() {
        DiscoveryHost host = requireActivity() instanceof DiscoveryHost ? (DiscoveryHost) requireActivity() : null;
        return host == null || host.placesClient() == null ? "guest_local" : host.placesClient().accountId();
    }

    private void emit(MascotEvent.Type type) {
        MascotEvent ev = new MascotEvent(type, 30, MascotEvent.InterruptPolicy.DROP_IF_BUSY, ui.profile.reducedMotionEffective, null);
        if (mascotView != null) mascotView.dispatchMascotEvent(ev);
        if (requireActivity() instanceof DiscoveryHost) ((DiscoveryHost) requireActivity()).mascot(ev);
    }

    private void closeLabeler() {
        if (labeler != null) {
            try { labeler.close(); } catch (RuntimeException ignored) {}
            labeler = null;
        }
    }

    @Override public void onPause() { stopCamera(); super.onPause(); }

    @Override
    public void onDestroyView() {
        generation++;
        unsubscribe.run();
        if (uploadDialog != null) { uploadDialog.dismiss(); uploadDialog = null; }
        if (privacyDialog != null) { privacyDialog.dismiss(); privacyDialog = null; }
        if (consentDialog != null) { consentDialog.dismiss(); consentDialog = null; }
        stopCamera();
        closeLabeler();
        if (io != null) io.shutdownNow();
        mascotView = null;
        image = null;
        stagePlaceholder = null;
        resultsCard = null;
        controlsPanel = null;
        bitmap = null;
        body = null;
        status = null;
        preview = null;
        super.onDestroyView();
    }
}
