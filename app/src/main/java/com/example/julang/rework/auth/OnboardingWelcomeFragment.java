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
import com.example.julang.rework.core.contracts.MascotEvent;
import com.example.julang.rework.core.contracts.PreferencesContract;
import com.example.julang.rework.design.JulangTactileButton;
import com.example.julang.rework.design.JulangThemeResolver;
import com.example.julang.rework.design.JulangTokens;
import com.example.julang.rework.mascot.JulangMascotView;
import com.example.julang.rework.settings.AccessibilityEffectApplier;
import com.example.julang.rework.settings.JulangPreferencesStore;

/**
 * Single-viewport welcome onboarding featuring Julang's hornbill hero, 3 concise capabilities,
 * primary exploration CTA, and discreet account sign-in entry.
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
    private JulangMascotView heroMascot;
    private View highlightsCard;
    private ImageView icMap;
    private ImageView icDiscover;
    private ImageView icCommunity;
    private TextView titleTv;
    private TextView subtitleTv;
    private TextView tour1Title;
    private TextView tour1Desc;
    private TextView tour2Title;
    private TextView tour2Desc;
    private TextView tour3Title;
    private TextView tour3Desc;
    private JulangTactileButton startBtn;
    private Button signInLinkBtn;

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
        if (hostListener == null && getActivity() instanceof HostListener) {
            hostListener = (HostListener) getActivity();
        }
        if (getActivity() instanceof AuthSessionManager.Host) {
            preferencesStore = ((AuthSessionManager.Host) getActivity()).preferencesStore();
        } else {
            preferencesStore = JulangPreferencesStore.create(requireContext(), "guest_local");
        }

        rootView = view.findViewById(R.id.rw_auth_onboarding_root);
        heroMascot = view.findViewById(R.id.rw_auth_onboarding_hero_mascot);
        highlightsCard = view.findViewById(R.id.rw_auth_onboarding_highlights);
        icMap = view.findViewById(R.id.rw_auth_onboarding_ic_map);
        icDiscover = view.findViewById(R.id.rw_auth_onboarding_ic_discover);
        icCommunity = view.findViewById(R.id.rw_auth_onboarding_ic_community);
        titleTv = view.findViewById(R.id.rw_auth_onboarding_title_tv);
        subtitleTv = view.findViewById(R.id.rw_auth_onboarding_subtitle_tv);
        tour1Title = view.findViewById(R.id.rw_auth_onboarding_tour_1_title);
        tour1Desc = view.findViewById(R.id.rw_auth_onboarding_tour_1_desc);
        tour2Title = view.findViewById(R.id.rw_auth_onboarding_tour_2_title);
        tour2Desc = view.findViewById(R.id.rw_auth_onboarding_tour_2_desc);
        tour3Title = view.findViewById(R.id.rw_auth_onboarding_tour_3_title);
        tour3Desc = view.findViewById(R.id.rw_auth_onboarding_tour_3_desc);
        startBtn = view.findViewById(R.id.rw_auth_onboarding_start_btn);
        signInLinkBtn = view.findViewById(R.id.rw_auth_onboarding_signin_btn);

        ViewCompat.setAccessibilityHeading(titleTv, true);
        startBtn.setButtonStyle(JulangTactileButton.Style.PRIMARY);
        startBtn.setText(getString(R.string.rw_auth_onboarding_cta_start));

        startBtn.setOnClickListener(v -> finishGuest());
        signInLinkBtn.setOnClickListener(v -> openSignIn());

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
        float density = getResources().getDisplayMetrics().density;
        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setShape(GradientDrawable.RECTANGLE);
        cardBg.setCornerRadius(16f * density);
        cardBg.setColor(tokens.surface);
        cardBg.setStroke(Math.round(tokens.outlineStrokeDp * density), tokens.outline);
        highlightsCard.setBackground(cardBg);

        heroMascot.setFacingRight(true);
        heroMascot.applyPreferences(snap);
        heroMascot.dispatchMascotEvent(new MascotEvent(
                MascotEvent.Type.WELCOME, 15, MascotEvent.InterruptPolicy.DROP_IF_BUSY,
                profile.reducedMotionEffective, null));
        icMap.setColorFilter(tokens.primary);
        icDiscover.setColorFilter(tokens.accentAmber);
        icCommunity.setColorFilter(tokens.accentIndigo);

        titleTv.setTextColor(tokens.ink);
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f * profile.fontScaleMultiplier);
        subtitleTv.setTextColor(tokens.inkMuted);
        subtitleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f * profile.fontScaleMultiplier);

        for (TextView t : new TextView[]{tour1Title, tour2Title, tour3Title}) {
            t.setTextColor(tokens.ink);
        }
        for (TextView d : new TextView[]{tour1Desc, tour2Desc, tour3Desc}) {
            d.setTextColor(tokens.inkMuted);
        }

        signInLinkBtn.setTextColor(tokens.primary);
        startBtn.applyTokens(tokens, profile.reducedMotionEffective, profile.hapticsAllowed,
                profile.soundAllowed, snap.largerTouchTargets, profile.fontScaleMultiplier);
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

    private void finishGuest() {
        if (hostListener != null) {
            hostListener.onOnboardingContinueAsGuest();
        }
    }

    private void openSignIn() {
        if (hostListener != null) {
            hostListener.onOnboardingChooseSignIn();
        }
    }
}
