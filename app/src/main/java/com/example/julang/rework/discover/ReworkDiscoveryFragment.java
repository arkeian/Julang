package com.example.julang.rework.discover;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.core.graphics.Insets;
import androidx.core.graphics.drawable.DrawableCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.widget.NestedScrollView;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.julang.JulangApplication;
import com.example.julang.R;
import com.example.julang.data.CulturePlace;
import com.example.julang.rework.core.contracts.ContractIds;
import com.example.julang.rework.core.contracts.MascotEvent;
import com.example.julang.rework.core.contracts.PlaceRef;
import com.example.julang.rework.design.JulangFilterChip;
import com.example.julang.rework.design.JulangShimmerView;
import com.example.julang.rework.design.JulangTactileButton;
import com.example.julang.rework.mascot.JulangMascotView;
import com.example.julang.rework.places.AndroidPlaceDirectory;
import com.example.julang.rework.places.AndroidSavedPlacesStore;
import com.example.julang.rework.places.CanonicalPlaceRepository;
import com.example.julang.rework.places.SavedPlacesStore;
import com.example.julang.rework.reviews.AndroidReviewsView;
import com.example.julang.rework.sensors.JulangVoiceSearchHelper;
import com.example.julang.rework.settings.JulangPreferencesStore;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Consumer Discover directory with account-isolated saved places, detail view, and reviews. */
public final class ReworkDiscoveryFragment extends Fragment implements DiscoverPlaceAdapter.Listener {
    private ExecutorService io;
    private AndroidDiscoveryUi ui;
    private CanonicalPlaceRepository directory;
    private DiscoverPlaceAdapter adapter;

    private NestedScrollView browseScroll, detailScroll;
    private LinearLayout detailHost, modesRow, categoryRow, savedPanel, emptyCard, missingSavedContainer, detailSavePanel, skeletonContainer;
    private JulangMascotView emptyMascot;
    private TextView emptyBody, resultHeading;
    private RecyclerView recyclerView;
    private ImageButton searchMicBtn, detailBookmarkBtn;
    private EditText searchInput;

    private String query = "", category = "", selected, savedAccount, saveFeedback;
    private AndroidReviewsView reviews;
    private Bundle restored;
    private int generation, savesEpoch;
    private boolean initialized, rendered, savedOnly, savesBusy;
    private SavedPlacesStore.Session savedSession;
    private SavedPlacesStore.Selection saved;
    private Runnable unsubscribeSaves;
    private AlertDialog clearDialog, sourceDialog;
    private JulangVoiceSearchHelper voiceHelper;

    public static ReworkDiscoveryFragment place(String id) {
        ReworkDiscoveryFragment f = new ReworkDiscoveryFragment();
        Bundle b = new Bundle();
        b.putString("place", ContractIds.requireValidId("place", id));
        f.setArguments(b);
        return f;
    }

    @Override
    public void onCreate(@androidx.annotation.Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        voiceHelper = new JulangVoiceSearchHelper(this);
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup parent, Bundle state) {
        rendered = false;
        if (state != null) restored = state;
        if (restored != null) {
            query = restored.getString("query", query);
            category = restored.getString("category", category);
            selected = restored.getString("place", selected);
            savedOnly = restored.getBoolean("savedOnly", false);
        } else if (!initialized && getArguments() != null) {
            selected = getArguments().getString("place");
        }
        initialized = true;

        Context appCtx = requireContext().getApplicationContext();
        JulangPreferencesStore store = appCtx instanceof JulangApplication
                ? ((JulangApplication) appCtx).getPreferencesStore()
                : JulangPreferencesStore.create(appCtx, "guest_local");
        ui = new AndroidDiscoveryUi(requireContext(), store.snapshot());
        View root = inflater.inflate(R.layout.rw_discover_fragment, parent, false);
        root.setBackgroundColor(ui.tokens.canvas);

        browseScroll = root.findViewById(R.id.rw_discover_browse_scroll);
        detailScroll = root.findViewById(R.id.rw_discover_detail_scroll);
        detailHost = root.findViewById(R.id.rw_discover_detail_host);
        modesRow = root.findViewById(R.id.rw_discover_modes_row);
        categoryRow = root.findViewById(R.id.rw_discover_category_row);
        savedPanel = root.findViewById(R.id.rw_discover_saved_panel);
        emptyCard = root.findViewById(R.id.rw_discover_empty_card);
        emptyMascot = root.findViewById(R.id.rw_discover_empty_mascot);
        emptyBody = root.findViewById(R.id.rw_discover_empty_body);
        resultHeading = root.findViewById(R.id.rw_discover_result_heading);
        recyclerView = root.findViewById(R.id.rw_discover_recycler);
        missingSavedContainer = root.findViewById(R.id.rw_discover_missing_saved_container);
        skeletonContainer = root.findViewById(R.id.rw_discover_skeleton);
        searchMicBtn = root.findViewById(R.id.rw_discover_search_mic_btn);
        searchInput = root.findViewById(R.id.rw_discover_search_input);

        applyInsets(root.findViewById(R.id.rw_discover_browse_body));
        applyInsets(detailHost);
        bindStaticChrome(root);
        recyclerView.setLayoutManager(new LinearLayoutManager(requireContext()));

        resultHeading.setText(ui.s(R.string.rw_discover_loading));
        io = Executors.newSingleThreadExecutor();
        final int g = ++generation;
        io.execute(() -> {
            try {
                CanonicalPlaceRepository r = AndroidPlaceDirectory.load(appCtx);
                root.post(() -> {
                    if (g == generation && getView() != null) {
                        directory = r;
                        adapter = new DiscoverPlaceAdapter(ui, directory, this);
                        recyclerView.setAdapter(adapter);
                        render();
                    }
                });
            } catch (IOException | IllegalArgumentException e) {
                root.post(() -> {
                    if (g == generation && getView() != null) {
                        if (skeletonContainer != null) skeletonContainer.setVisibility(View.GONE);
                        resultHeading.setText(ui.s(R.string.rw_discover_catalog_error));
                    }
                });
            }
        });
        return root;
    }

    private void applyInsets(View target) {
        ViewCompat.setOnApplyWindowInsetsListener(target, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.ime());
            v.setPadding(ui.dp(20), ui.dp(12) + bars.top, ui.dp(20), ui.dp(28) + bars.bottom);
            return insets;
        });
    }

    private void bindStaticChrome(View root) {
        ((TextView) root.findViewById(R.id.rw_discover_title)).setTextColor(ui.tokens.ink);
        ((TextView) root.findViewById(R.id.rw_discover_subtitle)).setTextColor(ui.tokens.inkMuted);
        resultHeading.setTextColor(ui.tokens.ink);
        emptyCard.setBackground(ui.tactileCardBg());
        emptyBody.setTextColor(ui.tokens.inkMuted);
        ImageView searchIc = root.findViewById(R.id.rw_discover_search_icon);
        if (searchIc.getDrawable() != null) {
            DrawableCompat.setTint(DrawableCompat.wrap(searchIc.getDrawable().mutate()), ui.tokens.inkMuted);
        }
        if (searchMicBtn != null) {
            searchMicBtn.setColorFilter(ui.tokens.primary);
            searchMicBtn.setOnClickListener(v -> {
                if (voiceHelper != null) {
                    voiceHelper.startVoiceInput(text -> {
                        if (searchInput != null) {
                            searchInput.setText(text);
                            searchInput.setSelection(text.length());
                        }
                    });
                }
            });
        }
        if (skeletonContainer != null) applyShimmerTokens(skeletonContainer);

        root.findViewById(R.id.rw_discover_hero_card).setBackground(ui.tactileCardBg());
        root.findViewById(R.id.rw_discover_hero_art).setClipToOutline(true);
        LinearLayout heroCta = root.findViewById(R.id.rw_discover_hero_cta);
        GradientDrawable ctaBg = new GradientDrawable();
        ctaBg.setColor(ui.tokens.primary);
        ctaBg.setCornerRadius(ui.dp(24));
        ctaBg.setStroke(ui.dp(1), ui.tokens.primaryLip);
        heroCta.setBackground(ctaBg);
        ImageView camIv = root.findViewById(R.id.rw_discover_hero_cta_icon);
        if (camIv.getDrawable() != null) {
            DrawableCompat.setTint(DrawableCompat.wrap(camIv.getDrawable().mutate()), ui.tokens.onPrimary);
        }
        ((TextView) root.findViewById(R.id.rw_discover_hero_cta_text)).setTextColor(ui.tokens.onPrimary);
        ui.applyTactilePress(heroCta);
        heroCta.setOnClickListener(v -> recognize());

        GradientDrawable searchBg = ui.surface(ui.tokens.surface);
        searchBg.setCornerRadius(ui.dp(24));
        root.findViewById(R.id.rw_discover_search_container).setBackground(searchBg);
        searchInput.setText(query);
        searchInput.setTextColor(ui.tokens.ink);
        searchInput.setHintTextColor(ui.tokens.inkMuted);
        searchInput.setOnFocusChangeListener((v, hasFocus) ->
                searchBg.setStroke(ui.dp(hasFocus ? 2 : ui.tokens.outlineStrokeDp), hasFocus ? ui.tokens.focusRing : ui.tokens.outline));
        searchInput.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int c, int n) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) { query = s.toString(); renderList(); }
            public void afterTextChanged(Editable e) {}
        });
    }

    private void applyShimmerTokens(ViewGroup parent) {
        for (int i = 0; i < parent.getChildCount(); i++) {
            View child = parent.getChildAt(i);
            if (child instanceof JulangShimmerView) {
                ((JulangShimmerView) child).applyTokens(ui.tokens);
                ((JulangShimmerView) child).setReducedMotion(ui.profile.reducedMotionEffective);
            } else if (child instanceof ViewGroup) {
                applyShimmerTokens((ViewGroup) child);
            }
        }
    }

    @Override
    public void onViewCreated(@NonNull View view, Bundle state) {
        DiscoveryHost h = host();
        final int g = generation;
        if (h != null) {
            unsubscribeSaves = h.subscribeSavedPlacesAccount(() -> view.post(() -> {
                if (generation == g && getView() != null) bindSavedAccount();
            }));
        }
        bindSavedAccount();
        requireActivity().getOnBackPressedDispatcher().addCallback(getViewLifecycleOwner(), new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (selected != null) {
                    selected = null;
                    render();
                } else {
                    setEnabled(false);
                    requireActivity().getOnBackPressedDispatcher().onBackPressed();
                    setEnabled(true);
                }
            }
        });
    }

    private DiscoveryHost host() {
        return requireActivity() instanceof DiscoveryHost ? (DiscoveryHost) requireActivity() : null;
    }

    private void render() {
        if (directory == null) return;
        rendered = true;
        int restoreScroll = restored == null ? 0 : restored.getInt("scroll", 0);
        if (reviews != null) {
            reviews.close();
            reviews = null;
        }
        if (selected != null) {
            browseScroll.setVisibility(View.GONE);
            detailScroll.setVisibility(View.VISIBLE);
            detail();
            detailScroll.post(() -> { if (detailScroll != null) detailScroll.scrollTo(0, restoreScroll); });
            return;
        }
        detailScroll.setVisibility(View.GONE);
        browseScroll.setVisibility(View.VISIBLE);
        detailSavePanel = null;
        detailBookmarkBtn = null;
        renderModeTabs();
        renderCategoryChips();
        updateSavedPanel();
        renderList();
        if (restored != null) {
            restored = null;
            browseScroll.post(() -> { if (browseScroll != null) browseScroll.scrollTo(0, restoreScroll); });
        }
    }

    private void renderModeTabs() {
        modesRow.removeAllViews();
        boolean stacked = getResources().getConfiguration().fontScale * ui.profile.fontScaleMultiplier >= 1.5f;
        modesRow.setOrientation(stacked ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        for (boolean only : new boolean[]{false, true}) {
            String tabLabel = ui.s(only ? R.string.rw_discover_saved_tab : R.string.rw_discover_browse_tab);
            TextView tab = ui.chip(tabLabel, tabLabel, savedOnly == only, () -> { savedOnly = only; render(); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(stacked ? -1 : 0, -2, stacked ? 0f : 1f);
            lp.setMargins(0, 0, (!only && !stacked) ? ui.dp(8) : 0, stacked ? ui.dp(6) : 0);
            modesRow.addView(tab, lp);
        }
    }

    private void renderCategoryChips() {
        categoryRow.removeAllViews();
        Set<String> labels = new LinkedHashSet<>(Arrays.asList("", "Candi", "Museum", "Kuliner", "Belanja", "Taman", "Acara"));
        for (PlaceRef p : directory.listAll()) labels.add(p.getCategory());
        for (String label : labels) {
            String display = localizeCategory(label);
            boolean active = label.equals(category);
            JulangFilterChip chip = new JulangFilterChip(requireContext());
            chip.setText(display);
            chip.setChipSelected(active);
            chip.applyTokens(ui.tokens, ui.profile.fontScaleMultiplier);
            chip.setContentDescription(active ? ui.s(R.string.rw_discover_filter_selected, display) : display);
            chip.setOnClickListener(v -> { category = label; render(); });
            categoryRow.addView(chip);
        }
    }

    private void renderList() {
        if (directory == null || adapter == null || selected != null) return;
        if (skeletonContainer != null) skeletonContainer.setVisibility(View.GONE);
        List<PlaceRef> rows = new ArrayList<>(directory.search(query, category));
        if (savedOnly) rows.removeIf(p -> !savesCurrent() || saved == null || !saved.ids.contains(p.getPlaceId()));

        resultHeading.setText(rows.isEmpty()
                ? ui.s(savedOnly ? R.string.rw_discover_saved_empty : R.string.rw_discover_empty)
                : getResources().getQuantityString(R.plurals.rw_discover_result_count, rows.size(), rows.size()));
        emptyCard.setVisibility(rows.isEmpty() ? View.VISIBLE : View.GONE);
        if (rows.isEmpty()) {
            emptyBody.setText(ui.s(savedOnly ? R.string.rw_discover_saved_empty_body : R.string.rw_discover_empty_body));
            emptyMascot.dispatchMascotEvent(new MascotEvent(
                    MascotEvent.Type.REASSURE, 15, MascotEvent.InterruptPolicy.DROP_IF_BUSY,
                    ui.profile.reducedMotionEffective, null));
        }
        adapter.submitData(rows, savesCurrent() && saved != null ? saved.ids : Collections.emptySet(), canSaveNow());

        missingSavedContainer.removeAllViews();
        if (savedOnly && savesCurrent() && saved != null) {
            for (String id : saved.missing(directory)) {
                LinearLayout missing = ui.column();
                missing.setBackground(ui.tactileCardBg());
                missing.setPadding(ui.dp(16), ui.dp(14), ui.dp(16), ui.dp(14));
                LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(-1, -2);
                mlp.topMargin = ui.dp(10);
                missing.addView(ui.text(ui.s(R.string.rw_discover_saved_missing, id), 15, true));
                missing.addView(ui.text(ui.s(R.string.rw_discover_saved_missing_body), 14, false));
                JulangTactileButton remove = ui.button(ui.s(R.string.rw_discover_saved_remove_missing, id), false, () -> changeSave(id, false));
                remove.setEnabled(!savesBusy);
                missing.addView(remove);
                missingSavedContainer.addView(missing, mlp);
            }
        }
    }

    private void detail() {
        if (reviews != null) {
            reviews.close();
            reviews = null;
        }
        detailHost.removeAllViews();
        View detailView = LayoutInflater.from(requireContext()).inflate(R.layout.rw_discover_detail_view, detailHost, false);
        detailHost.addView(detailView);

        PlaceRef p = directory.findById(selected);
        LinearLayout topBar = detailView.findViewById(R.id.rw_discover_detail_topbar);
        topBar.addView(ui.iconBtn(R.drawable.rw_design_ic_arrow_back, ui.tokens.ink, ui.s(R.string.rw_discover_back), () -> {
            selected = null;
            render();
        }), new LinearLayout.LayoutParams(ui.dp(48), ui.dp(48)));
        topBar.addView(new View(requireContext()), new LinearLayout.LayoutParams(0, 1, 1f));
        detailBookmarkBtn = null;
        if (p != null) {
            detailBookmarkBtn = ui.iconBtn(R.drawable.rw_design_ic_bookmark_outline, ui.tokens.inkMuted, "", () -> {});
            topBar.addView(detailBookmarkBtn, new LinearLayout.LayoutParams(ui.dp(48), ui.dp(48)));
            syncDetailBookmark(p);
        }

        LinearLayout hero = detailView.findViewById(R.id.rw_discover_detail_hero);
        hero.setBackground(ui.tactileCardBg());
        if (p == null) {
            hero.findViewById(R.id.rw_discover_detail_thumb).setVisibility(View.GONE);
            hero.findViewById(R.id.rw_discover_detail_badge).setVisibility(View.GONE);
            ((TextView) hero.findViewById(R.id.rw_discover_detail_title)).setText(ui.s(R.string.rw_discover_place_missing));
            ((TextView) hero.findViewById(R.id.rw_discover_detail_story)).setText(ui.s(R.string.rw_discover_place_missing_body));
            detailView.findViewById(R.id.rw_discover_detail_recognize_btn).setVisibility(View.GONE);
            return;
        }

        ImageView thumb = detailView.findViewById(R.id.rw_discover_detail_thumb);
        thumb.setClipToOutline(true);
        thumb.setImageResource(DiscoverPlaceAdapter.photoResForPlace(requireContext(), p));

        TextView badge = detailView.findViewById(R.id.rw_discover_detail_badge);
        badge.setBackground(null);
        badge.setPadding(0, 0, 0, 0);
        badge.setTextColor(ui.tokens.primary);
        badge.setText(localizeCategory(p.getCategory()));

        TextView regionTv = detailView.findViewById(R.id.rw_discover_detail_region);
        regionTv.setTextColor(ui.tokens.inkMuted);
        regionTv.setText(p.getRegion() == null ? ui.s(R.string.rw_discover_region_unknown) : p.getRegion());

        TextView titleTv = detailView.findViewById(R.id.rw_discover_detail_title);
        titleTv.setTextColor(ui.tokens.ink);
        titleTv.setText(p.getDisplayName());

        CanonicalPlaceRepository.Detail d = directory.detail(selected);
        TextView storyTv = detailView.findViewById(R.id.rw_discover_detail_story);
        storyTv.setTextColor(ui.tokens.inkMuted);
        storyTv.setText(d == null || d.description == null ? ui.s(R.string.rw_discover_story_missing) : d.description);

        CulturePlace legacyPlace = DiscoverPlaceAdapter.legacyPlace(requireContext(), p.getPlaceId());
        if (legacyPlace != null) {
            String visitor = "\n\n" + ui.s(R.string.rw_place_address) + ": " + legacyPlace.address
                    + "\n" + ui.s(R.string.rw_place_coordinates) + ": " + legacyPlace.lat + ", " + legacyPlace.lng
                    + "\n" + legacyPlace.coordinateScope + " · " + legacyPlace.timezone
                    + "\n\n" + ui.s(R.string.rw_place_visit) + "\n" + legacyPlace.visitorNotes
                    + "\n" + ui.s(R.string.rw_place_hours) + ": " + legacyPlace.openingHours
                    + "\n" + ui.s(R.string.rw_place_admission) + ": " + legacyPlace.admission
                    + "\n" + ui.s(R.string.rw_place_accessibility) + ": " + legacyPlace.accessibility
                    + "\n" + ui.s(R.string.rw_place_contact) + ": " + legacyPlace.contact;
            storyTv.append(visitor);
        }
        String sourceMsg = legacyPlace == null ? ui.s(R.string.rw_discover_source_unknown)
                : ui.s(R.string.rw_place_sources_checked, legacyPlace.sourceCheckedAt)
                    + "\n" + String.join("\n", legacyPlace.sourceUrls)
                    + "\n\n" + legacyPlace.photoCredit + "\n" + legacyPlace.photoRights;
        ((LinearLayout) detailView.findViewById(R.id.rw_discover_detail_source_slot)).addView(
                ui.iconBtn(R.drawable.rw_design_ic_info_help, ui.tokens.inkMuted, ui.s(R.string.rw_discover_info_source_btn), () -> {
                    if (sourceDialog != null) sourceDialog.dismiss();
                    sourceDialog = new AlertDialog.Builder(requireContext())
                            .setTitle(ui.s(R.string.rw_discover_info_source_title))
                            .setMessage(sourceMsg)
                            .setPositiveButton(android.R.string.ok, null)
                            .show();
                    TextView message = sourceDialog.findViewById(android.R.id.message);
                    if (message != null) {
                        android.text.util.Linkify.addLinks(message, android.text.util.Linkify.WEB_URLS);
                        message.setMovementMethod(android.text.method.LinkMovementMethod.getInstance());
                    }
                }), new LinearLayout.LayoutParams(ui.dp(48), ui.dp(48)));

        detailSavePanel = detailView.findViewById(R.id.rw_discover_detail_save_feedback);
        updateDetailSave();

        JulangTactileButton recognizeBtn = detailView.findViewById(R.id.rw_discover_detail_recognize_btn);
        recognizeBtn.setText(ui.s(R.string.rw_discover_recognize_context));
        recognizeBtn.setButtonStyle(JulangTactileButton.Style.PRIMARY);
        recognizeBtn.applyTokens(ui.tokens, ui.profile.reducedMotionEffective, ui.profile.hapticsAllowed,
                ui.profile.soundAllowed, ui.profile.minTouchTargetDp >= 56, ui.profile.fontScaleMultiplier);
        recognizeBtn.setOnClickListener(v -> recognize());

        bindDetailActions(detailView.findViewById(R.id.rw_discover_detail_actions_grid), p);

        DiscoveryHost h = host();
        reviews = new AndroidReviewsView(requireContext(), ui, h == null ? null : h.placesClient(), p.getPlaceId(),
                restored == null ? null : restored.getBundle("reviews"));
        ((FrameLayout) detailView.findViewById(R.id.rw_discover_reviews_container)).addView(reviews);
        restored = null;
    }

    private void syncDetailBookmark(PlaceRef p) {
        if (detailBookmarkBtn == null || p == null) return;
        boolean isSaved = savesCurrent() && saved != null && saved.ids.contains(p.getPlaceId());
        detailBookmarkBtn.setImageResource(isSaved ? R.drawable.rw_design_ic_bookmark_filled : R.drawable.rw_design_ic_bookmark_outline);
        detailBookmarkBtn.setColorFilter(isSaved ? ui.tokens.primary : ui.tokens.inkMuted);
        detailBookmarkBtn.setContentDescription(ui.s(isSaved ? R.string.rw_discover_saved_remove_named : R.string.rw_discover_saved_add_named, p.getDisplayName()));
        detailBookmarkBtn.setSelected(isSaved);
        detailBookmarkBtn.setEnabled(canSaveNow());
        detailBookmarkBtn.setOnClickListener(v -> changeSave(p.getPlaceId(), !isSaved));
    }

    private void bindDetailActions(LinearLayout actionsGrid, PlaceRef p) {
        DiscoveryHost h = host();
        int[] labels = {R.string.rw_discover_action_map, R.string.rw_discover_action_route, R.string.rw_discover_action_weather,
                R.string.rw_discover_action_discussion, R.string.rw_discover_action_ai, R.string.rw_discover_action_landmark};
        int[] icons = {R.drawable.rw_design_ic_nav_map_outline, R.drawable.rw_design_ic_route, R.drawable.rw_design_ic_weather,
                R.drawable.rw_design_ic_nav_community_outline, R.drawable.rw_design_ic_nav_ai_outline, R.drawable.rw_design_ic_layers};
        DiscoveryHost.Action[] actions = DiscoveryHost.Action.values();
        for (int i = 0; i < actions.length; i += 2) {
            LinearLayout gridRow = ui.row();
            LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(-1, -2);
            rLp.topMargin = ui.dp(8);
            for (int c = 0; c < 2 && i + c < actions.length; c++) {
                int idx = i + c;
                DiscoveryHost.Action a = actions[idx];
                boolean needsCoords = a == DiscoveryHost.Action.MAP || a == DiscoveryHost.Action.ROUTE || a == DiscoveryHost.Action.WEATHER;
                boolean available = h != null && h.supports(a, p) && (!needsCoords || p.hasCoordinates());
                String label = ui.s(labels[idx]);
                LinearLayout tile = buildActionTile(icons[idx], available ? label : ui.s(R.string.rw_discover_unavailable_action, label),
                        available, () -> { if (h != null) h.open(a, p); });
                LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(0, -2, 1f);
                if (c == 0) tLp.setMarginEnd(ui.dp(8));
                gridRow.addView(tile, tLp);
            }
            actionsGrid.addView(gridRow, rLp);
        }
    }

    private LinearLayout buildActionTile(@DrawableRes int iconRes, String label, boolean enabled, Runnable onClick) {
        LinearLayout tile = ui.row();
        tile.setBackground(enabled ? ui.tactileCardBg() : ui.surface(ui.tokens.surfaceElevated));
        tile.setPadding(ui.dp(12), ui.dp(12), ui.dp(12), ui.dp(12));
        tile.setMinimumHeight(ui.dp(52));
        tile.setEnabled(enabled);
        tile.setClickable(enabled);
        tile.setFocusable(true);
        tile.setAlpha(enabled ? 1f : 0.55f);
        if (enabled) {
            tile.setOnClickListener(v -> onClick.run());
            ui.applyTactilePress(tile);
        }
        ImageView iv = ui.icon(iconRes, enabled ? ui.tokens.primary : ui.tokens.inkMuted, 20);
        LinearLayout.LayoutParams icLp = new LinearLayout.LayoutParams(ui.dp(20), ui.dp(20));
        icLp.setMarginEnd(ui.dp(8));
        tile.addView(iv, icLp);
        TextView tv = ui.text(label, 14, true);
        tv.setPadding(0, 0, 0, 0);
        tv.setTextColor(enabled ? ui.tokens.ink : ui.tokens.inkMuted);
        tile.addView(tv, new LinearLayout.LayoutParams(0, -2, 1f));
        return tile;
    }

    @Override public void onPlaceSelected(PlaceRef place) { selected = place.getPlaceId(); render(); }
    @Override public void onToggleSaved(PlaceRef place, boolean desiredSaved) { changeSave(place.getPlaceId(), desiredSaved); }

    @Override
    public String localizeCategory(String categoryVal) {
        if (categoryVal == null) return "";
        switch (categoryVal) {
            case "": return ui.s(R.string.rw_discover_category_all);
            case "Candi": return ui.s(R.string.rw_discover_category_temple);
            case "Museum": return ui.s(R.string.rw_discover_category_museum);
            case "Kuliner": return ui.s(R.string.rw_discover_category_food);
            case "Belanja": return ui.s(R.string.rw_discover_category_shopping);
            case "Taman": return ui.s(R.string.rw_discover_category_park);
            case "Acara": return ui.s(R.string.rw_discover_category_event);
            default: return categoryVal;
        }
    }

    private String currentSavedAccount() {
        DiscoveryHost h = host();
        return ContractIds.requireValidId("account", h == null ? "guest_local" : h.savedPlacesAccountId());
    }

    private boolean savesCurrent() { return Objects.equals(savedAccount, currentSavedAccount()); }
    private boolean canSaveNow() { return !savesBusy && savesCurrent() && saved != null && saved.status == SavedPlacesStore.Status.READY; }

    @Override
    public void onResume() {
        super.onResume();
        if (io != null && !Objects.equals(savedAccount, currentSavedAccount())) bindSavedAccount();
    }

    private void bindSavedAccount() {
        String account = currentSavedAccount();
        if (Objects.equals(account, savedAccount)) return;
        boolean switching = savedAccount != null;
        if (savedSession != null) savedSession.close();
        if (clearDialog != null) clearDialog.dismiss();
        savedSession = null;
        saved = null;
        savedAccount = account;
        saveFeedback = null;
        if (switching) {
            savedOnly = false;
            if (restored != null) restored.remove("reviews");
        }
        loadSaved();
        if (directory != null) {
            if (switching) render();
            else refreshSaves();
        }
    }

    private void loadSaved() {
        final int epoch = ++savesEpoch, g = generation;
        final String account = savedAccount;
        final View dispatcher = browseScroll;
        final Context app = requireContext().getApplicationContext();
        savesBusy = true;
        io.execute(() -> {
            SavedPlacesStore.Session session = null;
            try {
                session = AndroidSavedPlacesStore.create(app).open(account);
                SavedPlacesStore.Selection selection = session.load();
                final SavedPlacesStore.Session resultSession = session;
                dispatcher.post(() -> {
                    if (g != generation || epoch != savesEpoch || !account.equals(currentSavedAccount()) || getView() == null) {
                        resultSession.close();
                        return;
                    }
                    if (savedSession != null) savedSession.close();
                    savedSession = resultSession;
                    saved = selection;
                    savesBusy = false;
                    refreshSaves();
                });
            } catch (IOException e) {
                if (session != null) session.close();
                dispatcher.post(() -> {
                    if (g == generation && epoch == savesEpoch && getView() != null && account.equals(currentSavedAccount())) {
                        savesBusy = false;
                        saveFeedback = ui.s(R.string.rw_discover_saved_error);
                        refreshSaves();
                    }
                });
            }
        });
    }

    private void updateSavedPanel() {
        if (savedPanel == null) return;
        savedPanel.removeAllViews();
        if (!savedOnly && saveFeedback == null && saved != null && saved.status == SavedPlacesStore.Status.READY) return;
        String message = savesBusy ? ui.s(R.string.rw_discover_saved_busy) : saveFeedback;
        if (message == null && saved != null && saved.status != SavedPlacesStore.Status.READY) {
            message = ui.s(saved.status == SavedPlacesStore.Status.UNSUPPORTED_VERSION
                    ? R.string.rw_discover_saved_version : R.string.rw_discover_saved_corrupt);
        }
        if (message != null) {
            TextView status = ui.text(message, 14, false);
            status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            savedPanel.addView(status);
        }
        if (savedOnly) {
            savedPanel.addView(ui.text(ui.s("guest_local".equals(savedAccount)
                    ? R.string.rw_discover_saved_guest : R.string.rw_discover_saved_private), 13, false));
        }
        if (!savesBusy && saved == null) {
            savedPanel.addView(ui.button(ui.s(R.string.rw_discover_saved_retry), false, () -> {
                saveFeedback = null;
                loadSaved();
                refreshSaves();
            }));
        }
        if (!savesBusy && saved != null && ((savedOnly && !saved.ids.isEmpty()) || saved.status != SavedPlacesStore.Status.READY)) {
            savedPanel.addView(ui.button(ui.s(R.string.rw_discover_saved_clear), false, this::confirmClear));
        }
    }

    private void updateDetailSave() {
        if (detailSavePanel == null) return;
        detailSavePanel.removeAllViews();
        if (saveFeedback != null) {
            TextView feedback = ui.text(saveFeedback, 14, false);
            feedback.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            detailSavePanel.addView(feedback);
        }
        if (!savesBusy && (saved == null || saved.status != SavedPlacesStore.Status.READY)) {
            detailSavePanel.addView(ui.text(ui.s(R.string.rw_discover_saved_open_recovery), 14, false));
        }
    }

    private void refreshSaves() {
        updateSavedPanel();
        updateDetailSave();
        if (selected == null) renderList();
        else if (directory != null) syncDetailBookmark(directory.findById(selected));
    }

    private void changeSave(String id, boolean desired) {
        if (!savesCurrent()) { bindSavedAccount(); return; }
        if (savedSession == null || !canSaveNow()) return;
        performSaved(session -> session.set(id, desired, directory),
                desired ? R.string.rw_discover_saved_added : R.string.rw_discover_saved_removed);
    }

    private interface SavedOperation {
        SavedPlacesStore.Selection run(SavedPlacesStore.Session session) throws IOException;
    }

    private void performSaved(SavedOperation operation, int success) {
        if (!savesCurrent()) { bindSavedAccount(); return; }
        final SavedPlacesStore.Session session = savedSession;
        if (session == null || savesBusy) return;
        final String account = savedAccount;
        final int epoch = ++savesEpoch, g = generation;
        final View dispatcher = browseScroll;
        savesBusy = true;
        saveFeedback = null;
        refreshSaves();
        io.execute(() -> {
            SavedPlacesStore.Selection result = null;
            try { result = operation.run(session); } catch (IOException ignored) {}
            final SavedPlacesStore.Selection next = result;
            dispatcher.post(() -> {
                if (g != generation || epoch != savesEpoch || getView() == null || !account.equals(currentSavedAccount())) return;
                savesBusy = false;
                if (next != null) saved = next;
                saveFeedback = ui.s(next == null ? R.string.rw_discover_saved_error : success);
                refreshSaves();
            });
        });
    }

    private void confirmClear() {
        if (!savesCurrent() || savesBusy || savedSession == null) return;
        final String account = savedAccount;
        clearDialog = new AlertDialog.Builder(requireContext())
                .setTitle(ui.s(R.string.rw_discover_saved_clear_title))
                .setMessage(ui.s(R.string.rw_discover_saved_clear_body))
                .setNegativeButton(ui.s(R.string.rw_discover_cancel), null)
                .setPositiveButton(ui.s(R.string.rw_discover_saved_clear), (d, which) -> {
                    if (Objects.equals(account, currentSavedAccount()) && Objects.equals(account, savedAccount)) {
                        performSaved(SavedPlacesStore.Session::clear, R.string.rw_discover_saved_cleared);
                    }
                }).show();
    }

    private void recognize() {
        if (getId() == View.NO_ID || getId() == 0) {
            resultHeading.setText(ui.s(R.string.rw_discover_navigation_missing));
            return;
        }
        getParentFragmentManager().beginTransaction()
                .replace(getId(), ReworkRecognitionFragment.create(selected))
                .addToBackStack("rw_discover_recognition")
                .commit();
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle state) {
        super.onSaveInstanceState(state);
        state.putAll(snapshot());
    }

    private Bundle snapshot() {
        if (!rendered && restored != null) return new Bundle(restored);
        Bundle state = new Bundle();
        state.putString("query", query);
        state.putString("category", category);
        state.putString("place", selected);
        state.putBoolean("savedOnly", savedOnly);
        int scrollY = (selected != null && detailScroll != null)
                ? detailScroll.getScrollY() : (browseScroll == null ? 0 : browseScroll.getScrollY());
        state.putInt("scroll", scrollY);
        if (reviews != null) state.putBundle("reviews", reviews.saveDraft());
        return state;
    }

    @Override
    public void onDestroyView() {
        restored = snapshot();
        generation++;
        savesEpoch++;
        if (savedSession != null) savedSession.close();
        savedSession = null;
        saved = null;
        savedAccount = null;
        if (unsubscribeSaves != null) unsubscribeSaves.run();
        unsubscribeSaves = null;
        if (clearDialog != null) clearDialog.dismiss();
        clearDialog = null;
        if (sourceDialog != null) sourceDialog.dismiss();
        sourceDialog = null;
        savedPanel = null;
        detailSavePanel = null;
        detailBookmarkBtn = null;
        if (reviews != null) { reviews.close(); reviews = null; }
        if (io != null) io.shutdownNow();
        browseScroll = null;
        detailScroll = null;
        detailHost = null;
        recyclerView = null;
        if (voiceHelper != null) voiceHelper.release();
        super.onDestroyView();
    }
}
