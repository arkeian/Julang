package com.example.julang.rework.settings;

import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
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
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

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
    }

    private JulangPreferencesStore store;
    private final SettingsAdapterRegistry adapters = new SettingsAdapterRegistry();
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
                AccessibilityEffectApplier.compute(snap, systemAnimatorScale());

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
        if (store != null) {
            store.removeObserver(this);
        }
        super.onDestroyView();
    }

    @Override
    public void onPreferencesChanged(PreferencesContract.PreferencesSnapshot snapshot) {
        if (isAdded()) {
            AccessibilityEffectApplier.applyAppThemeMode(snapshot);
            render(snapshot);
        }
    }

    private void render(PreferencesContract.PreferencesSnapshot snapshot) {
        if (!isAdded()) {
            return;
        }
        JulangTokens tokens = JulangThemeResolver.resolve(requireContext(), snapshot);
        AccessibilityEffectApplier.AppliedProfile profile =
                AccessibilityEffectApplier.compute(snapshot, systemAnimatorScale());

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
        List<SettingsCatalog.Item> items = SettingsCatalog.build(snapshot, adapters, permSummary, notifPrefs);
        List<SettingsSearchFilter.Row> rows = SettingsSearchFilter.filterToRows(items, currentQuery);

        adapter.submit(rows, tokens, profile);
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
        switch (item.id) {
            case "theme_mode":
                showChoiceDialog(item.title, new String[]{"Ikuti Sistem", "Terang", "Gelap"}, idx -> {
                    PreferencesContract.ThemeMode[] vals = {
                            PreferencesContract.ThemeMode.SYSTEM,
                            PreferencesContract.ThemeMode.LIGHT,
                            PreferencesContract.ThemeMode.DARK
                    };
                    store.setThemeMode(vals[idx]);
                });
                break;
            case "text_scale":
                showChoiceDialog(item.title, new String[]{"100% (Bawaan)", "125%", "150%", "175%", "200%"}, idx -> {
                    int[] pcts = {100, 125, 150, 175, 200};
                    store.setTextScalePercent(pcts[idx], idx != 0);
                });
                break;
            case "handedness":
                showChoiceDialog(item.title, new String[]{"Tangan Kanan", "Tangan Kiri"}, idx ->
                        store.setHandedness(idx == 1
                                ? PreferencesContract.Handedness.LEFT
                                : PreferencesContract.Handedness.RIGHT));
                break;
            case "density":
                showChoiceDialog(item.title, new String[]{"Nyaman", "Ringkas (tetap >= 48 dp)"}, idx ->
                        store.setDensity(idx == 1
                                ? PreferencesContract.Density.COMPACT
                                : PreferencesContract.Density.COMFORTABLE));
                break;
            case "route_audio":
                showChoiceDialog(item.title, new String[]{"Bisukan", "Peringatan Penting", "Panduan Lengkap"}, idx -> {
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

    private void showChoiceDialog(String title, String[] options, ChoiceCallback cb) {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(title)
                .setItems(options, (d, which) -> cb.onSelected(which))
                .setNegativeButton(R.string.rw_settings_cancel, null)
                .show();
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
