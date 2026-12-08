package com.example.julang.rework.auth;

import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;
import androidx.fragment.app.Fragment;

import com.example.julang.R;
import com.example.julang.rework.core.contracts.PreferencesContract;
import com.example.julang.rework.design.JulangTactileButton;
import com.example.julang.rework.design.JulangThemeResolver;
import com.example.julang.rework.design.JulangTokens;
import com.example.julang.rework.settings.AccessibilityEffectApplier;
import com.example.julang.rework.settings.JulangPreferencesStore;
import com.google.android.material.materialswitch.MaterialSwitch;

/**
 * Duolingo-inspired skippable onboarding welcome screen with non-sensitive accessibility setup
 * and explicit Guest vs Account choice ([U001], [U004], [U014], [U015]).
 */
public class OnboardingWelcomeFragment extends Fragment implements PreferencesContract.PreferenceObserver {

    public interface HostListener {
        void onOnboardingChooseSignIn();

        void onOnboardingContinueAsGuest();
    }

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private JulangPreferencesStore preferencesStore;
    private HostListener hostListener;

    private View rootView;
    private View heroCard;
    private View tourCard;
    private View a11yCard;
    private ImageView heroIcon;
    private TextView badgeTv;
    private TextView titleTv;
    private TextView subtitleTv;
    private TextView tourHeadingTv;
    private TextView tour1Tv;
    private TextView tour2Tv;
    private TextView tour3Tv;
    private TextView a11yHeadingTv;
    private TextView a11yCaptionTv;
    private Button skipBtn;
    private MaterialSwitch textLargeSwitch;
    private MaterialSwitch reducedMotionSwitch;
    private MaterialSwitch leftHandSwitch;
    private JulangTactileButton accountBtn;
    private JulangTactileButton guestBtn;
    private boolean bindingSwitches;

    public void setHostListener(@Nullable HostListener hostListener) {
        this.hostListener = hostListener;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.rw_auth_onboarding, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        preferencesStore = JulangPreferencesStore.create(requireContext(), "guest_local");

        rootView = view.findViewById(R.id.rw_auth_onboarding_root);
        heroCard = view.findViewById(R.id.rw_auth_onboarding_hero_card);
        tourCard = view.findViewById(R.id.rw_auth_onboarding_tour_card);
        a11yCard = view.findViewById(R.id.rw_auth_onboarding_a11y_card);
        heroIcon = view.findViewById(R.id.rw_auth_onboarding_hero_icon);
        badgeTv = view.findViewById(R.id.rw_auth_onboarding_badge_tv);
        titleTv = view.findViewById(R.id.rw_auth_onboarding_title_tv);
        subtitleTv = view.findViewById(R.id.rw_auth_onboarding_subtitle_tv);
        tourHeadingTv = view.findViewById(R.id.rw_auth_onboarding_tour_heading);
        tour1Tv = view.findViewById(R.id.rw_auth_onboarding_tour_1);
        tour2Tv = view.findViewById(R.id.rw_auth_onboarding_tour_2);
        tour3Tv = view.findViewById(R.id.rw_auth_onboarding_tour_3);
        a11yHeadingTv = view.findViewById(R.id.rw_auth_onboarding_a11y_heading);
        a11yCaptionTv = view.findViewById(R.id.rw_auth_onboarding_a11y_caption_tv);
        skipBtn = view.findViewById(R.id.rw_auth_onboarding_skip_btn);
        textLargeSwitch = view.findViewById(R.id.rw_auth_onboarding_text_large_switch);
        reducedMotionSwitch = view.findViewById(R.id.rw_auth_onboarding_reduced_motion_switch);
        leftHandSwitch = view.findViewById(R.id.rw_auth_onboarding_left_hand_switch);
        accountBtn = view.findViewById(R.id.rw_auth_onboarding_account_btn);
        guestBtn = view.findViewById(R.id.rw_auth_onboarding_guest_btn);

        ViewCompat.setAccessibilityHeading(titleTv, true);
        ViewCompat.setAccessibilityHeading(tourHeadingTv, true);
        ViewCompat.setAccessibilityHeading(a11yHeadingTv, true);

        accountBtn.setButtonStyle(JulangTactileButton.Style.PRIMARY);
        accountBtn.setText(getString(R.string.rw_auth_onboarding_cta_account));
        guestBtn.setButtonStyle(JulangTactileButton.Style.SECONDARY);
        guestBtn.setText(getString(R.string.rw_auth_onboarding_cta_guest));

        textLargeSwitch.setOnCheckedChangeListener((btn, checked) -> {
            if (!bindingSwitches) {
                preferencesStore.setTextScalePercent(checked ? 125 : 100, checked);
            }
        });
        reducedMotionSwitch.setOnCheckedChangeListener((btn, checked) -> {
            if (!bindingSwitches) {
                preferencesStore.setReducedMotion(checked, true);
            }
        });
        leftHandSwitch.setOnCheckedChangeListener((btn, checked) -> {
            if (!bindingSwitches) {
                preferencesStore.setHandedness(checked
                        ? PreferencesContract.Handedness.LEFT
                        : PreferencesContract.Handedness.RIGHT);
            }
        });

        skipBtn.setOnClickListener(v -> finishGuest());
        guestBtn.setOnClickListener(v -> finishGuest());
        accountBtn.setOnClickListener(v -> openSignIn());

        preferencesStore.addObserver(this);
        applySnapshot(preferencesStore.snapshot());
    }

    @Override
    public void onDestroyView() {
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

    private void applySnapshot(PreferencesContract.PreferencesSnapshot snap) {
        JulangTokens tokens = JulangThemeResolver.resolve(requireContext(), snap);
        AccessibilityEffectApplier.AppliedProfile profile =
                AccessibilityEffectApplier.compute(snap, systemAnimatorScale());

        rootView.setBackgroundColor(tokens.canvas);
        styleCard(heroCard, tokens, false);
        styleCard(tourCard, tokens, true);
        styleCard(a11yCard, tokens, true);
        heroIcon.setColorFilter(tokens.primary);

        badgeTv.setTextColor(tokens.primary);
        titleTv.setTextColor(tokens.ink);
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f * profile.fontScaleMultiplier);
        subtitleTv.setTextColor(tokens.inkMuted);
        subtitleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f * profile.fontScaleMultiplier);

        tourHeadingTv.setTextColor(tokens.ink);
        tourHeadingTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f * profile.fontScaleMultiplier);
        tour1Tv.setTextColor(tokens.ink);
        tour2Tv.setTextColor(tokens.ink);
        tour3Tv.setTextColor(tokens.ink);
        tour1Tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f * profile.fontScaleMultiplier);
        tour2Tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f * profile.fontScaleMultiplier);
        tour3Tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f * profile.fontScaleMultiplier);

        a11yHeadingTv.setTextColor(tokens.ink);
        a11yHeadingTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f * profile.fontScaleMultiplier);
        a11yCaptionTv.setTextColor(tokens.inkMuted);
        a11yCaptionTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f * profile.fontScaleMultiplier);
        skipBtn.setTextColor(tokens.primary);

        int minPx = Math.round(profile.minTouchTargetDp * getResources().getDisplayMetrics().density);
        skipBtn.setMinimumHeight(minPx);
        textLargeSwitch.setMinimumHeight(minPx);
        reducedMotionSwitch.setMinimumHeight(minPx);
        leftHandSwitch.setMinimumHeight(minPx);
        textLargeSwitch.setTextColor(tokens.ink);
        reducedMotionSwitch.setTextColor(tokens.ink);
        leftHandSwitch.setTextColor(tokens.ink);

        bindingSwitches = true;
        textLargeSwitch.setChecked(snap.textScalePercent >= 125);
        reducedMotionSwitch.setChecked(snap.reducedMotion);
        leftHandSwitch.setChecked(snap.handedness == PreferencesContract.Handedness.LEFT);
        bindingSwitches = false;

        accountBtn.applyTokens(tokens, profile.reducedMotionEffective, profile.hapticsAllowed,
                profile.soundAllowed, snap.largerTouchTargets, profile.fontScaleMultiplier);
        guestBtn.applyTokens(tokens, profile.reducedMotionEffective, profile.hapticsAllowed,
                profile.soundAllowed, snap.largerTouchTargets, profile.fontScaleMultiplier);
    }

    private void styleCard(View card, JulangTokens tokens, boolean elevated) {
        float density = getResources().getDisplayMetrics().density;
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setCornerRadius(16f * density);
        bg.setColor(elevated ? tokens.surface : tokens.primaryContainer);
        bg.setStroke(Math.round(tokens.outlineStrokeDp * density), tokens.outline);
        card.setBackground(bg);
    }

    private void finishGuest() {
        if (hostListener != null) {
            hostListener.onOnboardingContinueAsGuest();
        } else if (getParentFragmentManager().getBackStackEntryCount() > 0) {
            getParentFragmentManager().popBackStack();
        }
    }

    private void openSignIn() {
        if (hostListener != null) {
            hostListener.onOnboardingChooseSignIn();
        }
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
