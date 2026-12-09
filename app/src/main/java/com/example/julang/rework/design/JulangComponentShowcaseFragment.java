package com.example.julang.rework.design;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;
import androidx.fragment.app.Fragment;

import com.example.julang.R;
import com.example.julang.rework.core.contracts.AppResult;
import com.example.julang.rework.core.contracts.PreferencesContract;
import com.example.julang.rework.settings.AccessibilityEffectApplier;
import com.example.julang.rework.settings.JulangPreferencesStore;

/**
 * Runnable component and state reference screen observing live JulangPreferencesStore tokens and accessibility settings.
 */
public class JulangComponentShowcaseFragment extends Fragment implements PreferencesContract.PreferenceObserver {

    private final AppResult.State[] cycleStates = new AppResult.State[]{
            AppResult.State.EMPTY,
            AppResult.State.OFFLINE,
            AppResult.State.PERMISSION_REQUIRED,
            AppResult.State.STALE,
            AppResult.State.ERROR,
            AppResult.State.LOADING
    };
    private int stateIdx;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private JulangPreferencesStore store;
    private View rootView;
    private TextView headingView;
    private TextView subView;
    private JulangTactileButton primaryBtn;
    private JulangTactileButton secondaryBtn;
    private JulangStateView stateView;
    private JulangBottomNavShellView navView;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.rw_design_showcase_fragment, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        store = JulangPreferencesStore.create(requireContext(), "guest_local");
        rootView = view;
        headingView = view.findViewById(R.id.rw_design_showcase_heading);
        subView = view.findViewById(R.id.rw_design_showcase_sub);
        ViewCompat.setAccessibilityHeading(headingView, true);

        primaryBtn = view.findViewById(R.id.rw_design_showcase_primary_btn);
        primaryBtn.setText(getString(R.string.rw_design_showcase_primary_cta));
        primaryBtn.setButtonStyle(JulangTactileButton.Style.PRIMARY);

        secondaryBtn = view.findViewById(R.id.rw_design_showcase_secondary_btn);
        secondaryBtn.setText(getString(R.string.rw_design_showcase_secondary_cta));
        secondaryBtn.setButtonStyle(JulangTactileButton.Style.SECONDARY);

        stateView = view.findViewById(R.id.rw_design_showcase_state);
        navView = view.findViewById(R.id.rw_design_showcase_bottom_nav);

        primaryBtn.setOnClickListener(v -> advanceState());
        secondaryBtn.setOnClickListener(v -> resetState());

        store.addObserver(this);
        applySnapshot(store.snapshot());
    }

    @Override
    public void onDestroyView() {
        if (store != null) {
            store.removeObserver(this);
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

    private void advanceState() {
        stateIdx = (stateIdx + 1) % cycleStates.length;
        renderCurrentState();
    }

    private void resetState() {
        stateIdx = 0;
        renderCurrentState();
    }

    private void renderCurrentState() {
        stateView.renderState(cycleStates[stateIdx], null, v -> advanceState());
    }

    private void applySnapshot(PreferencesContract.PreferencesSnapshot prefs) {
        JulangTokens tokens = JulangThemeResolver.resolve(requireContext(), prefs);
        AccessibilityEffectApplier.AppliedProfile profile =
                AccessibilityEffectApplier.compute(prefs, systemAnimatorScale());

        rootView.setBackgroundColor(tokens.canvas);
        headingView.setTextColor(tokens.ink);
        headingView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f * profile.fontScaleMultiplier);
        subView.setTextColor(tokens.inkMuted);
        subView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f * profile.fontScaleMultiplier);

        primaryBtn.applyTokens(tokens, profile.reducedMotionEffective, profile.hapticsAllowed,
                profile.soundAllowed, prefs.largerTouchTargets, profile.fontScaleMultiplier);
        secondaryBtn.applyTokens(tokens, profile.reducedMotionEffective, profile.hapticsAllowed,
                profile.soundAllowed, prefs.largerTouchTargets, profile.fontScaleMultiplier);
        stateView.applyTokens(tokens, profile.reducedMotionEffective, profile.hapticsAllowed,
                profile.soundAllowed, prefs.largerTouchTargets, profile.fontScaleMultiplier);
        navView.applyTokens(tokens, profile.fontScaleMultiplier, profile.soundAllowed);
        renderCurrentState();
    }

    private float systemAnimatorScale() {
        try {
            return Settings.Global.getFloat(
                    requireContext().getContentResolver(),
                    Settings.Global.ANIMATOR_DURATION_SCALE, 1.0f);
        } catch (Exception ignored) {
            return 1.0f;
        }
    }
}
