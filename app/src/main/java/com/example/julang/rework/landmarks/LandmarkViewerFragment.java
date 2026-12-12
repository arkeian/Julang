package com.example.julang.rework.landmarks;

import android.app.ActivityManager;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;

import com.example.julang.R;
import com.example.julang.rework.core.contracts.MascotEvent;
import com.example.julang.rework.core.contracts.PreferencesContract;
import com.example.julang.rework.design.JulangSubpageHeader;
import com.example.julang.rework.design.JulangTactileButton;
import com.example.julang.rework.design.JulangThemeResolver;
import com.example.julang.rework.design.JulangTokens;
import com.example.julang.rework.downloads.AssetPacksFragment;
import com.example.julang.rework.downloads.AssetPackDownloadManager;
import com.example.julang.rework.downloads.AssetPackManifest;
import com.example.julang.rework.downloads.PackArchiveVerifier;
import com.example.julang.rework.mascot.JulangMascotView;
import com.example.julang.rework.settings.JulangPreferencesStore;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.util.List;

/**
 * Interactive native viewer for prerendered landmark viewpoints and hotspots ([3D008]-[3D020]).
 * Distinct from Map 2D mode, provides accessible non-gesture navigation & textual alternatives,
 * and falls back honestly when a place has no 3D scene pack or device RAM is severely constrained.
 */
public final class LandmarkViewerFragment extends Fragment {
    private static final String ARG_PLACE_ID = "place_id";
    private static final String STATE_VIEWPOINT_INDEX = "viewpoint_index";
    private static final String CATALOG_ASSET = "rework/landmarks/landmark_catalog_v1.json";

    private JulangTokens tokens;
    private boolean reducedMotion;
    private LandmarkSceneModel sceneModel;
    private LandmarkCapabilityChecker.Tier capabilityTier = LandmarkCapabilityChecker.Tier.STANDARD_960P;
    private int currentViewpointIdx;
    private Bitmap activeBitmap;
    private File installedSceneDir;
    private String requestedPlaceId = "borobudur";

    private JulangMascotView mascotView;
    private LandmarkPanoramaView panoramaView;
    private TextView titleTv;
    private TextView modeTv;
    private TextView badgeTv;
    private TextView viewpointLabelTv;
    private TextView noteTitleTv;
    private TextView noteBodyTv;
    private LinearLayout hotspotsList;
    private View stageCard;

    public static LandmarkViewerFragment create(@Nullable String placeId) {
        LandmarkViewerFragment f = new LandmarkViewerFragment();
        Bundle b = new Bundle();
        if (placeId != null) b.putString(ARG_PLACE_ID, placeId);
        f.setArguments(b);
        return f;
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (getArguments() != null && getArguments().containsKey(ARG_PLACE_ID)) {
            requestedPlaceId = getArguments().getString(ARG_PLACE_ID, "borobudur");
        }
        if (savedInstanceState != null) {
            currentViewpointIdx = savedInstanceState.getInt(STATE_VIEWPOINT_INDEX, 0);
        }
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle state) {
        Context appCtx = requireContext().getApplicationContext();
        JulangPreferencesStore store = appCtx instanceof com.example.julang.JulangApplication
                ? ((com.example.julang.JulangApplication) appCtx).getPreferencesStore()
                : JulangPreferencesStore.create(appCtx, "guest_local");
        PreferencesContract.PreferencesSnapshot snap = store.snapshot();
        tokens = JulangThemeResolver.resolve(requireContext(), snap);
        reducedMotion = snap != null && snap.reducedMotion;

        View root = inflater.inflate(R.layout.rw_landmarks_viewer_fragment, container, false);
        root.setBackgroundColor(tokens.canvas);
        LinearLayout body = root.findViewById(R.id.rw_landmarks_body);
        ViewCompat.setOnApplyWindowInsetsListener(body, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.ime());
            v.setPadding(dp(20), dp(12) + bars.top, dp(20), dp(28) + bars.bottom);
            return insets;
        });

        mascotView = root.findViewById(R.id.rw_landmarks_mascot);
        mascotView.setFacingRight(true);
        mascotView.dispatchMascotEvent(new MascotEvent(
                MascotEvent.Type.WELCOME, 15, MascotEvent.InterruptPolicy.DROP_IF_BUSY, reducedMotion, null));

        titleTv = root.findViewById(R.id.rw_landmarks_title_tv);
        modeTv = root.findViewById(R.id.rw_landmarks_mode_tv);
        badgeTv = root.findViewById(R.id.rw_landmarks_classification_badge);
        stageCard = root.findViewById(R.id.rw_landmarks_stage_card);
        panoramaView = root.findViewById(R.id.rw_landmarks_panorama_view);
        viewpointLabelTv = root.findViewById(R.id.rw_landmarks_viewpoint_label);
        noteTitleTv = root.findViewById(R.id.rw_landmarks_note_title);
        noteBodyTv = root.findViewById(R.id.rw_landmarks_note_body);
        hotspotsList = root.findViewById(R.id.rw_landmarks_hotspots_list);

        titleTv.setTextColor(tokens.ink);
        modeTv.setTextColor(tokens.inkMuted);
        viewpointLabelTv.setTextColor(tokens.ink);
        noteTitleTv.setTextColor(tokens.ink);
        noteBodyTv.setTextColor(tokens.inkMuted);

        GradientDrawable badgeBg = new GradientDrawable();
        badgeBg.setColor(tokens.surfaceElevated);
        badgeBg.setCornerRadius(dp(99));
        badgeBg.setStroke(dp(1), tokens.outline);
        badgeTv.setBackground(badgeBg);
        badgeTv.setTextColor(tokens.inkMuted);

        panoramaView.setThemeColors(tokens.primary, tokens.warning);
        panoramaView.setHotspotListener(this::selectHotspot);

        JulangSubpageHeader header = root.findViewById(R.id.rw_landmarks_header);
        if (getParentFragmentManager().getBackStackEntryCount() > 0) {
            header.setTitle(getString(R.string.rw_map_action_3d));
            header.applyTokens(tokens, 1.0f);
            header.setOnBackClickListener(v -> getParentFragmentManager().popBackStack());
        } else {
            header.setVisibility(View.GONE);
        }

        LinearLayout controlsRow = root.findViewById(R.id.rw_landmarks_controls_row);
        controlsRow.setOrientation(LinearLayout.VERTICAL);
        LinearLayout navRow = new LinearLayout(requireContext());
        navRow.setOrientation(LinearLayout.HORIZONTAL);
        TextView prevBtn = buildChip(getString(R.string.rw_landmarks_prev_view), false, () -> stepViewpoint(-1));
        TextView nextBtn = buildChip(getString(R.string.rw_landmarks_next_view), true, () -> stepViewpoint(1));
        LinearLayout.LayoutParams prevLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f);
        LinearLayout.LayoutParams nextLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f);
        nextLp.setMarginStart(dp(8));
        navRow.addView(prevBtn, prevLp);
        navRow.addView(nextBtn, nextLp);
        controlsRow.addView(navRow, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        TextView zoomBtn = buildChip(getString(R.string.rw_landmarks_zoom_toggle), false, () -> panoramaView.toggleZoom());
        LinearLayout.LayoutParams zoomLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        zoomLp.topMargin = dp(8);
        controlsRow.addView(zoomBtn, zoomLp);

        JulangTactileButton packsBtn = root.findViewById(R.id.rw_landmarks_packs_btn);
        packsBtn.setText(getString(R.string.rw_landmarks_manage_packs));
        packsBtn.setButtonStyle(JulangTactileButton.Style.SECONDARY);
        packsBtn.applyTokens(tokens, reducedMotion, true, true, false, 1.0f);
        packsBtn.setOnClickListener(v -> {
            if (getId() != View.NO_ID && getId() != 0) {
                getParentFragmentManager()
                        .beginTransaction()
                        .replace(getId(), new AssetPacksFragment())
                        .addToBackStack("rw_downloads_packs")
                        .commit();
            }
        });

        loadSceneAndCapability();
        bindCurrentViewpoint();
        return root;
    }

    private void loadSceneAndCapability() {
        sceneModel = null;
        installedSceneDir = null;
        File packsRoot = new File(requireContext().getNoBackupFilesDir(), "rw_packs");
        try (InputStream is = requireContext().getAssets().open("rework/landmarks/pack_catalog_v1.json")) {
            AssetPackDownloadManager manager = new AssetPackDownloadManager(packsRoot, null);
            for (AssetPackManifest pack : AssetPackManifest.catalogFromStream(is).safePacks()) {
                if (pack == null || !requestedPlaceId.equals(pack.placeId)
                        || manager.inspectInitialState(pack).status != AssetPackDownloadManager.Status.INSTALLED) continue;
                File directory = new File(packsRoot, pack.packId);
                try (InputStream scene = new FileInputStream(new File(directory, "scene.json"))) {
                    LandmarkSceneModel candidate = LandmarkSceneModel.fromStream(scene);
                    if (requestedPlaceId.equals(candidate.placeId) && pack.assetId.equals(candidate.assetId)) {
                        sceneModel = candidate;
                        installedSceneDir = directory;
                        break;
                    }
                }
            }
        } catch (Exception ignored) {
            // Unverified, corrupt or interrupted installs use the bundled preview.
        }
        if (sceneModel == null) {
            try (InputStream is = requireContext().getAssets().open(CATALOG_ASSET)) {
                LandmarkSceneModel candidate = LandmarkSceneModel.fromStream(is);
                if (candidate != null && (requestedPlaceId == null || requestedPlaceId.equals(candidate.placeId))) {
                    sceneModel = candidate;
                }
            } catch (Exception ignored) {
                sceneModel = null;
            }
        }

        ActivityManager am = (ActivityManager) requireContext().getSystemService(Context.ACTIVITY_SERVICE);
        boolean lowRam = am != null && am.isLowRamDevice();
        long maxHeap = Runtime.getRuntime().maxMemory();
        capabilityTier = LandmarkCapabilityChecker.evaluate(maxHeap, lowRam, sceneModel != null);
    }

    private void bindCurrentViewpoint() {
        if (sceneModel == null || sceneModel.safeViewpoints().isEmpty() || !capabilityTier.supports3dStage) {
            stageCard.setVisibility(View.GONE);
            viewpointLabelTv.setVisibility(View.GONE);
            hotspotsList.removeAllViews();
            titleTv.setText(getString(R.string.rw_landmarks_missing_title));
            noteTitleTv.setText(capabilityTier == LandmarkCapabilityChecker.Tier.FALLBACK_2D && sceneModel != null
                    ? getString(R.string.rw_landmarks_fallback_2d)
                    : getString(R.string.rw_landmarks_missing_title));
            noteBodyTv.setText(getString(R.string.rw_landmarks_missing_body));
            return;
        }

        titleTv.setText(sceneModel.title);
        badgeTv.setText(sceneModel.isIllustrativeReconstruction()
                ? getString(R.string.rw_landmarks_reconstruction_badge) : sceneModel.subtitle);

        List<LandmarkSceneModel.Viewpoint> views = sceneModel.safeViewpoints();
        currentViewpointIdx = ((currentViewpointIdx % views.size()) + views.size()) % views.size();
        LandmarkSceneModel.Viewpoint vp = views.get(currentViewpointIdx);

        viewpointLabelTv.setText(getResources().getQuantityString(
                R.plurals.rw_landmarks_viewpoint_counter,
                views.size(),
                currentViewpointIdx + 1,
                views.size(),
                vp.title));
        panoramaView.setContentDescription(getString(R.string.rw_landmarks_image_desc, sceneModel.title, vp.title));

        recycleBitmap();
        activeBitmap = decodeViewpointBitmap(vp, capabilityTier.inSampleSize);
        if (activeBitmap == null) {
            panoramaView.setViewpointData(null, null, null);
            stageCard.setVisibility(View.GONE);
            hotspotsList.removeAllViews();
            noteTitleTv.setText(R.string.rw_landmarks_missing_title);
            noteBodyTv.setText(R.string.rw_landmarks_missing_body);
            return;
        }
        stageCard.setVisibility(View.VISIBLE);

        LandmarkSceneModel.Hotspot initial = vp.safeHotspots().isEmpty() ? null : vp.safeHotspots().get(0);
        panoramaView.setViewpointData(activeBitmap, vp.safeHotspots(), initial == null ? null : initial.id);
        if (initial != null) {
            selectHotspot(initial);
        } else if (capabilityTier == LandmarkCapabilityChecker.Tier.COMPACT_HALF_RES) {
            noteTitleTv.setText(vp.title);
            noteBodyTv.setText(getString(R.string.rw_landmarks_low_ram_notice));
        }

        // Accessible textual list alternative for every hotspot ([3D014])
        hotspotsList.removeAllViews();
        for (LandmarkSceneModel.Hotspot h : vp.safeHotspots()) {
            TextView pill = buildChip(h.title, false, () -> {
                panoramaView.setSelectedHotspotId(h.id);
                selectHotspot(h);
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.topMargin = dp(8);
            hotspotsList.addView(pill, lp);
        }
    }

    private void selectHotspot(LandmarkSceneModel.Hotspot h) {
        noteTitleTv.setText(h.title);
        noteBodyTv.setText(h.note);
        if (mascotView != null) {
            mascotView.dispatchMascotEvent(new MascotEvent(
                    MascotEvent.Type.SUCCESS, 20, MascotEvent.InterruptPolicy.DROP_IF_BUSY, reducedMotion, null));
        }
    }

    private void stepViewpoint(int delta) {
        if (sceneModel == null || sceneModel.safeViewpoints().isEmpty()) return;
        currentViewpointIdx += delta;
        bindCurrentViewpoint();
    }

    @Nullable
    private Bitmap decodeViewpointBitmap(LandmarkSceneModel.Viewpoint viewpoint, int inSampleSize) {
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inSampleSize = inSampleSize;
        opts.inPreferredConfig = Bitmap.Config.RGB_565;

        File installed = installedSceneDir == null ? null
                : new File(new File(installedSceneDir, "views"), viewpoint.fileName);
        if (installed != null && installed.isFile()) {
            try (InputStream is = new FileInputStream(installed)) {
                if (installed.length() == viewpoint.bytes
                        && viewpoint.sha256.equalsIgnoreCase(PackArchiveVerifier.computeSha256(installed))) {
                    return decodeBounded(is, opts, viewpoint);
                }
            } catch (Exception | OutOfMemoryError ignored) {
                // Fall back to bundled preview asset
            }
        }
        try (InputStream is = requireContext().getAssets().open("rework/landmarks/" + viewpoint.fileName)) {
            return decodeBounded(is, opts, viewpoint);
        } catch (Exception | OutOfMemoryError ignored) {
            return null;
        }
    }

    private Bitmap decodeBounded(InputStream input, BitmapFactory.Options options,
                                 LandmarkSceneModel.Viewpoint viewpoint) throws java.io.IOException {
        java.io.BufferedInputStream buffered = new java.io.BufferedInputStream(input);
        buffered.mark(256 * 1024);
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeStream(buffered, null, bounds);
        if (bounds.outWidth != viewpoint.width || bounds.outHeight != viewpoint.height) return null;
        buffered.reset();
        return BitmapFactory.decodeStream(buffered, null, options);
    }

    private TextView buildChip(String label, boolean primary, Runnable onClick) {
        TextView tv = new TextView(requireContext());
        tv.setText(label);
        tv.setMinHeight(dp(48));
        tv.setGravity(android.view.Gravity.CENTER);
        tv.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13.5f);
        tv.setTextColor(primary ? tokens.onPrimary : tokens.ink);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(24));
        bg.setColor(primary ? tokens.primary : tokens.surface);
        bg.setStroke(dp(primary ? 0 : 1), tokens.outline);
        tv.setBackground(bg);
        tv.setPadding(dp(14), dp(8), dp(14), dp(8));
        tv.setClickable(true);
        tv.setFocusable(true);
        tv.setOnClickListener(v -> onClick.run());
        return tv;
    }

    private View withMarginStart(View v) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.setMarginStart(dp(8));
        v.setLayoutParams(lp);
        return v;
    }

    private void recycleBitmap() {
        if (activeBitmap != null && !activeBitmap.isRecycled()) {
            activeBitmap.recycle();
        }
        activeBitmap = null;
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(STATE_VIEWPOINT_INDEX, currentViewpointIdx);
    }

    @Override
    public void onDestroyView() {
        if (panoramaView != null) panoramaView.setViewpointData(null, null, null);
        recycleBitmap();
        super.onDestroyView();
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
