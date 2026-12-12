package com.example.julang.rework.settings;

import android.content.res.Resources;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.content.res.ResourcesCompat;
import androidx.core.os.LocaleListCompat;
import androidx.core.view.ViewCompat;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.julang.R;
import com.example.julang.rework.core.contracts.AppResult;
import com.example.julang.rework.core.contracts.PreferencesContract;
import com.example.julang.rework.design.JulangStateView;
import com.example.julang.rework.design.JulangThemeResolver;
import com.example.julang.rework.design.JulangTokens;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.Locale;
import java.util.List;

/**
 * Comprehensive Settings & Accessibility screen with grouped categories, live search,
 * observable preference behavior, system permission shortcuts, and sensor diagnostics.
 */
public class SettingsFragment extends Fragment implements
        PreferencesContract.PreferenceObserver,
        SettingsAdapter.Listener {

    public interface SettingsHost {
        void configureSettingsAdapters(SettingsAdapterRegistry registry);
        void openLegacyConversations();
    }

    private JulangPreferencesStore store;
    private final SettingsAdapterRegistry adapters = new SettingsAdapterRegistry();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private SettingsAdapter adapter;

    private View rootView;
    private TextView titleView;
    private View searchBox;
    private ImageView searchIcon;
    private EditText searchInput;
    private ImageButton searchClearBtn;
    private RecyclerView recyclerView;
    private JulangStateView emptyStateView;
    private String currentQuery = "";
    @Nullable private BottomSheetDialog activeSheet;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.rw_settings_fragment, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        if (getActivity() instanceof com.example.julang.rework.auth.AuthSessionManager.Host) {
            store = ((com.example.julang.rework.auth.AuthSessionManager.Host) getActivity()).preferencesStore();
        } else {
            store = JulangPreferencesStore.create(requireContext(), "guest_local");
        }
        if (getActivity() instanceof SettingsHost) {
            ((SettingsHost) getActivity()).configureSettingsAdapters(adapters);
        }

        rootView = view.findViewById(R.id.rw_settings_root);
        titleView = view.findViewById(R.id.rw_settings_title_tv);
        ViewCompat.setAccessibilityHeading(titleView, true);
        searchBox = view.findViewById(R.id.rw_settings_search_box);
        searchIcon = view.findViewById(R.id.rw_settings_search_icon);
        searchInput = view.findViewById(R.id.rw_settings_search_input);
        searchClearBtn = view.findViewById(R.id.rw_settings_search_clear_btn);
        recyclerView = view.findViewById(R.id.rw_settings_list);
        emptyStateView = view.findViewById(R.id.rw_settings_empty_state);

        PreferencesContract.PreferencesSnapshot snap = store.snapshot();
        JulangTokens tokens = JulangThemeResolver.resolve(requireContext(), snap);
        AccessibilityEffectApplier.AppliedProfile profile =
                AccessibilityEffectApplier.compute(snap, SystemAccessibilitySnapshot.capture(requireContext()));

        adapter = new SettingsAdapter(tokens, profile, this);
        recyclerView.setLayoutManager(new LinearLayoutManager(requireContext()));
        recyclerView.setAdapter(adapter);

        searchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                currentQuery = s == null ? "" : s.toString();
                searchClearBtn.setVisibility(currentQuery.trim().isEmpty() ? View.GONE : View.VISIBLE);
                render(store.snapshot());
            }
        });
        searchClearBtn.setOnClickListener(v -> searchInput.setText(""));

        store.addObserver(this);
        render(snap);
    }

    @Override
    public void onDestroyView() {
        if (activeSheet != null) {
            activeSheet.dismiss();
            activeSheet = null;
        }
        if (store != null) {
            store.removeObserver(this);
        }
        super.onDestroyView();
    }

    @Override
    public void onPreferencesChanged(PreferencesContract.PreferencesSnapshot snapshot) {
        mainHandler.post(() -> {
            if (isAdded() && getView() != null) {
                render(snapshot);
            }
        });
    }

    private void render(PreferencesContract.PreferencesSnapshot snapshot) {
        if (!isAdded()) {
            return;
        }
        JulangTokens tokens = JulangThemeResolver.resolve(requireContext(), snapshot);
        AccessibilityEffectApplier.AppliedProfile profile =
                AccessibilityEffectApplier.compute(snapshot, SystemAccessibilitySnapshot.capture(requireContext()));

        rootView.setBackgroundColor(tokens.canvas);
        titleView.setTextColor(tokens.ink);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f * profile.fontScaleMultiplier);

        float density = getResources().getDisplayMetrics().density;
        GradientDrawable searchBg = new GradientDrawable();
        searchBg.setShape(GradientDrawable.RECTANGLE);
        searchBg.setCornerRadius(14 * density);
        searchBg.setColor(tokens.surface);
        searchBg.setStroke(Math.round(tokens.outlineStrokeDp * density), tokens.outline);
        searchBox.setBackground(searchBg);
        searchBox.setMinimumHeight(Math.round(profile.minTouchTargetDp * density));
        searchIcon.setColorFilter(tokens.inkMuted);
        searchInput.setTextColor(tokens.ink);
        searchInput.setHintTextColor(tokens.inkMuted);
        searchInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f * profile.fontScaleMultiplier);
        searchClearBtn.setColorFilter(tokens.inkMuted);

        String permSummary = SystemDiagnosticsAdapter.permissionStatusSummary(requireContext());
        com.example.julang.rework.notifications.NotificationPreferences notifPrefs = null;
        if (requireContext().getApplicationContext() instanceof com.example.julang.JulangApplication) {
            notifPrefs = ((com.example.julang.JulangApplication) requireContext().getApplicationContext())
                    .getNotificationManager().preferences();
        }
        String activeLang = resolveActiveLanguageTag();
        List<SettingsCatalog.Item> items = SettingsCatalog.build(snapshot, adapters, permSummary, notifPrefs, activeLang);
        List<SettingsSearchFilter.Row> rows = SettingsSearchFilter.filterToRows(items, currentQuery);

        adapter.submit(rows, tokens, profile, activeLang);
        boolean empty = rows.isEmpty();
        recyclerView.setVisibility(empty ? View.GONE : View.VISIBLE);
        emptyStateView.setVisibility(empty ? View.VISIBLE : View.GONE);
        if (empty) {
            emptyStateView.applyTokens(tokens, profile.reducedMotionEffective,
                    profile.hapticsAllowed, profile.soundAllowed,
                    snapshot.largerTouchTargets, profile.fontScaleMultiplier);
            emptyStateView.renderState(AppResult.State.EMPTY,
                    getString(R.string.rw_settings_empty_body),
                    v -> searchInput.setText(""));
        }
    }

    @Override
    public void onToggleChanged(SettingsCatalog.Item item, boolean newValue) {
        switch (item.id) {
            case "high_contrast":
                store.setHighContrast(newValue);
                break;
            case "bold_readability":
                store.setBoldReadability(newValue);
                break;
            case "larger_targets":
                store.setLargerTouchTargets(newValue);
                break;
            case "reduced_motion":
                store.setReducedMotion(newValue, true);
                break;
            case "decorative_animation":
                store.setDecorativeAnimationEnabled(newValue);
                break;
            case "mascot_floating":
                store.setMascotFloatingEnabled(newValue);
                break;
            case "mascot_snippets":
                store.setMascotProactiveSnippets(newValue);
                break;
            case "sound_feedback":
                store.setSoundFeedbackEnabled(newValue);
                break;
            case "haptics":
                store.setHapticsEnabled(newValue);
                break;
            case "simplified_map":
                store.setSimplifiedMapStyle(newValue);
                break;
            case "wifi_only_downloads":
                store.setWifiOnlyDownloads(newValue);
                break;
            case "remote_ai_consent":
                store.setRemoteAiConsent(newValue);
                break;
            case "notif_weather":
            case "notif_community":
            case "notif_general":
                if (requireContext().getApplicationContext() instanceof com.example.julang.JulangApplication) {
                    com.example.julang.rework.notifications.NotificationPreferences np =
                            ((com.example.julang.JulangApplication) requireContext().getApplicationContext())
                                    .getNotificationManager().preferences();
                    if ("notif_weather".equals(item.id)) np.setWeatherAlertsEnabled(newValue);
                    else if ("notif_community".equals(item.id)) np.setCommunityRepliesEnabled(newValue);
                    else np.setGeneralTipsEnabled(newValue);
                    render(store.snapshot());
                }
                break;
            default:
                break;
        }
    }

    @Override
    public void onItemActivated(SettingsCatalog.Item item) {
        String lang = resolveActiveLanguageTag();
        PreferencesContract.PreferencesSnapshot snap = store.snapshot();
        switch (item.id) {
            case "theme_mode":
                int activeThemeIdx = snap.themeMode == PreferencesContract.ThemeMode.LIGHT ? 1
                        : (snap.themeMode == PreferencesContract.ThemeMode.DARK ? 2 : 0);
                ChoiceOption[] themeOpts = {
                        new ChoiceOption(
                                lText(lang, "Ikuti Ponsel", "Follow Phone", "Ikut Telefon", "Seguir teléfono", "Suivre l'appareil", "Volg apparaat"),
                                lText(lang, "Otomatis menyesuaikan tema terang/gelap ponsel", "Automatically match your device light or dark mode", "Ikut mod cerah/gelap peranti secara automatik", "Se adapta automáticamente al tema del dispositivo", "S'adapte au mode clair ou sombre de l'appareil", "Past automatisch het lichte of donkere systeemthema toe"),
                                null, R.drawable.rw_design_ic_layers, activeThemeIdx == 0),
                        new ChoiceOption(
                                lText(lang, "Terang", "Light", "Cerah", "Claro", "Clair", "Licht"),
                                lText(lang, "Latar bersih nyaman di luar ruangan", "Crisp bright canvas for daylight clarity", "Paparan cerah jelas di bawah cahaya matahari", "Fondo luminoso ideal para exteriores", "Thème lumineux idéal en extérieur", "Heldere weergave voor overdag"),
                                null, R.drawable.rw_design_ic_weather_sun, activeThemeIdx == 1),
                        new ChoiceOption(
                                lText(lang, "Gelap", "Dark", "Gelap", "Oscuro", "Sombre", "Donker"),
                                lText(lang, "Nyaman di mata saat malam atau cahaya redup", "Warm dark slate surface that eases night viewing", "Permukaan gelap selesa untuk malam hari", "Superficie oscura cómoda por la noche", "Surface sombre reposante le soir", "Donker palet voor comfort in het donker"),
                                null, R.drawable.rw_design_ic_weather_night, activeThemeIdx == 2)
                };
                showCustomChoiceSheet(item.title, themeOpts, idx -> {
                    PreferencesContract.ThemeMode[] vals = {
                            PreferencesContract.ThemeMode.SYSTEM,
                            PreferencesContract.ThemeMode.LIGHT,
                            PreferencesContract.ThemeMode.DARK
                    };
                    store.setThemeMode(vals[idx]);
                });
                break;
            case "app_language":
                String[] langTags = {"id", "en", "ms", "es", "fr", "nl"};
                ChoiceOption[] langOpts = {
                        new ChoiceOption("Bahasa Indonesia", "Jelajahi Nusantara dalam Bahasa Indonesia", "ID", 0, lang.startsWith("id") || lang.startsWith("in")),
                        new ChoiceOption("English", "Explore Indonesia's heritage in English", "EN", 0, lang.startsWith("en")),
                        new ChoiceOption("Bahasa Melayu", "Terokai warisan Nusantara dalam Bahasa Melayu", "MS", 0, lang.startsWith("ms")),
                        new ChoiceOption("Español", "Descubre el patrimonio indonesio en español", "ES", 0, lang.startsWith("es")),
                        new ChoiceOption("Français", "Explorez le patrimoine indonésien en français", "FR", 0, lang.startsWith("fr")),
                        new ChoiceOption("Nederlands", "Ontdek Indonesisch erfgoed in het Nederlands", "NL", 0, lang.startsWith("nl"))
                };
                showCustomChoiceSheet(item.title, langOpts, idx -> {
                    String tag = langTags[idx];
                    requireContext().getSharedPreferences("rw_shell_prefs", android.content.Context.MODE_PRIVATE)
                            .edit()
                            .putString("app_language_tag", tag)
                            .putBoolean("language_chosen", true)
                            .apply();
                    AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag));
                });
                break;
            case "text_scale":
                int[] pcts = {100, 125, 150, 175, 200};
                ChoiceOption[] scaleOpts = {
                        new ChoiceOption("100% (" + lText(lang, "Standar", "Default", "Biasa", "Estándar", "Standard", "Standaard") + ")", null, null, 0, snap.textScalePercent == 100),
                        new ChoiceOption("125%", null, null, 0, snap.textScalePercent == 125),
                        new ChoiceOption("150%", null, null, 0, snap.textScalePercent == 150),
                        new ChoiceOption("175%", null, null, 0, snap.textScalePercent == 175),
                        new ChoiceOption("200%", null, null, 0, snap.textScalePercent == 200)
                };
                showCustomChoiceSheet(item.title, scaleOpts, idx ->
                        store.setTextScalePercent(pcts[idx], idx != 0));
                break;
            case "handedness":
                boolean left = snap.handedness == PreferencesContract.Handedness.LEFT;
                ChoiceOption[] handOpts = {
                        new ChoiceOption(lText(lang, "Tangan Kanan", "Right Hand", "Tangan Kanan", "Mano derecha", "Main droite", "Rechterhand"), null, null, 0, !left),
                        new ChoiceOption(lText(lang, "Tangan Kiri", "Left Hand", "Tangan Kiri", "Mano izquierda", "Main gauche", "Linkerhand"), null, null, 0, left)
                };
                showCustomChoiceSheet(item.title, handOpts, idx ->
                        store.setHandedness(idx == 1
                                ? PreferencesContract.Handedness.LEFT
                                : PreferencesContract.Handedness.RIGHT));
                break;
            case "density":
                boolean compact = snap.density == PreferencesContract.Density.COMPACT;
                ChoiceOption[] densOpts = {
                        new ChoiceOption(lText(lang, "Nyaman", "Comfortable", "Selesa", "Cómodo", "Confortable", "Comfortabel"), null, null, 0, !compact),
                        new ChoiceOption(lText(lang, "Ringkas", "Compact", "Padat", "Compacto", "Compact", "Compact"), null, null, 0, compact)
                };
                showCustomChoiceSheet(item.title, densOpts, idx ->
                        store.setDensity(idx == 1
                                ? PreferencesContract.Density.COMPACT
                                : PreferencesContract.Density.COMFORTABLE));
                break;
            case "route_audio":
                PreferencesContract.RouteAudioMode ra = snap.routeAudioMode;
                ChoiceOption[] routeOpts = {
                        new ChoiceOption(lText(lang, "Bisukan", "Muted", "Bisukan", "Silenciado", "Muet", "Gedempt"), null, null, 0, ra == PreferencesContract.RouteAudioMode.MUTE),
                        new ChoiceOption(lText(lang, "Peringatan Penting", "Essential Alerts", "Amaran Penting", "Alertas clave", "Alertes essentielles", "Belangrijke meldingen"), null, null, 0, ra == PreferencesContract.RouteAudioMode.ESSENTIAL_ALERTS),
                        new ChoiceOption(lText(lang, "Panduan Lengkap", "Full Guidance", "Panduan Lengkap", "Guía completa", "Guidage complet", "Volledig advies"), null, null, 0, ra == PreferencesContract.RouteAudioMode.FULL_GUIDANCE)
                };
                showCustomChoiceSheet(item.title, routeOpts, idx -> {
                    PreferencesContract.RouteAudioMode[] vals = {
                            PreferencesContract.RouteAudioMode.MUTE,
                            PreferencesContract.RouteAudioMode.ESSENTIAL_ALERTS,
                            PreferencesContract.RouteAudioMode.FULL_GUIDANCE
                    };
                    store.setRouteAudioMode(vals[idx]);
                });
                break;
            case "system_permissions":
                SystemDiagnosticsAdapter.openSystemAppSettings(requireContext());
                break;
            case "sensor_diagnostics":
                new MaterialAlertDialogBuilder(requireContext())
                        .setTitle(R.string.rw_settings_sensor_title)
                        .setMessage(SystemDiagnosticsAdapter.sensorHardwareReport(requireContext()))
                        .setPositiveButton(R.string.rw_settings_ok, null)
                        .show();
                break;
            case "credits_sources":
                new MaterialAlertDialogBuilder(requireContext())
                        .setTitle(R.string.rw_settings_credits_title)
                        .setMessage(R.string.rw_settings_credits_body)
                        .setPositiveButton(R.string.rw_settings_ok, null)
                        .show();
                break;
            case "account_session":
                invokeSlot(SettingsAdapterRegistry.AdapterSlot.ACCOUNT_SESSION);
                break;
            case "weather_provider":
                invokeSlot(SettingsAdapterRegistry.AdapterSlot.WEATHER_PROVIDER);
                break;
            case "offline_packs":
                invokeSlot(SettingsAdapterRegistry.AdapterSlot.OFFLINE_PACKS);
                break;
            case "legacy_conversations":
                if (getActivity() instanceof SettingsHost) {
                    ((SettingsHost) getActivity()).openLegacyConversations();
                }
                break;
            case "local_ai_packs":
                invokeSlot(SettingsAdapterRegistry.AdapterSlot.LOCAL_AI_MODELS);
                break;
            case "notif_test":
                invokeSlot(SettingsAdapterRegistry.AdapterSlot.NOTIFICATIONS);
                render(store.snapshot());
                break;
            case "reset_defaults":
                new MaterialAlertDialogBuilder(requireContext())
                        .setTitle(R.string.rw_settings_reset_title)
                        .setMessage(R.string.rw_settings_reset_message)
                        .setPositiveButton(R.string.rw_settings_reset_confirm, (d, w) -> store.resetToSystemDefaults())
                        .setNegativeButton(R.string.rw_settings_cancel, null)
                        .show();
                break;
            default:
                break;
        }
    }

    private void invokeSlot(SettingsAdapterRegistry.AdapterSlot slot) {
        SettingsAdapterRegistry.SettingsActionAdapter adapter = adapters.get(slot);
        if (adapter != null && adapter.isActionable()) {
            adapter.invoke();
        }
    }

    private interface ChoiceCallback {
        void onSelected(int index);
    }

    private static final class ChoiceOption {
        final String title;
        @Nullable final String subtitle;
        @Nullable final String codeBadge;
        @DrawableRes final int iconRes;
        final boolean selected;

        ChoiceOption(String title, @Nullable String subtitle, @Nullable String codeBadge,
                     @DrawableRes int iconRes, boolean selected) {
            this.title = title;
            this.subtitle = subtitle;
            this.codeBadge = codeBadge;
            this.iconRes = iconRes;
            this.selected = selected;
        }
    }

    private void showCustomChoiceSheet(String title, ChoiceOption[] options, ChoiceCallback cb) {
        if (activeSheet != null) {
            activeSheet.dismiss();
            activeSheet = null;
        }
        PreferencesContract.PreferencesSnapshot snap = store.snapshot();
        JulangTokens tokens = JulangThemeResolver.resolve(requireContext(), snap);
        AccessibilityEffectApplier.AppliedProfile profile =
                AccessibilityEffectApplier.compute(snap, SystemAccessibilitySnapshot.capture(requireContext()));
        float d = getResources().getDisplayMetrics().density;

        LinearLayout sheetRoot = new LinearLayout(requireContext());
        sheetRoot.setOrientation(LinearLayout.VERTICAL);
        sheetRoot.setPadding(Math.round(20 * d), Math.round(10 * d), Math.round(20 * d), Math.round(22 * d));
        GradientDrawable sheetBg = new GradientDrawable();
        sheetBg.setShape(GradientDrawable.RECTANGLE);
        float topR = 24f * d;
        sheetBg.setCornerRadii(new float[]{topR, topR, topR, topR, 0f, 0f, 0f, 0f});
        sheetBg.setColor(tokens.surface);
        sheetBg.setStroke(Math.round(Math.max(1f, tokens.outlineStrokeDp) * d), tokens.outline);
        sheetRoot.setBackground(sheetBg);

        // Drag handle pill
        View handle = new View(requireContext());
        GradientDrawable handleBg = new GradientDrawable();
        handleBg.setCornerRadius(3f * d);
        handleBg.setColor(tokens.outline);
        handle.setBackground(handleBg);
        LinearLayout.LayoutParams hLp = new LinearLayout.LayoutParams(Math.round(40 * d), Math.round(4 * d));
        hLp.gravity = Gravity.CENTER_HORIZONTAL;
        hLp.bottomMargin = Math.round(12 * d);
        sheetRoot.addView(handle, hLp);

        // Header
        LinearLayout headerRow = new LinearLayout(requireContext());
        headerRow.setOrientation(LinearLayout.HORIZONTAL);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView titleTv = new TextView(requireContext());
        titleTv.setText(title);
        titleTv.setTextColor(tokens.ink);
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f * profile.fontScaleMultiplier);
        Typeface qBold = ResourcesCompat.getFont(requireContext(), R.font.quicksand_bold);
        titleTv.setTypeface(qBold != null ? qBold : Typeface.create("sans-serif-medium", Typeface.BOLD));
        ViewCompat.setAccessibilityHeading(titleTv, true);
        headerRow.addView(titleTv, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        ImageButton closeBtn = new ImageButton(requireContext());
        closeBtn.setImageResource(R.drawable.rw_design_ic_close);
        closeBtn.setColorFilter(tokens.inkMuted);
        closeBtn.setBackgroundResource(android.R.color.transparent);
        closeBtn.setContentDescription(getString(R.string.rw_design_close));
        headerRow.addView(closeBtn, new LinearLayout.LayoutParams(Math.round(48 * d), Math.round(48 * d)));
        sheetRoot.addView(headerRow);

        ScrollView scroll = new ScrollView(requireContext());
        LinearLayout optionList = new LinearLayout(requireContext());
        optionList.setOrientation(LinearLayout.VERTICAL);
        optionList.setPadding(0, Math.round(8 * d), 0, 0);
        scroll.addView(optionList);
        sheetRoot.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        BottomSheetDialog dialog = new BottomSheetDialog(requireContext());
        activeSheet = dialog;
        dialog.setOnDismissListener(x -> {
            if (activeSheet == dialog) activeSheet = null;
        });
        closeBtn.setOnClickListener(v -> dialog.dismiss());

        for (int i = 0; i < options.length; i++) {
            final int idx = i;
            ChoiceOption opt = options[i];
            LinearLayout card = new LinearLayout(requireContext());
            card.setOrientation(LinearLayout.HORIZONTAL);
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setMinimumHeight(Math.round(profile.minTouchTargetDp * d));
            card.setPadding(Math.round(14 * d), Math.round(12 * d), Math.round(14 * d), Math.round(12 * d));

            GradientDrawable cBg = new GradientDrawable();
            cBg.setCornerRadius(16f * d);
            cBg.setColor(opt.selected ? tokens.primaryContainer : tokens.surfaceElevated);
            cBg.setStroke(Math.round((opt.selected ? 2f : Math.max(1f, tokens.outlineStrokeDp)) * d),
                    opt.selected ? tokens.primary : tokens.outline);
            card.setBackground(cBg);

            if (opt.codeBadge != null) {
                TextView badge = new TextView(requireContext());
                badge.setText(opt.codeBadge);
                badge.setGravity(Gravity.CENTER);
                badge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f * profile.fontScaleMultiplier);
                badge.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                badge.setTextColor(opt.selected ? tokens.onPrimary : tokens.primary);
                GradientDrawable bBg = new GradientDrawable();
                bBg.setCornerRadius(10f * d);
                bBg.setColor(opt.selected ? tokens.primary : tokens.primaryContainer);
                badge.setBackground(bBg);
                LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(Math.round(42 * d), Math.round(32 * d));
                bLp.setMarginEnd(Math.round(12 * d));
                card.addView(badge, bLp);
            } else if (opt.iconRes != 0) {
                ImageView iv = new ImageView(requireContext());
                iv.setImageResource(opt.iconRes);
                iv.setColorFilter(opt.selected ? tokens.primary : tokens.inkMuted);
                LinearLayout.LayoutParams iLp = new LinearLayout.LayoutParams(Math.round(24 * d), Math.round(24 * d));
                iLp.setMarginEnd(Math.round(12 * d));
                card.addView(iv, iLp);
            }

            LinearLayout col = new LinearLayout(requireContext());
            col.setOrientation(LinearLayout.VERTICAL);
            TextView optTitle = new TextView(requireContext());
            optTitle.setText(opt.title);
            optTitle.setTextColor(tokens.ink);
            optTitle.setTypeface(Typeface.create("sans-serif-medium", opt.selected ? Typeface.BOLD : Typeface.NORMAL));
            optTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f * profile.fontScaleMultiplier);
            col.addView(optTitle);

            if (opt.subtitle != null && !opt.subtitle.isEmpty()) {
                TextView optSub = new TextView(requireContext());
                optSub.setText(opt.subtitle);
                optSub.setTextColor(tokens.inkMuted);
                optSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f * profile.fontScaleMultiplier);
                col.addView(optSub);
            }
            card.addView(col, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            ImageView checkIv = new ImageView(requireContext());
            checkIv.setImageResource(R.drawable.rw_design_ic_check_circle);
            checkIv.setColorFilter(tokens.primary);
            checkIv.setVisibility(opt.selected ? View.VISIBLE : View.INVISIBLE);
            card.addView(checkIv, new LinearLayout.LayoutParams(Math.round(22 * d), Math.round(22 * d)));

            card.setClickable(true);
            card.setFocusable(true);
            card.setOnClickListener(v -> {
                dialog.dismiss();
                cb.onSelected(idx);
            });

            LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            cardLp.bottomMargin = Math.round(10 * d);
            optionList.addView(card, cardLp);
        }

        dialog.setContentView(sheetRoot);
        View sheetContainer = dialog.findViewById(com.google.android.material.R.id.design_bottom_sheet);
        if (sheetContainer != null) {
            sheetContainer.setBackgroundColor(android.graphics.Color.TRANSPARENT);
        }
        dialog.show();
    }

    private static String lText(String lang, String id, String en, String ms, String es, String fr, String nl) {
        String l = lang == null ? "id" : lang.toLowerCase(Locale.ROOT);
        if (l.startsWith("en")) return en;
        if (l.startsWith("ms")) return ms;
        if (l.startsWith("es")) return es;
        if (l.startsWith("fr")) return fr;
        if (l.startsWith("nl")) return nl;
        return id;
    }

    private String resolveActiveLanguageTag() {
        LocaleListCompat appLocales = AppCompatDelegate.getApplicationLocales();
        if (!appLocales.isEmpty() && appLocales.get(0) != null) {
            return appLocales.get(0).getLanguage();
        }
        return requireContext().getSharedPreferences("rw_shell_prefs", android.content.Context.MODE_PRIVATE)
                .getString("app_language_tag", "id");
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
