package com.example.julang.rework.startup;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;
import androidx.fragment.app.Fragment;

import com.example.julang.R;
import com.example.julang.rework.core.contracts.AppResult;
import com.example.julang.rework.core.contracts.PreferencesContract;
import com.example.julang.rework.design.JulangStateView;
import com.example.julang.rework.design.JulangTactileButton;
import com.example.julang.rework.design.JulangThemeResolver;
import com.example.julang.rework.design.JulangTokens;
import com.example.julang.rework.settings.AccessibilityEffectApplier;
import com.example.julang.rework.settings.JulangPreferencesStore;

import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Application-controlled #009353 Nusantara startup scene binding real StartupCoordinator progress
 * (no artificial delay), centered status text below minimal progress bar, error/retry, and
 * reduced-motion static support ([L001]-[L011]).
 */
public class StartupLoadingFragment extends Fragment implements PreferencesContract.PreferenceObserver {

    public interface HostListener {
        void onStartupFinished(boolean degradedOfflineMode);
    }

    private static final String ARG_COMPLETED = "completed_tasks";
    private static final String ARG_DEGRADED = "degraded_offline";
    private static final long MIN_SPLASH_REVEAL_MS = 950L;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private ExecutorService executor;
    private JulangPreferencesStore preferencesStore;
    private StartupCoordinator coordinator;
    private HostListener hostListener;
    private List<StartupTask> pendingTasks = Collections.emptyList();
    private boolean knownTotalWeight = true;

    private JulangStartupSceneView sceneView;
    private TextView titleTv;
    private ProgressBar progressBar;
    private TextView statusTv;
    private JulangStateView errorStateView;
    private JulangTactileButton offlineContinueBtn;

    public void setTasks(@NonNull List<StartupTask> tasks, boolean knownTotalWeight) {
        this.pendingTasks = tasks;
        this.knownTotalWeight = knownTotalWeight;
    }

    public void setHostListener(@Nullable HostListener listener) {
        this.hostListener = listener;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.rw_startup_fragment, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        executor = Executors.newSingleThreadExecutor();
        if (requireContext().getApplicationContext() instanceof com.example.julang.JulangApplication) {
            preferencesStore = ((com.example.julang.JulangApplication) requireContext().getApplicationContext())
                    .getPreferencesStore();
        } else {
            preferencesStore = JulangPreferencesStore.create(requireContext(), "guest_local");
        }

        sceneView = view.findViewById(R.id.rw_startup_scene_view);
        titleTv = view.findViewById(R.id.rw_startup_title_tv);
        progressBar = view.findViewById(R.id.rw_startup_progress_bar);
        statusTv = view.findViewById(R.id.rw_startup_status_tv);
        errorStateView = view.findViewById(R.id.rw_startup_error_state);
        offlineContinueBtn = view.findViewById(R.id.rw_startup_offline_btn);

        ViewCompat.setAccessibilityHeading(titleTv, true);
        offlineContinueBtn.setButtonStyle(JulangTactileButton.Style.SECONDARY);
        offlineContinueBtn.setText(getString(R.string.rw_startup_action_continue_offline));
        offlineContinueBtn.setOnClickListener(v -> {
            if (hostListener != null) {
                hostListener.onStartupFinished(true);
            }
        });

        coordinator = new StartupCoordinator(pendingTasks, knownTotalWeight);
        if (savedInstanceState != null) {
            int completed = savedInstanceState.getInt(ARG_COMPLETED, 0);
            boolean degraded = savedInstanceState.getBoolean(ARG_DEGRADED, false);
            coordinator.restoreSnapshot(new StartupCoordinator.ProgressSnapshot(
                    0, !knownTotalWeight, getString(R.string.rw_startup_status_loading),
                    AppResult.State.LOADING, null, degraded, completed, pendingTasks.size()));
        }

        preferencesStore.addObserver(this);
        applySnapshot(preferencesStore.snapshot());
        runInitialization();
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        if (coordinator != null) {
            StartupCoordinator.ProgressSnapshot snap = coordinator.getLastSnapshot();
            outState.putInt(ARG_COMPLETED, snap.completedTaskCount);
            outState.putBoolean(ARG_DEGRADED, snap.degradedOfflineMode);
        }
    }

    @Override
    public void onDestroyView() {
        if (executor != null) {
            executor.shutdownNow();
        }
        if (preferencesStore != null) {
            preferencesStore.removeObserver(this);
        }
        super.onDestroyView();
    }

    @Override
    public void onPreferencesChanged(PreferencesContract.PreferencesSnapshot snapshot) {
        mainHandler.post(() -> {
            if (isAdded() && getView() != null) {
                applySnapshot(snapshot);
            }
        });
    }

    private void runInitialization() {
        errorStateView.setVisibility(View.GONE);
        offlineContinueBtn.setVisibility(View.GONE);
        final long startTimeMs = android.os.SystemClock.elapsedRealtime();
        executor.execute(() -> {
            AppResult<StartupCoordinator.ProgressSnapshot> result = coordinator.executeAll(snap ->
                    mainHandler.post(() -> {
                        if (isAdded() && getView() != null) {
                            renderProgress(snap);
                        }
                    }));
            PreferencesContract.PreferencesSnapshot snap = preferencesStore.snapshot();
            AccessibilityEffectApplier.AppliedProfile profile =
                    AccessibilityEffectApplier.compute(snap, readAnimatorScale());
            long elapsed = android.os.SystemClock.elapsedRealtime() - startTimeMs;
            long remainingMs = profile.reducedMotionEffective ? 0L : Math.max(0L, MIN_SPLASH_REVEAL_MS - elapsed);
            mainHandler.postDelayed(() -> {
                if (!isAdded() || getView() == null) {
                    return;
                }
                if (result.getState() == AppResult.State.SUCCESS
                        || result.getState() == AppResult.State.OFFLINE) {
                    if (hostListener != null) {
                        hostListener.onStartupFinished(result.getState() == AppResult.State.OFFLINE);
                    }
                } else {
                    errorStateView.setVisibility(View.VISIBLE);
                    errorStateView.renderState(
                            result.getState(),
                            result.getUserRecoveryMessage(),
                            v -> runInitialization());
                    offlineContinueBtn.setVisibility(View.VISIBLE);
                }
            }, remainingMs);
        });
    }

    private void renderProgress(StartupCoordinator.ProgressSnapshot snap) {
        progressBar.setIndeterminate(snap.indeterminate);
        if (!snap.indeterminate) {
            progressBar.setProgress(snap.percent);
        }
        statusTv.setText(snap.statusTextIndonesian);
    }

    private void applySnapshot(PreferencesContract.PreferencesSnapshot snap) {
        sceneView.applyPreferences(snap);
        JulangTokens tokens = JulangThemeResolver.resolve(requireContext(), snap);
        AccessibilityEffectApplier.AppliedProfile profile =
                AccessibilityEffectApplier.compute(snap, readAnimatorScale());
        errorStateView.applyTokens(tokens, profile.reducedMotionEffective, profile.hapticsAllowed,
                profile.soundAllowed, snap.largerTouchTargets, profile.fontScaleMultiplier);
        offlineContinueBtn.applyTokens(tokens, profile.reducedMotionEffective, profile.hapticsAllowed,
                profile.soundAllowed, snap.largerTouchTargets, profile.fontScaleMultiplier);
    }

    private float readAnimatorScale() {
        try {
            return Settings.Global.getFloat(
                    requireContext().getContentResolver(),
                    Settings.Global.ANIMATOR_DURATION_SCALE,
                    1.0f);
        } catch (Throwable ignored) {
            return 1.0f;
        }
    }
}
