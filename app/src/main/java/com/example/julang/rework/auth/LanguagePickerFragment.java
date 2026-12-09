package com.example.julang.rework.auth;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.os.LocaleListCompat;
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
import com.example.julang.rework.settings.SystemAccessibilitySnapshot;

import java.util.Locale;

/**
 * First-startup 6-language selector gating onboarding so visitors from across Indonesia,
 * Malaysia, and international travelers experience Julang in their own language from launch.
 */
public class LanguagePickerFragment extends Fragment {

    public interface HostListener {
        void onLanguageChosen(@NonNull String languageTag);
    }

    private static final class LangOption {
        final String tag;
        final String codeBadge;
        final String nativeName;
        final String localGreeting;

        LangOption(String tag, String codeBadge, String nativeName, String localGreeting) {
            this.tag = tag;
            this.codeBadge = codeBadge;
            this.nativeName = nativeName;
            this.localGreeting = localGreeting;
        }
    }

    private static final LangOption[] OPTIONS = new LangOption[]{
            new LangOption("id", "ID", "Bahasa Indonesia", "Jelajahi Nusantara dalam Bahasa Indonesia"),
            new LangOption("en", "EN", "English", "Explore Indonesia's heritage in English"),
            new LangOption("ms", "MS", "Bahasa Melayu", "Terokai warisan Nusantara dalam Bahasa Melayu"),
            new LangOption("es", "ES", "Español", "Descubre el patrimonio indonesio en español"),
            new LangOption("fr", "FR", "Français", "Explorez le patrimoine indonésien en français"),
            new LangOption("nl", "NL", "Nederlands", "Ontdek Indonesisch erfgoed in het Nederlands")
    };

    private static final String[] CONTINUE_LABELS = {
            "Lanjutkan", "Continue", "Teruskan", "Continuar", "Continuer", "Doorgaan"
    };

    private HostListener hostListener;
    private JulangPreferencesStore prefsStore;
    private String selectedTag = "id";

    private View rootView;
    private JulangMascotView mascotView;
    private TextView titleTv;
    private TextView subtitleTv;
    private LinearLayout listLayout;
    private JulangTactileButton continueBtn;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.rw_auth_language_picker, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        if (getActivity() instanceof HostListener) {
            hostListener = (HostListener) getActivity();
        }
        if (getActivity() instanceof AuthSessionManager.Host) {
            prefsStore = ((AuthSessionManager.Host) getActivity()).preferencesStore();
        } else {
            prefsStore = JulangPreferencesStore.create(requireContext(), "guest_local");
        }

        LocaleListCompat cur = AppCompatDelegate.getApplicationLocales();
        if (!cur.isEmpty() && cur.get(0) != null) {
            selectedTag = normalizeSupportedTag(cur.get(0).getLanguage());
        } else {
            String saved = requireContext()
                    .getSharedPreferences("rw_shell_prefs", Context.MODE_PRIVATE)
                    .getString("app_language_tag", "");
            if (!saved.isEmpty()) {
                selectedTag = normalizeSupportedTag(saved);
            } else {
                selectedTag = normalizeSupportedTag(Locale.getDefault().getLanguage());
            }
        }

        rootView = view.findViewById(R.id.rw_lang_picker_root);
        mascotView = view.findViewById(R.id.rw_lang_picker_mascot);
        titleTv = view.findViewById(R.id.rw_lang_picker_title_tv);
        subtitleTv = view.findViewById(R.id.rw_lang_picker_subtitle_tv);
        listLayout = view.findViewById(R.id.rw_lang_picker_list);
        continueBtn = view.findViewById(R.id.rw_lang_picker_continue_btn);

        ViewCompat.setAccessibilityHeading(titleTv, true);
        continueBtn.setButtonStyle(JulangTactileButton.Style.PRIMARY);
        continueBtn.setOnClickListener(v -> confirmLanguage());

        mascotView.setFacingRight(true);
        PreferencesContract.PreferencesSnapshot snap = prefsStore.snapshot();
        mascotView.applyPreferences(snap);
        mascotView.dispatchMascotEvent(new MascotEvent(
                MascotEvent.Type.WELCOME, 20, MascotEvent.InterruptPolicy.PREEMPT_IF_HIGHER, snap.reducedMotion, null));

        renderOptions();
    }

    private void renderOptions() {
        PreferencesContract.PreferencesSnapshot snap = prefsStore.snapshot();
        JulangTokens tokens = JulangThemeResolver.resolve(requireContext(), snap);
        AccessibilityEffectApplier.AppliedProfile profile = AccessibilityEffectApplier.compute(
                snap, SystemAccessibilitySnapshot.capture(requireContext()));
        float d = getResources().getDisplayMetrics().density;

        rootView.setBackgroundColor(tokens.canvas);
        titleTv.setTextColor(tokens.ink);
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f * profile.fontScaleMultiplier);
        subtitleTv.setTextColor(tokens.inkMuted);
        subtitleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f * profile.fontScaleMultiplier);

        listLayout.removeAllViews();
        int selIdx = 0;
        for (int i = 0; i < OPTIONS.length; i++) {
            LangOption opt = OPTIONS[i];
            boolean selected = opt.tag.equals(selectedTag);
            if (selected) selIdx = i;

            LinearLayout row = new LinearLayout(requireContext());
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinimumHeight(Math.round(profile.minTouchTargetDp * d));
            row.setPadding(Math.round(14 * d), Math.round(12 * d), Math.round(14 * d), Math.round(12 * d));

            GradientDrawable cardBg = new GradientDrawable();
            cardBg.setCornerRadius(16f * d);
            cardBg.setColor(selected ? tokens.primaryContainer : tokens.surface);
            cardBg.setStroke(Math.round((selected ? 2f : Math.max(1f, tokens.outlineStrokeDp)) * d),
                    selected ? tokens.primary : tokens.outline);
            row.setBackground(cardBg);

            TextView badge = new TextView(requireContext());
            badge.setText(opt.codeBadge);
            badge.setGravity(Gravity.CENTER);
            badge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f * profile.fontScaleMultiplier);
            badge.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            badge.setTextColor(selected ? tokens.onPrimary : tokens.primary);
            GradientDrawable badgeBg = new GradientDrawable();
            badgeBg.setCornerRadius(10f * d);
            badgeBg.setColor(selected ? tokens.primary : tokens.primaryContainer);
            badge.setBackground(badgeBg);
            LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(Math.round(42 * d), Math.round(32 * d));
            bLp.setMarginEnd(Math.round(12 * d));
            row.addView(badge, bLp);

            LinearLayout col = new LinearLayout(requireContext());
            col.setOrientation(LinearLayout.VERTICAL);
            TextView nameTv = new TextView(requireContext());
            nameTv.setText(opt.nativeName);
            nameTv.setTextColor(tokens.ink);
            nameTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            nameTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f * profile.fontScaleMultiplier);
            col.addView(nameTv);

            TextView subTv = new TextView(requireContext());
            subTv.setText(opt.localGreeting);
            subTv.setTextColor(tokens.inkMuted);
            subTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f * profile.fontScaleMultiplier);
            col.addView(subTv);
            row.addView(col, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            ImageView checkIv = new ImageView(requireContext());
            checkIv.setImageResource(R.drawable.rw_design_ic_check_circle);
            checkIv.setColorFilter(tokens.primary);
            checkIv.setVisibility(selected ? View.VISIBLE : View.INVISIBLE);
            row.addView(checkIv, new LinearLayout.LayoutParams(Math.round(22 * d), Math.round(22 * d)));

            row.setClickable(true);
            row.setFocusable(true);
            row.setContentDescription(opt.nativeName);
            row.setOnClickListener(v -> {
                selectedTag = opt.tag;
                renderOptions();
            });

            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            rowLp.bottomMargin = Math.round(10 * d);
            listLayout.addView(row, rowLp);
        }

        continueBtn.setText(CONTINUE_LABELS[selIdx]);
        continueBtn.applyTokens(tokens, profile.reducedMotionEffective, profile.hapticsAllowed,
                profile.soundAllowed, snap.largerTouchTargets, profile.fontScaleMultiplier);
    }

    private void confirmLanguage() {
        requireContext().getSharedPreferences("rw_shell_prefs", Context.MODE_PRIVATE)
                .edit()
                .putBoolean("language_chosen", true)
                .putString("app_language_tag", selectedTag)
                .apply();
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(selectedTag));
        if (hostListener != null) {
            hostListener.onLanguageChosen(selectedTag);
        }
    }

    private static String normalizeSupportedTag(@Nullable String raw) {
        if (raw == null) return "id";
        String l = raw.toLowerCase(Locale.ROOT);
        if (l.startsWith("en")) return "en";
        if (l.startsWith("ms")) return "ms";
        if (l.startsWith("es")) return "es";
        if (l.startsWith("fr")) return "fr";
        if (l.startsWith("nl")) return "nl";
        return "id";
    }
}
