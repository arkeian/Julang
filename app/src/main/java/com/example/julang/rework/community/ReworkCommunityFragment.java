package com.example.julang.rework.community;

import android.app.AlertDialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.TextWatcher;
import android.text.method.LinkMovementMethod;
import android.text.style.ClickableSpan;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.Insets;
import androidx.core.graphics.drawable.DrawableCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.widget.NestedScrollView;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.julang.R;
import com.example.julang.rework.auth.AuthSession;
import com.example.julang.rework.auth.AuthSessionManager;
import com.example.julang.rework.core.contracts.AccountRef;
import com.example.julang.rework.core.contracts.AppResult;
import com.example.julang.rework.core.contracts.ContractIds;
import com.example.julang.rework.core.contracts.MascotEvent;
import com.example.julang.rework.core.contracts.PlaceRef;
import com.example.julang.rework.design.JulangFeedback;
import com.example.julang.rework.design.JulangFilterChip;
import com.example.julang.rework.design.JulangOfflineOverlayView;
import com.example.julang.rework.design.JulangTactileButton;
import com.example.julang.rework.mascot.JulangMascotView;
import com.example.julang.rework.mascot.MascotAnimationState;
import com.example.julang.rework.sensors.ConnectivityMonitor;
import com.example.julang.rework.sensors.JulangVoiceSearchHelper;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

import java.io.ByteArrayOutputStream;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Consumer-grade XML + RecyclerView Community feed, thread detail, composer, outbox, and moderation.
 * Integrates live JulangMascotView into empty/guest/offline states and ITS Now social parity.
 */
public final class ReworkCommunityFragment extends Fragment
        implements AuthSessionManager.SessionObserver, CommunityFeedAdapter.Listener {
    private static final String[] KINDS = {"DISCUSSION", "QUESTION", "RECOMMENDATION", "BROADCAST"};
    private static final String[] VISIBILITY = {"PUBLIC", "AUTHENTICATED", "PRIVATE"};
    private static final String[] SCOPES = {"topic", "region", "city", "place"};
    private static final String[] SORT_ORDERS = {"NEWEST", "OLDEST", "BEST", "HOT", "CONTROVERSIAL"};
    private static final int[] SORT_CHIP_ORDER = {0, 3, 2, 1, 4};
    private static final Pattern MENTION_PATTERN = Pattern.compile("@([a-zA-Z][a-zA-Z0-9_-]{1,31})");

    private CommunityReconnect reconnect;
    private ConnectivityMonitor connectivityMonitor;
    private JulangVoiceSearchHelper voiceHelper;
    private CommunityHost host;
    private CommunityRepository repo;
    private CommunityViews ui;
    private CommunityFeedAdapter feedAdapter;

    private FrameLayout root;
    private NestedScrollView scroll;
    private LinearLayout backRow;
    private TextView titleTv;
    private LinearLayout menuSlot;
    private ImageButton fabAdd;
    private TextView subtitleTv;
    private TextView notice;
    private LinearLayout feedControls;
    private EditText searchInput;
    private ImageButton searchMicBtn;
    private LinearLayout sortRow;
    private LinearLayout filterRow;
    private LinearLayout skeletonLayout;
    private JulangOfflineOverlayView offlineOverlay;
    private LinearLayout stateCard;
    private JulangMascotView stateMascot;
    private TextView stateTitleTv;
    private TextView stateBodyTv;
    private RecyclerView feedRecycler;
    private LinearLayout pagingSlot;
    private LinearLayout subviewContainer;
    private LinearLayout footer;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private long epoch;
    private String screen = "feed";
    private String threadId;
    private String cursor;
    private String commentCursor;
    private String query = "";
    private String community = "";
    private String kind = "";
    private String placeFilter;
    private String order = "NEWEST";
    private boolean saved;
    private EditText titleField;
    private RichContentEditText bodyField;
    private EditText communityField;
    private RadioGroup scopeField;
    private RadioGroup kindField;
    private RadioGroup visibilityField;
    private CheckBox consent;
    private OnBackPressedCallback backCallback;
    private int restoredScroll;
    private String statusTarget;
    private String ownedCursor;
    private String blockedCursor;
    private String moderationCursor;
    private String editId;
    private String replyParent;
    private int editRevision;
    private CommunityRepository.Identity draftIdentity;
    private final ArrayList<String> selectedPlaces = new ArrayList<>();
    private final ArrayList<String> pendingMediaIds = new ArrayList<>();
    private final ArrayList<String> pendingMediaUrls = new ArrayList<>();
    private final Set<String> locallyHiddenIds = new HashSet<>();
    private LinearLayout selectedPlaceViews;
    private LinearLayout mediaPreviewRow;
    private ActivityResultLauncher<PickVisualMediaRequest> pickMediaLauncher;
    private ActivityResultLauncher<Void> takePhotoLauncher;
    private final List<AlertDialog> dialogs = new ArrayList<>();
    private String restoredDraft;
    private String focusedComment;
    private final Gson gson = new Gson();
    private final Runnable draftSaver = this::saveDraft;
    private Runnable renderAction;

    @Override
    public void onAttach(@NonNull Context c) {
        super.onAttach(c);
        if (!(c instanceof CommunityHost)) {
            throw new IllegalStateException("Native shell must implement CommunityHost");
        }
        host = (CommunityHost) c;
        repo = host.communityRepository();
    }

    private static final String ARG_PLACE = "arg_place";
    private static final String ARG_THREAD = "arg_thread";
    private static final String ARG_DRAFT_TITLE = "arg_draft_title";
    private static final String ARG_DRAFT_BODY = "arg_draft_body";

    public static ReworkCommunityFragment createForPlace(String placeId) {
        ReworkCommunityFragment f = new ReworkCommunityFragment();
        Bundle args = new Bundle();
        args.putString(ARG_PLACE, placeId);
        f.setArguments(args);
        return f;
    }

    public static ReworkCommunityFragment createForThread(String threadId) {
        ReworkCommunityFragment f = new ReworkCommunityFragment();
        Bundle args = new Bundle();
        args.putString(ARG_THREAD, threadId);
        f.setArguments(args);
        return f;
    }

    public static ReworkCommunityFragment createWithDraft(String title, String body, String placeId) {
        ReworkCommunityFragment f = new ReworkCommunityFragment();
        Bundle args = new Bundle();
        args.putString(ARG_DRAFT_TITLE, title);
        args.putString(ARG_DRAFT_BODY, body);
        if (placeId != null) args.putString(ARG_PLACE, placeId);
        f.setArguments(args);
        return f;
    }

    @Override
    public void onCreate(@Nullable Bundle state) {
        super.onCreate(state);
        renderAction = this::render;
        voiceHelper = new JulangVoiceSearchHelper(this);
        pickMediaLauncher = registerForActivityResult(
                new ActivityResultContracts.PickVisualMedia(),
                uri -> {
                    if (uri != null) uploadMediaUri(uri);
                });
        takePhotoLauncher = registerForActivityResult(
                new ActivityResultContracts.TakePicturePreview(),
                bitmap -> {
                    if (bitmap != null) uploadBitmap(bitmap);
                });
        if (state == null && getArguments() != null) {
            placeFilter = getArguments().getString(ARG_PLACE);
            String targetThread = getArguments().getString(ARG_THREAD);
            if (targetThread != null && !targetThread.trim().isEmpty()) {
                threadId = targetThread.trim();
                screen = "detail";
            }
            String dTitle = getArguments().getString(ARG_DRAFT_TITLE);
            String dBody = getArguments().getString(ARG_DRAFT_BODY);
            if (dTitle != null || dBody != null) {
                screen = "compose";
                JsonObject obj = new JsonObject();
                obj.addProperty("title", dTitle == null ? "" : dTitle);
                obj.addProperty("body", dBody == null ? "" : dBody);
                restoredDraft = obj.toString();
            }
        }
        if (state != null) {
            screen = state.getString("screen", "feed");
            restoredScroll = state.getInt("scroll");
            statusTarget = state.getString("statusTarget");
            threadId = state.getString("thread");
            query = state.getString("query", "");
            community = state.getString("community", "");
            kind = state.getString("kind", "");
            saved = state.getBoolean("saved");
            cursor = state.getString("cursor");
            placeFilter = state.getString("place");
            order = state.getString("order", "NEWEST");
            if (Objects.equals(state.getString("draftAccount"), account())) {
                restoredDraft = state.getString("draft");
                editId = state.getString("editId");
                editRevision = state.getInt("revision");
                replyParent = state.getString("parent");
            } else {
                screen = "feed";
            }
        }
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle state) {
        ui = new CommunityViews(requireContext(), host.communityPreferences());
        root = (FrameLayout) inflater.inflate(R.layout.rw_community_fragment, container, false);
        root.setBackgroundColor(ui.tokens.canvas);
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.ime());
            v.setPadding(0, bars.top, 0, bars.bottom);
            return insets;
        });

        scroll = root.findViewById(R.id.rw_community_scroll);
        backRow = root.findViewById(R.id.rw_community_back_row);
        titleTv = root.findViewById(R.id.rw_community_title_tv);
        menuSlot = root.findViewById(R.id.rw_community_menu_slot);
        fabAdd = root.findViewById(R.id.rw_community_fab_add);
        GradientDrawable fabBg = new GradientDrawable();
        fabBg.setShape(GradientDrawable.OVAL);
        fabBg.setColor(ui.tokens.primary);
        fabAdd.setBackground(fabBg);
        fabAdd.setColorFilter(ui.tokens.onPrimary);
        fabAdd.setOnClickListener(v -> {
            threadId = null;
            openComposer(null, null, null);
        });
        subtitleTv = root.findViewById(R.id.rw_community_subtitle_tv);
        notice = root.findViewById(R.id.rw_community_notice_tv);
        feedControls = root.findViewById(R.id.rw_community_feed_controls);
        searchInput = root.findViewById(R.id.rw_community_search_input);
        searchMicBtn = root.findViewById(R.id.rw_community_search_mic_btn);
        sortRow = root.findViewById(R.id.rw_community_sort_row);
        filterRow = root.findViewById(R.id.rw_community_filter_row);
        skeletonLayout = root.findViewById(R.id.rw_community_skeleton);
        offlineOverlay = root.findViewById(R.id.rw_community_offline_overlay);
        if (searchMicBtn != null) {
            searchMicBtn.setColorFilter(ui.tokens.inkMuted);
            searchMicBtn.setOnClickListener(v -> {
                if (voiceHelper != null) {
                    voiceHelper.startVoiceInput(text -> {
                        if (searchInput != null) {
                            searchInput.setText(text);
                            query = text;
                            cursor = null;
                            screen = "feed";
                            dispatchRender();
                        }
                    });
                }
            });
        }
        stateCard = root.findViewById(R.id.rw_community_state_card);
        stateMascot = root.findViewById(R.id.rw_community_state_mascot);
        stateTitleTv = root.findViewById(R.id.rw_community_state_title);
        stateBodyTv = root.findViewById(R.id.rw_community_state_body);
        feedRecycler = root.findViewById(R.id.rw_community_feed_recycler);
        pagingSlot = root.findViewById(R.id.rw_community_paging_slot);
        subviewContainer = root.findViewById(R.id.rw_community_subview_container);
        footer = root.findViewById(R.id.rw_community_footer);

        titleTv.setTextColor(ui.tokens.ink);
        subtitleTv.setTextColor(ui.tokens.inkMuted);
        notice.setTextColor(ui.tokens.inkMuted);
        stateCard.setBackground(ui.tactileCardBg());
        stateTitleTv.setTextColor(ui.tokens.ink);
        stateBodyTv.setTextColor(ui.tokens.inkMuted);

        View searchBox = root.findViewById(R.id.rw_community_search_container);
        GradientDrawable searchBg = new GradientDrawable();
        searchBg.setColor(ui.tokens.surface);
        searchBg.setCornerRadius(ui.dp(12));
        searchBg.setStroke(ui.dp(Math.max(1, ui.tokens.outlineStrokeDp)), ui.tokens.outline);
        searchBox.setBackground(searchBg);

        ImageView searchIc = root.findViewById(R.id.rw_community_search_icon);
        if (searchIc.getDrawable() != null) {
            DrawableCompat.setTint(DrawableCompat.wrap(searchIc.getDrawable().mutate()), ui.tokens.inkMuted);
        }

        searchInput.setTextColor(ui.tokens.ink);
        searchInput.setHintTextColor(ui.tokens.inkMuted);
        searchInput.setText(query);
        searchInput.setOnFocusChangeListener((v, hasFocus) ->
                searchBg.setStroke(ui.dp(hasFocus ? 2 : Math.max(1, ui.tokens.outlineStrokeDp)),
                        hasFocus ? ui.tokens.focusRing : ui.tokens.outline));
        searchInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                query = searchInput.getText().toString();
                cursor = null;
                screen = "feed";
                dispatchRender();
                return true;
            }
            return false;
        });

        feedAdapter = new CommunityFeedAdapter(ui, this);
        feedRecycler.setLayoutManager(new LinearLayoutManager(requireContext()));
        feedRecycler.setAdapter(feedAdapter);

        dispatchRender();
        return root;
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        super.onViewCreated(view, state);
        backCallback = new OnBackPressedCallback(!"feed".equals(screen)) {
            @Override
            public void handleOnBackPressed() {
                back();
            }
        };
        requireActivity().getOnBackPressedDispatcher().addCallback(getViewLifecycleOwner(), backCallback);
    }

    private void dispatchRender() {
        if (renderAction != null) renderAction.run();
    }

    private void back() {
        saveDraft();
        if ("compose".equals(screen) && threadId != null) {
            screen = "detail";
        } else {
            screen = "feed";
            statusTarget = null;
        }
        dispatchRender();
    }

    private void restoreScroll() {
        if (restoredScroll > 0) {
            int y = restoredScroll;
            restoredScroll = 0;
            scroll.post(() -> {
                if (scroll != null) scroll.scrollTo(0, y);
            });
        }
    }

    @Override
    public void onStart() {
        super.onStart();
        host.communitySessions().addObserver(this);
        dispatchRender();
        reconnect = new CommunityReconnect(requireContext(), worker, repo, () -> {
            if (root != null && !"compose".equals(screen)) dispatchRender();
        });
        reconnect.start();
        connectivityMonitor = new ConnectivityMonitor(requireContext());
        connectivityMonitor.start((online, metered) -> {
            if (online && offlineOverlay != null && offlineOverlay.getVisibility() == View.VISIBLE) {
                feed();
            }
        });
    }

    @Override
    public void onStop() {
        if (connectivityMonitor != null) {
            connectivityMonitor.stop();
            connectivityMonitor = null;
        }
        if (reconnect != null) {
            reconnect.close();
            reconnect = null;
        }
        saveDraft();
        host.communitySessions().removeObserver(this);
        super.onStop();
    }

    @Override
    public void onDestroyView() {
        dismissDialogs();
        epoch++;
        root = null;
        scroll = null;
        footer = null;
        titleField = null;
        bodyField = null;
        communityField = null;
        mediaPreviewRow = null;
        skeletonLayout = null;
        offlineOverlay = null;
        main.removeCallbacks(draftSaver);
        super.onDestroyView();
    }

    @Override
    public void onDestroy() {
        if (voiceHelper != null) {
            voiceHelper.release();
        }
        worker.shutdown();
        super.onDestroy();
    }

    @Override
    public void onSessionChanged(AuthSession s) {
        main.post(() -> {
            if (root != null) {
                dismissDialogs();
                epoch++;
                restoredDraft = null;
                statusTarget = null;
                ownedCursor = null;
                blockedCursor = null;
                moderationCursor = null;
                editId = null;
                threadId = null;
                replyParent = null;
                selectedPlaces.clear();
                screen = "feed";
                render();
            }
        });
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle out) {
        super.onSaveInstanceState(out);
        out.putString("screen", screen);
        out.putInt("scroll", scroll == null ? 0 : scroll.getScrollY());
        out.putString("statusTarget", statusTarget);
        out.putString("thread", threadId);
        out.putString("query", query);
        out.putString("community", community);
        out.putString("kind", kind);
        out.putBoolean("saved", saved);
        out.putString("cursor", cursor);
        out.putString("place", placeFilter);
        out.putString("order", order);
        if (bodyField != null) {
            out.putString("draftAccount", draftIdentity == null ? null : draftIdentity.account);
            out.putString("draft", draftJson());
            out.putString("editId", editId);
            out.putInt("revision", editRevision);
            out.putString("parent", replyParent);
        }
    }

    private String account() {
        CommunityRepository.Identity i = repo.current();
        return i == null ? null : i.account;
    }

    private boolean same(CommunityRepository.Identity a) {
        CommunityRepository.Identity b = repo.current();
        return a == null ? b == null : b != null && a.account.equals(b.account) && a.session.equals(b.session);
    }

    private <T> void job(Callable<T> call, Consumer<T> done) {
        final long ticket = epoch;
        final CommunityRepository.Identity identity = repo.current();
        worker.execute(() -> {
            try {
                if (!same(identity)) return;
                T value = call.call();
                main.post(() -> {
                    if (root != null && ticket == epoch && same(identity)) done.accept(value);
                });
            } catch (Exception e) {
                main.post(() -> {
                    if (root != null && ticket == epoch && same(identity)) {
                        showError("OUTBOX_FULL".equals(e.getMessage())
                                ? "OUTBOX_FULL"
                                : e instanceof IllegalArgumentException ? "VALIDATION_ERROR" : "REQUEST_FAILED");
                    }
                });
            }
        });
    }

    private void configureHeader(int headingRes, boolean isFeed) {
        epoch++;
        if (backCallback != null) backCallback.setEnabled(!"feed".equals(screen));

        titleTv.setText(headingRes);
        subtitleTv.setVisibility(isFeed ? View.VISIBLE : View.GONE);
        notice.setVisibility(View.GONE);
        notice.setText("");

        backRow.removeAllViews();
        if (!"feed".equals(screen)) {
            backRow.setVisibility(View.VISIBLE);
            ImageButton backBtn = new ImageButton(requireContext());
            backBtn.setImageResource(R.drawable.rw_design_ic_arrow_back);
            backBtn.setColorFilter(ui.tokens.ink);
            backBtn.setBackgroundResource(android.R.color.transparent);
            backBtn.setContentDescription(getString(R.string.rw_community_back));
            backBtn.setOnClickListener(v -> back());
            backRow.addView(backBtn, new LinearLayout.LayoutParams(ui.dp(48), ui.dp(48)));
        } else {
            backRow.setVisibility(View.GONE);
        }

        menuSlot.removeAllViews();
        if (isFeed) {
            ImageButton helpBtn = new ImageButton(requireContext());
            helpBtn.setImageResource(R.drawable.rw_design_ic_help);
            helpBtn.setColorFilter(ui.tokens.inkMuted);
            helpBtn.setBackgroundResource(android.R.color.transparent);
            helpBtn.setContentDescription(getString(R.string.rw_community_help));
            helpBtn.setOnClickListener(v -> dialog()
                    .setTitle(R.string.rw_community_help)
                    .setMessage(R.string.rw_community_policy_text)
                    .setPositiveButton(android.R.string.ok, null)
                    .show());
            menuSlot.addView(helpBtn, new LinearLayout.LayoutParams(ui.dp(48), ui.dp(48)));

            if (repo.current() != null) {
                ImageButton moreBtn = new ImageButton(requireContext());
                moreBtn.setImageResource(R.drawable.rw_design_ic_more_vert);
                moreBtn.setColorFilter(ui.tokens.ink);
                moreBtn.setBackgroundResource(android.R.color.transparent);
                moreBtn.setContentDescription(getString(R.string.rw_community_more));
                moreBtn.setOnClickListener(v -> openFeedMenu());
                menuSlot.addView(moreBtn, new LinearLayout.LayoutParams(ui.dp(48), ui.dp(48)));
            }
        }
        if (fabAdd != null) {
            fabAdd.setVisibility(isFeed ? View.VISIBLE : View.GONE);
        }

        footer.removeAllViews();
        subviewContainer.removeAllViews();
        pagingSlot.removeAllViews();
        stateCard.setVisibility(View.GONE);

        if (isFeed) {
            feedControls.setVisibility(View.VISIBLE);
            feedRecycler.setVisibility(View.VISIBLE);
            subviewContainer.setVisibility(View.GONE);
            if (offlineOverlay != null) offlineOverlay.setVisibility(View.GONE);
        } else {
            feedControls.setVisibility(View.GONE);
            feedRecycler.setVisibility(View.GONE);
            if (skeletonLayout != null) skeletonLayout.setVisibility(View.GONE);
            if (offlineOverlay != null) offlineOverlay.setVisibility(View.GONE);
            subviewContainer.setVisibility(View.VISIBLE);
        }

        titleField = null;
        bodyField = null;
        communityField = null;
        scroll.scrollTo(0, 0);
    }

    private void showStateCard(int titleRes, int bodyRes, MascotEvent.Type mascotEvent) {
        stateCard.setVisibility(View.VISIBLE);
        stateTitleTv.setText(titleRes);
        stateBodyTv.setText(bodyRes);
        if (stateMascot != null) {
            stateMascot.setFacingRight(true);
            stateMascot.dispatchMascotEvent(new MascotEvent(
                    mascotEvent, 20, MascotEvent.InterruptPolicy.DROP_IF_BUSY, ui.reducedMotion(), null));
        }
    }

    private void openFeedMenu() {
        List<Integer> labels = new ArrayList<>(Arrays.asList(
                R.string.rw_community_outbox,
                R.string.rw_community_status,
                R.string.rw_community_unblock));
        if (host.communitySessions().getCurrentAccountRef().getRole() != AccountRef.Role.MEMBER) {
            labels.add(R.string.rw_community_moderation);
        }
        String[] choices = new String[labels.size()];
        for (int i = 0; i < labels.size(); i++) choices[i] = getString(labels.get(i));

        dialog().setTitle(R.string.rw_community_more).setItems(choices, (d, idx) -> {
            int chosen = labels.get(idx);
            if (chosen == R.string.rw_community_outbox) {
                screen = "pending";
                render();
            } else if (chosen == R.string.rw_community_status) {
                statusTarget = null;
                ownedCursor = null;
                screen = "status";
                render();
            } else if (chosen == R.string.rw_community_unblock) {
                blockedCursor = null;
                screen = "blocks";
                render();
            } else if (chosen == R.string.rw_community_moderation) {
                moderationCursor = null;
                screen = "moderation";
                render();
            }
        }).show();
    }

    private void render() {
        if (root == null) return;
        if (repo.current() == null && !"feed".equals(screen) && !"detail".equals(screen)) {
            screen = "feed";
        }
        switch (screen) {
            case "detail": detail(); break;
            case "compose": composer(restoredDraft); break;
            case "pending": pending(); break;
            case "moderation": moderation(); break;
            case "status":
                if (statusTarget == null) owned();
                else status(statusTarget);
                break;
            case "blocks": blocked(); break;
            default: feed(); break;
        }
    }

    private void feed() {
        configureHeader(R.string.rw_community_title, true);

        if (sortRow != null) {
            sortRow.removeAllViews();
            String[] orderLabels = getResources().getStringArray(R.array.rw_community_orders);
            for (int ordIdx : SORT_CHIP_ORDER) {
                final String targetOrder = SORT_ORDERS[ordIdx];
                String chipText = ordIdx < orderLabels.length ? orderLabels[ordIdx] : targetOrder;
                addFeedChip(sortRow, chipText, targetOrder.equals(order), () -> {
                    order = targetOrder;
                    cursor = null;
                    feed();
                });
            }
        }

        filterRow.removeAllViews();
        addFeedChip(filterRow, getString(R.string.rw_community_all),
                !saved && kind.isEmpty() && community.isEmpty() && placeFilter == null, () -> {
                    saved = false;
                    kind = "";
                    community = "";
                    placeFilter = null;
                    cursor = null;
                    feed();
                });
        addFeedChip(filterRow, getString(R.string.rw_community_saved), saved, () -> {
            if (repo.current() == null) {
                host.communitySignIn();
                return;
            }
            saved = !saved;
            cursor = null;
            feed();
        });
        String[] kindLabels = getResources().getStringArray(R.array.rw_community_kinds);
        for (int i = 0; i < KINDS.length; i++) {
            final String targetKind = KINDS[i];
            addFeedChip(filterRow, kindLabels[i], targetKind.equals(kind), () -> {
                kind = targetKind.equals(kind) ? "" : targetKind;
                cursor = null;
                feed();
            });
        }
        addFeedChip(filterRow, getString(R.string.rw_community_filter), false, this::filters);

        if (skeletonLayout != null) {
            skeletonLayout.setVisibility(View.VISIBLE);
        }
        if (offlineOverlay != null) {
            offlineOverlay.setVisibility(View.GONE);
        }
        if (feedAdapter.getItemCount() == 0) {
            feedRecycler.setVisibility(View.GONE);
        }
        notice.setVisibility(View.GONE);

        job(() -> repo.feed(query, community, placeFilter, kind, saved, cursor, order), r -> {
            if (skeletonLayout != null) {
                skeletonLayout.setVisibility(View.GONE);
            }
            boolean offlineEmpty = "OFFLINE".equals(r.state) && (r.data == null || r.data.items.isEmpty());
            if (offlineEmpty && offlineOverlay != null) {
                notice.setVisibility(View.GONE);
                stateCard.setVisibility(View.GONE);
                feedRecycler.setVisibility(View.GONE);
                pagingSlot.removeAllViews();
                offlineOverlay.applyTokens(ui.tokens, host.communityPreferences(), ui.fontScale());
                offlineOverlay.setOnRetryListener(this::feed);
                offlineOverlay.setVisibility(View.VISIBLE);
                return;
            }
            state(r.state, r.code);
            if (r.data != null) {
                List<CommunityModels.Content> visibleItems = new ArrayList<>();
                for (CommunityModels.Content c : r.data.items) {
                    if (!c.hidden && !locallyHiddenIds.contains(c.id)) {
                        visibleItems.add(c);
                    }
                }
                feedRecycler.setVisibility(View.VISIBLE);
                feedAdapter.submitItems(visibleItems);
                if (visibleItems.isEmpty()) {
                    showStateCard(R.string.rw_community_title, R.string.rw_community_empty, MascotEvent.Type.REASSURE);
                } else {
                    stateCard.setVisibility(View.GONE);
                }
                pagingSlot.removeAllViews();
                if (r.data.nextCursor != null) {
                    ui.button(pagingSlot, R.string.rw_community_next, false, () -> {
                        cursor = r.data.nextCursor;
                        feed();
                    });
                }
                if (cursor != null) {
                    ui.button(pagingSlot, R.string.rw_community_first, false, () -> {
                        cursor = null;
                        feed();
                    });
                }
                restoreScroll();
            } else {
                feedRecycler.setVisibility(View.VISIBLE);
            }
        });
    }

    private void addFeedChip(LinearLayout parent, CharSequence label, boolean active, Runnable action) {
        JulangFilterChip chip = new JulangFilterChip(requireContext());
        chip.applyTokens(ui.tokens, ui.fontScale());
        chip.setText(label);
        chip.setChipSelected(active);
        chip.setOnClickListener(v -> action.run());
        parent.addView(chip);
    }

    @Override
    public void onOpenThread(CommunityModels.Content contentItem) {
        threadId = contentItem.id;
        commentCursor = null;
        screen = "detail";
        detail();
    }

    @Override
    public void onVoteFromFeed(CommunityModels.Content contentItem, int targetVote) {
        if (repo.current() == null) {
            host.communitySignIn();
            return;
        }
        mutate("PUT", "/content/" + contentItem.id + "/vote", body("value", targetVote), this::feed);
    }

    @Override
    public void onOpenAuthorProfile(CommunityModels.Content contentItem) {
        openProfileFor(contentItem.authorUserId, authorNameFor(contentItem), contentItem.authorAvatarUrl);
    }

    @Override
    public void onOpenPostMenu(CommunityModels.Content contentItem) {
        actions(contentItem, false);
    }

    @Override
    public CommunityRepository repository() {
        return repo;
    }

    @Override
    public ExecutorService mediaExecutor() {
        return worker;
    }

    private String authorNameFor(CommunityModels.Content c) {
        if (c.authorUserId != null && c.authorUserId.equals(account())) {
            return getString(R.string.rw_community_own);
        }
        return (c.authorDisplayName == null || c.authorDisplayName.trim().isEmpty())
                ? getString(R.string.rw_community_member)
                : c.authorDisplayName;
    }

    private void openProfileFor(String userId, String fallbackName, @Nullable String fallbackAvatarUrl) {
        if (userId == null || userId.trim().isEmpty()) return;
        boolean self = userId.equals(account());
        PublicProfileSheet.show(
                requireContext(),
                ui.tokens,
                userId,
                fallbackName == null || fallbackName.isEmpty() ? getString(R.string.rw_community_member) : fallbackName,
                fallbackAvatarUrl,
                self,
                repo,
                worker,
                self ? null : () -> {
                    if (repo.current() == null) {
                        host.communitySignIn();
                        return;
                    }
                    confirm(R.string.rw_community_block_confirm,
                            () -> mutate("PUT", "/accounts/" + userId + "/block", body("blocked", true), () -> {
                                screen = "feed";
                                render();
                            }));
                });
    }

    @Override
    public String formatCommunity(String id) {
        String[] labels = getResources().getStringArray(R.array.rw_community_scopes);
        for (int i = 0; i < SCOPES.length; i++) {
            if (id.startsWith(SCOPES[i] + "_")) {
                return i == 3 ? labels[i] : labels[i] + " · " + CommunityRules.communityName(id);
            }
        }
        return getString(R.string.rw_community_all);
    }

    @Override
    public String formatKind(String value) {
        String[] labels = getResources().getStringArray(R.array.rw_community_kinds);
        int i = Arrays.asList(KINDS).indexOf(value);
        return i < 0 ? labels[0] : labels[i];
    }

    @Override
    public String currentAccountId() {
        return account();
    }

    private void selectScope(String id) {
        if (scopeField == null || id == null) return;
        for (int i = 0; i < SCOPES.length; i++) {
            if (id.startsWith(SCOPES[i] + "_")) select(scopeField, i);
        }
    }

    private void detail() {
        configureHeader(R.string.rw_community_replies, false);
        notice.setVisibility(View.VISIBLE);
        notice.setText(R.string.rw_community_loading);
        if (threadId == null) {
            screen = "feed";
            render();
            return;
        }
        LinearLayout threadHost = ui.column();
        LinearLayout commentsHost = ui.column();
        subviewContainer.addView(threadHost);
        subviewContainer.addView(commentsHost);

        job(() -> repo.detail(threadId), r -> {
            state(r.state, r.code);
            if (r.data == null) {
                ui.button(threadHost, R.string.rw_community_retry, false, this::detail);
                return;
            }
            renderContent(threadHost, r.data, false, false);
            loadComments(commentsHost);
        });

        ui.button(footer, R.string.rw_community_reply, true, () -> openComposer(null, null, null));
    }

    private void loadComments(LinearLayout parent) {
        job(() -> repo.comments(threadId, commentCursor), r -> {
            if (!"SUCCESS".equals(r.state)) state(r.state, r.code);
            if (r.data == null) return;

            Set<String> ids = new HashSet<>();
            for (CommunityModels.Content c : r.data.items) ids.add(c.id);

            if (focusedComment != null && !ids.contains(focusedComment)) {
                String target = focusedComment;
                job(() -> repo.detail(target), source -> {
                    if (source.data != null && threadId.equals(source.data.threadId)) {
                        renderContent(parent, source.data, true, false);
                    } else {
                        showError("NOT_FOUND");
                    }
                });
            }

            for (CommunityModels.Content c : r.data.items) {
                boolean hasCommentParent = c.parentId != null && !c.parentId.equals(threadId);
                renderContent(parent, c, true, hasCommentParent && !ids.contains(c.parentId));
            }

            if (r.data.nextCursor != null) {
                ui.button(parent, R.string.rw_community_next, false, () -> {
                    commentCursor = r.data.nextCursor;
                    detail();
                });
            }
            restoreScroll();
        });
    }

    private void renderContent(LinearLayout parent, CommunityModels.Content c, boolean comment, boolean missingParent) {
        View rowView = LayoutInflater.from(requireContext())
                .inflate(R.layout.rw_community_comment_card, parent, false);

        View rail = rowView.findViewById(R.id.rw_community_reply_rail);
        boolean isNestedReply = comment && c.parentId != null && !c.parentId.equals(c.threadId);
        if (isNestedReply) {
            rail.setVisibility(View.VISIBLE);
            GradientDrawable railBg = new GradientDrawable();
            railBg.setColor(ui.tokens.primary);
            railBg.setCornerRadius(ui.dp(3));
            rail.setBackground(railBg);
        }

        LinearLayout card = rowView.findViewById(R.id.rw_community_comment_card);
        card.setBackground(ui.tactileCardBg());

        TextView ctxTv = rowView.findViewById(R.id.rw_community_comment_context);
        if (missingParent) {
            ctxTv.setVisibility(View.VISIBLE);
            ctxTv.setTextColor(ui.tokens.inkMuted);
            ctxTv.setText(R.string.rw_community_parent_unavailable);
        } else if (isNestedReply) {
            ctxTv.setVisibility(View.VISIBLE);
            ctxTv.setTextColor(ui.tokens.primary);
            ctxTv.setText(R.string.rw_community_reply_context);
        }

        TextView titleTv = rowView.findViewById(R.id.rw_community_comment_title);
        if (!comment && c.title != null && !c.title.isEmpty()) {
            titleTv.setVisibility(View.VISIBLE);
            titleTv.setTextColor(ui.tokens.ink);
            titleTv.setText(c.title);
        }

        boolean isOwn = c.authorUserId.equals(account());
        String authorName = authorNameFor(c);
        String initial = authorName.isEmpty() ? "?" : authorName.substring(0, 1).toUpperCase(Locale.ROOT);
        TextView avatar = rowView.findViewById(R.id.rw_community_comment_avatar);
        GradientDrawable avBg = new GradientDrawable();
        avBg.setShape(GradientDrawable.OVAL);
        avBg.setColor(isOwn ? ui.tokens.primary : ui.tokens.primaryContainer);
        avatar.setBackground(avBg);
        avatar.setTextColor(isOwn ? ui.tokens.onPrimary : ui.tokens.primary);
        avatar.setText(initial);

        ImageView avatarImg = rowView.findViewById(R.id.rw_community_comment_avatar_img);
        if (avatarImg != null) {
            avatarImg.setClipToOutline(true);
            CommunityMediaHelper.bindImage(avatarImg, c.authorAvatarUrl, repo, worker);
        }

        View authorRow = rowView.findViewById(R.id.rw_community_comment_author_row);
        if (authorRow != null) {
            authorRow.setOnClickListener(v -> onOpenAuthorProfile(c));
        }

        ImageButton headerMore = rowView.findViewById(R.id.rw_community_comment_more);
        if (headerMore != null) {
            headerMore.setColorFilter(ui.tokens.inkMuted);
            headerMore.setOnClickListener(v -> actions(c, comment));
        }

        TextView authorTv = rowView.findViewById(R.id.rw_community_comment_author);
        String dateStr = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, new Locale("id", "ID"))
                .format(new Date(c.updatedAtEpochMs));
        authorTv.setTextColor(ui.tokens.inkMuted);
        authorTv.setText(getString(R.string.rw_community_author, authorName, dateStr));

        TextView bodyTv = rowView.findViewById(R.id.rw_community_comment_body);
        bodyTv.setTextColor(ui.tokens.ink);
        applyMentionText(bodyTv, c.body);

        if (focusedComment != null && focusedComment.equals(c.id)) {
            card.setFocusableInTouchMode(true);
            card.requestFocus();
            focusedComment = null;
        }

        LinearLayout placesHost = rowView.findViewById(R.id.rw_community_comment_places);
        for (String place : c.placeIds) {
            TextView tag = ui.chip(getString(R.string.rw_community_place_pending), false, () -> openPlace(place));
            LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(-2, -2);
            tLp.bottomMargin = ui.dp(6);
            placesHost.addView(tag, tLp);
            job(() -> host.communityPlaces().findById(place), r -> {
                if (r.getState() == AppResult.State.SUCCESS && allowedPlace(r.getData()) && place.equals(r.getData().getPlaceId())) {
                    tag.setText(r.getData().getDisplayName());
                }
            });
        }

        ImageView mediaImg = rowView.findViewById(R.id.rw_community_comment_image);
        String mediaUrl = (c.mediaUrls != null && !c.mediaUrls.isEmpty())
                ? c.mediaUrls.get(0)
                : (!c.mediaIds.isEmpty() ? "/api/v1/community/media/" + c.mediaIds.get(0) : null);
        if (mediaImg != null && mediaUrl != null) {
            mediaImg.setClipToOutline(true);
            CommunityMediaHelper.bindImage(mediaImg, mediaUrl, repo, worker);
        }

        TextView attachTv = rowView.findViewById(R.id.rw_community_comment_attachments);
        if (!c.mediaIds.isEmpty() && mediaUrl == null) {
            attachTv.setVisibility(View.VISIBLE);
            attachTv.setTextColor(ui.tokens.inkMuted);
        }

        LinearLayout actionRow = rowView.findViewById(R.id.rw_community_comment_actions);
        int upCount = c.upvotes > 0 || c.downvotes > 0 ? c.upvotes : Math.max(0, c.score);
        addDetailPill(actionRow, R.drawable.rw_design_ic_thumb_up, String.valueOf(upCount),
                c.myVote == 1, true,
                () -> mutate("PUT", "/content/" + c.id + "/vote", body("value", c.myVote == 1 ? 0 : 1), this::detail));
        addDetailPill(actionRow, R.drawable.rw_design_ic_thumb_down, String.valueOf(c.downvotes),
                c.myVote == -1, false,
                () -> mutate("PUT", "/content/" + c.id + "/vote", body("value", c.myVote == -1 ? 0 : -1), this::detail));
        addDetailPill(actionRow, R.drawable.rw_design_ic_comment, getString(R.string.rw_community_reply_child),
                false, false, () -> openComposer(null, c.id, null));

        parent.addView(rowView);
    }

    private void addDetailPill(
            LinearLayout parent,
            int iconRes,
            String label,
            boolean active,
            boolean positiveAccent,
            Runnable action) {
        LinearLayout pill = new LinearLayout(requireContext());
        pill.setOrientation(LinearLayout.HORIZONTAL);
        pill.setGravity(Gravity.CENTER_VERTICAL);
        pill.setMinimumHeight(ui.dp(40));
        pill.setPadding(ui.dp(12), ui.dp(6), ui.dp(12), ui.dp(6));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(ui.dp(18));
        int activeColor = positiveAccent ? ui.tokens.primary : ui.tokens.error;
        int activeInk = positiveAccent ? ui.tokens.onPrimary : ui.tokens.onError;
        bg.setColor(active ? activeColor : ui.tokens.surfaceElevated);
        bg.setStroke(ui.dp(1), active ? activeColor : ui.tokens.outline);
        pill.setBackground(bg);

        ImageView iv = ui.icon(iconRes, active ? activeInk : ui.tokens.inkMuted, 16);
        LinearLayout.LayoutParams iLp = new LinearLayout.LayoutParams(ui.dp(16), ui.dp(16));
        iLp.setMarginEnd(ui.dp(6));
        pill.addView(iv, iLp);

        TextView tv = ui.text(label, 13, false);
        tv.setTextColor(active ? activeInk : ui.tokens.ink);
        tv.setPadding(0, 0, 0, 0);
        pill.addView(tv);

        pill.setClickable(true);
        pill.setFocusable(true);
        pill.setOnClickListener(v -> action.run());
        ui.applyTactilePress(pill);
        LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(-2, -2);
        pLp.setMarginEnd(ui.dp(8));
        parent.addView(pill, pLp);
    }

    private void applyMentionText(TextView target, String rawText) {
        if (rawText == null) {
            target.setText("");
            return;
        }
        Matcher m = MENTION_PATTERN.matcher(rawText);
        if (!m.find()) {
            target.setText(rawText);
            return;
        }
        m.reset();
        SpannableString span = new SpannableString(rawText);
        while (m.find()) {
            final String handle = m.group(1);
            ClickableSpan cs = new ClickableSpan() {
                @Override
                public void onClick(@NonNull View widget) {
                    openProfileFor(handle.toLowerCase(Locale.ROOT), handle, null);
                }

                @Override
                public void updateDrawState(@NonNull TextPaint ds) {
                    ds.setColor(ui.tokens.primary);
                    ds.setUnderlineText(false);
                    ds.setFakeBoldText(true);
                }
            };
            span.setSpan(cs, m.start(), m.end(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        target.setText(span);
        target.setMovementMethod(LinkMovementMethod.getInstance());
    }

    private void actions(CommunityModels.Content c, boolean comment) {
        ArrayList<Integer> labels = new ArrayList<>();
        labels.add(R.string.rw_community_view_profile);
        if (!comment) {
            labels.add(R.string.rw_community_hide_post);
            labels.add(c.saved ? R.string.rw_community_unsave : R.string.rw_community_save);
        }
        labels.add(R.string.rw_community_report);
        if (c.authorUserId.equals(account())) {
            labels.add(R.string.rw_community_edit);
            labels.add(R.string.rw_community_delete);
            labels.add(R.string.rw_community_status);
        } else {
            labels.add(R.string.rw_community_block);
        }
        String[] choices = new String[labels.size()];
        for (int i = 0; i < choices.length; i++) choices[i] = getString(labels.get(i));

        dialog().setItems(choices, (d, n) -> {
            int label = labels.get(n);
            if (label == R.string.rw_community_view_profile) {
                onOpenAuthorProfile(c);
            } else if (label == R.string.rw_community_hide_post) {
                locallyHiddenIds.add(c.id);
                if (repo.current() != null) {
                    mutate("POST", "/content/" + c.id + "/hide", body("hidden", true), () -> {
                        JulangFeedback.showSuccess(this, getString(R.string.rw_community_hidden_done));
                        feed();
                    });
                } else {
                    JulangFeedback.showSuccess(this, getString(R.string.rw_community_hidden_done));
                    feed();
                }
            } else if (label == R.string.rw_community_save || label == R.string.rw_community_unsave) {
                mutate("PUT", "/content/" + c.id + "/saved", body("saved", !c.saved),
                        () -> { if ("feed".equals(screen)) feed(); else detail(); });
            } else if (label == R.string.rw_community_edit) {
                openComposer(c, null, null);
            } else if (label == R.string.rw_community_delete) {
                confirm(R.string.rw_community_delete_confirm,
                        () -> mutate("DELETE", "/content/" + c.id, body("revision", c.revision), () -> {
                            screen = comment ? "detail" : "feed";
                            render();
                        }));
            } else if (label == R.string.rw_community_report) {
                report(c.id);
            } else if (label == R.string.rw_community_block) {
                confirm(R.string.rw_community_block_confirm,
                        () -> mutate("PUT", "/accounts/" + c.authorUserId + "/block", body("blocked", true), () -> {
                            screen = "feed";
                            render();
                        }));
            } else {
                status(c.id);
            }
        }).show();
    }

    private void openComposer(CommunityModels.Content editing, String parent, String copy) {
        if (repo.current() == null) {
            host.communitySignIn();
            return;
        }
        screen = "compose";
        editId = editing == null ? null : editing.id;
        editRevision = editing == null ? 0 : editing.revision;
        replyParent = parent;
        selectedPlaces.clear();
        pendingMediaIds.clear();
        pendingMediaUrls.clear();
        JsonObject draft = new JsonObject();
        if (editing != null) {
            threadId = editing.threadId;
            draft.addProperty("title", editing.title);
            draft.addProperty("body", copy == null ? editing.body : copy);
            draft.addProperty("community", editing.community);
            draft.addProperty("kind", editing.kind);
            draft.addProperty("visibility", editing.visibility);
            selectedPlaces.addAll(editing.placeIds);
            pendingMediaIds.addAll(editing.mediaIds);
            if (editing.mediaUrls != null && !editing.mediaUrls.isEmpty()) {
                pendingMediaUrls.addAll(editing.mediaUrls);
            } else {
                for (String mid : editing.mediaIds) {
                    pendingMediaUrls.add("/api/v1/community/media/" + mid);
                }
            }
        } else if (copy != null) {
            draft.addProperty("body", copy);
        }
        restoredDraft = (editing == null && copy == null) ? null : gson.toJson(draft);
        composer(restoredDraft);
    }

    private String draftKey() {
        return editId != null
                ? "edit_" + editId
                : threadId != null ? "reply_" + threadId + "_" + (replyParent == null ? "root" : replyParent) : "new_thread";
    }

    private void composer(String initial) {
        configureHeader(R.string.rw_community_write, false);
        draftIdentity = repo.current();
        boolean editing = editId != null;
        boolean replying = !editing && threadId != null;

        LinearLayout formCard = ui.card(ui.tokens.surface);
        if (!replying) titleField = ui.input(formCard, R.string.rw_community_heading, 160, false);
        else titleField = null;
        bodyField = ui.richInput(formCard, R.string.rw_community_body, 4000);
        bodyField.setOnRichMediaListener((uri, mime) -> uploadMediaUri(uri));

        if (!editing && !replying) {
            communityField = ui.input(formCard, R.string.rw_community_community, 64, false);
            communityField.setText(community.isEmpty() ? getString(R.string.rw_community_default_topic) : CommunityRules.communityName(community));
            scopeField = choices(formCard, R.string.rw_community_scope, R.array.rw_community_scopes);
            selectScope(community);
            formCard.addView(ui.text(R.string.rw_community_community_help, 13, false));
            kindField = choices(formCard, R.string.rw_community_type, R.array.rw_community_kinds);
            visibilityField = choices(formCard, R.string.rw_community_visibility, R.array.rw_community_visibilities);
        } else {
            communityField = null;
            scopeField = null;
            kindField = null;
            visibilityField = null;
        }

        if (replyParent != null) formCard.addView(ui.text(getString(R.string.rw_community_reply_context), 14, false));

        selectedPlaceViews = ui.column();
        formCard.addView(selectedPlaceViews);
        placeSelection();
        ui.button(formCard, R.string.rw_community_place, false, () -> placePicker(false));

        LinearLayout mediaActions = ui.row();
        mediaActions.setPadding(0, ui.dp(10), 0, ui.dp(4));
        JulangTactileButton photoBtn = buildCompactActionBtn(R.drawable.rw_design_ic_photo, R.string.rw_community_add_photo, this::openPhotoSourcePicker);
        LinearLayout.LayoutParams phLp = new LinearLayout.LayoutParams(0, -2, 1f);
        phLp.setMarginEnd(ui.dp(8));
        mediaActions.addView(photoBtn, phLp);

        JulangTactileButton stickerBtn = buildCompactActionBtn(R.drawable.rw_design_ic_gif_badge, R.string.rw_community_add_gif, this::openMascotStickerPicker);
        LinearLayout.LayoutParams stLp = new LinearLayout.LayoutParams(0, -2, 1f);
        mediaActions.addView(stickerBtn, stLp);
        formCard.addView(mediaActions);

        mediaPreviewRow = ui.row();
        mediaPreviewRow.setPadding(0, ui.dp(6), 0, ui.dp(2));
        formCard.addView(mediaPreviewRow);
        renderMediaPreviewRow();

        consent = new CheckBox(requireContext());
        applyPolicyCheckboxSpan(consent);
        consent.setTextColor(ui.tokens.ink);
        consent.setButtonTintList(ColorStateList.valueOf(ui.tokens.primary));
        consent.setMinHeight(ui.dp(48));
        LinearLayout.LayoutParams cbLp = new LinearLayout.LayoutParams(-1, -2);
        cbLp.topMargin = ui.dp(10);
        formCard.addView(consent, cbLp);
        subviewContainer.addView(formCard);

        if (initial != null) restoreDraft(initial);
        else job(() -> repo.draft(draftKey()), this::restoreDraft);

        TextWatcher watcher = new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                main.removeCallbacks(draftSaver);
                main.postDelayed(draftSaver, 500);
            }
            public void afterTextChanged(Editable e) {}
        };
        bodyField.addTextChangedListener(watcher);
        if (titleField != null) titleField.addTextChangedListener(watcher);
        ui.button(footer, R.string.rw_community_send, true, this::sendComposer);
    }

    private JulangTactileButton buildCompactActionBtn(int iconRes, int textRes, Runnable action) {
        JulangTactileButton b = new JulangTactileButton(requireContext());
        b.setButtonStyle(JulangTactileButton.Style.SECONDARY);
        String label = getString(textRes);
        if (label.contains(" / ")) {
            label = label.substring(0, label.indexOf(" / ")).trim();
        }
        b.setText(label);
        b.setLeadingIcon(iconRes, false);
        b.applyTokens(ui.tokens, ui.reducedMotion(), true, true, false, ui.fontScale());
        b.setOnClickListener(v -> action.run());
        return b;
    }

    private void applyPolicyCheckboxSpan(CheckBox box) {
        String full = getString(R.string.rw_community_policy);
        String linkWord = getString(R.string.rw_community_policy_link_word);
        int idx = full.toLowerCase(Locale.ROOT).indexOf(linkWord.toLowerCase(Locale.ROOT));
        if (idx < 0) {
            box.setText(full);
            return;
        }
        SpannableString ss = new SpannableString(full);
        ss.setSpan(new ClickableSpan() {
            @Override
            public void onClick(@NonNull View widget) {
                dialog()
                        .setTitle(R.string.rw_community_help)
                        .setMessage(R.string.rw_community_policy_text)
                        .setPositiveButton(android.R.string.ok, null)
                        .show();
            }

            @Override
            public void updateDrawState(@NonNull TextPaint ds) {
                ds.setColor(ui.tokens.primary);
                ds.setUnderlineText(true);
            }
        }, idx, idx + linkWord.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        box.setText(ss);
        box.setMovementMethod(LinkMovementMethod.getInstance());
    }

    private void openPhotoSourcePicker() {
        if (pendingMediaIds.size() >= 3) {
            JulangFeedback.showShort(this, getString(R.string.rw_community_attachments));
            return;
        }
        String[] choices = new String[]{
                getString(R.string.rw_community_camera),
                getString(R.string.rw_community_gallery)
        };
        dialog().setTitle(R.string.rw_community_add_photo)
                .setItems(choices, (d, which) -> {
                    if (which == 0) {
                        takePhotoLauncher.launch(null);
                    } else {
                        pickMediaLauncher.launch(new PickVisualMediaRequest.Builder()
                                .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE)
                                .build());
                    }
                })
                .setNegativeButton(R.string.rw_community_cancel, null)
                .show();
    }

    private void openMascotStickerPicker() {
        if (pendingMediaIds.size() >= 3) {
            JulangFeedback.showShort(this, getString(R.string.rw_community_attachments));
            return;
        }
        MascotAnimationState[] states = new MascotAnimationState[]{
                MascotAnimationState.WAVE,
                MascotAnimationState.AMAZED,
                MascotAnimationState.THINK,
                MascotAnimationState.SCOUTING_BINOCULARS,
                MascotAnimationState.CELEBRATE
        };
        LinearLayout container = ui.column();
        container.setPadding(ui.dp(16), ui.dp(10), ui.dp(16), ui.dp(10));
        LinearLayout row = ui.row();
        AlertDialog d = dialog().setTitle(R.string.rw_community_gif_tray_title)
                .setView(container)
                .setNegativeButton(R.string.rw_community_cancel, null)
                .create();
        for (MascotAnimationState st : states) {
            JulangMascotView mv = new JulangMascotView(requireContext());
            mv.setBaselineLoopState(st);
            mv.setFacingRight(true);
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(ui.dp(14));
            bg.setColor(ui.tokens.primaryContainer);
            mv.setBackground(bg);
            mv.setOnClickListener(v -> {
                d.dismiss();
                renderAndUploadMascotSticker(st);
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ui.dp(62), ui.dp(62));
            lp.setMarginEnd(ui.dp(8));
            row.addView(mv, lp);
        }
        container.addView(row);
        d.show();
    }

    private void renderAndUploadMascotSticker(MascotAnimationState state) {
        int w = 480;
        int h = 360;
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);
        Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        bgPaint.setColor(ui.tokens.primaryContainer);
        canvas.drawRoundRect(new RectF(0, 0, w, h), 32f, 32f, bgPaint);

        JulangMascotView offscreen = new JulangMascotView(requireContext());
        offscreen.setBaselineLoopState(state);
        offscreen.setFacingRight(true);
        offscreen.measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        offscreen.layout(0, 0, w, h);
        offscreen.draw(canvas);
        uploadBitmap(bmp);
    }

    private void uploadMediaUri(Uri uri) {
        if (pendingMediaIds.size() >= 3) return;
        JulangFeedback.showShort(this, getString(R.string.rw_community_uploading_photo));
        job(() -> {
            byte[] jpeg = CommunityMediaHelper.compressToSanitizedJpeg(requireContext(), uri);
            if (jpeg == null || jpeg.length == 0) {
                return new CommunityRepository.Result<CommunityModels.MediaUpload>("ERROR", "INVALID", null);
            }
            return repo.uploadImage("image/jpeg", jpeg);
        }, res -> onMediaUploaded(res));
    }

    private void uploadBitmap(Bitmap bmp) {
        if (pendingMediaIds.size() >= 3) {
            bmp.recycle();
            return;
        }
        JulangFeedback.showShort(this, getString(R.string.rw_community_uploading_photo));
        job(() -> {
            int maxDim = 1280;
            int w = bmp.getWidth();
            int h = bmp.getHeight();
            Bitmap scaled = bmp;
            if (w > maxDim || h > maxDim) {
                float s = Math.min((float) maxDim / w, (float) maxDim / h);
                scaled = Bitmap.createScaledBitmap(bmp, Math.max(1, Math.round(w * s)), Math.max(1, Math.round(h * s)), true);
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            scaled.compress(Bitmap.CompressFormat.JPEG, 84, out);
            if (scaled != bmp) scaled.recycle();
            bmp.recycle();
            return repo.uploadImage("image/jpeg", out.toByteArray());
        }, res -> onMediaUploaded(res));
    }

    private void onMediaUploaded(CommunityRepository.Result<CommunityModels.MediaUpload> res) {
        if (res.data != null && res.data.id != null) {
            pendingMediaIds.add(res.data.id);
            pendingMediaUrls.add(res.data.url != null ? res.data.url : "/api/v1/community/media/" + res.data.id);
            renderMediaPreviewRow();
            JulangFeedback.showSuccess(this, getString(R.string.rw_community_photo_attached));
            saveDraft();
        } else {
            JulangFeedback.showError(this, getString(R.string.rw_community_photo_failed));
        }
    }

    private void renderMediaPreviewRow() {
        if (mediaPreviewRow == null) return;
        mediaPreviewRow.removeAllViews();
        if (pendingMediaUrls.isEmpty()) {
            mediaPreviewRow.setVisibility(View.GONE);
            return;
        }
        mediaPreviewRow.setVisibility(View.VISIBLE);
        for (int i = 0; i < pendingMediaUrls.size(); i++) {
            final int idx = i;
            String url = pendingMediaUrls.get(i);
            FrameLayout box = new FrameLayout(requireContext());
            ImageView iv = new ImageView(requireContext());
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(ui.dp(12));
            bg.setColor(ui.tokens.surfaceElevated);
            iv.setBackground(bg);
            iv.setClipToOutline(true);
            CommunityMediaHelper.bindImage(iv, url, repo, worker);
            box.addView(iv, new FrameLayout.LayoutParams(ui.dp(84), ui.dp(84)));

            ImageButton rm = new ImageButton(requireContext());
            rm.setImageResource(R.drawable.rw_design_ic_close);
            rm.setColorFilter(ui.tokens.onError);
            GradientDrawable rmBg = new GradientDrawable();
            rmBg.setShape(GradientDrawable.OVAL);
            rmBg.setColor(ui.tokens.error);
            rm.setBackground(rmBg);
            rm.setContentDescription(getString(R.string.rw_community_photo_remove));
            rm.setOnClickListener(v -> {
                if (idx < pendingMediaIds.size()) pendingMediaIds.remove(idx);
                if (idx < pendingMediaUrls.size()) pendingMediaUrls.remove(idx);
                renderMediaPreviewRow();
                saveDraft();
            });
            FrameLayout.LayoutParams rmLp = new FrameLayout.LayoutParams(ui.dp(24), ui.dp(24), Gravity.TOP | Gravity.END);
            rmLp.setMargins(0, ui.dp(4), ui.dp(4), 0);
            box.addView(rm, rmLp);

            LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(ui.dp(84), ui.dp(84));
            bLp.setMarginEnd(ui.dp(8));
            mediaPreviewRow.addView(box, bLp);
        }
    }

    private void restoreDraft(String raw) {
        if (raw == null || bodyField == null) return;
        try {
            JsonObject o = JsonParser.parseString(raw).getAsJsonObject();
            if (o.has("body")) bodyField.setText(o.get("body").getAsString());
            if (titleField != null && o.has("title")) titleField.setText(o.get("title").getAsString());
            if (communityField != null) {
                if (o.has("communityName")) communityField.setText(o.get("communityName").getAsString());
                else if (o.has("community")) {
                    communityField.setText(CommunityRules.communityName(o.get("community").getAsString()));
                    selectScope(o.get("community").getAsString());
                }
                if (scopeField != null && o.has("scope")) {
                    select(scopeField, Arrays.asList(SCOPES).indexOf(o.get("scope").getAsString()));
                }
            }
            if (kindField != null && o.has("kind")) select(kindField, Arrays.asList(KINDS).indexOf(o.get("kind").getAsString()));
            if (visibilityField != null && o.has("visibility")) select(visibilityField, Arrays.asList(VISIBILITY).indexOf(o.get("visibility").getAsString()));
            if (o.has("placeIds")) {
                selectedPlaces.clear();
                for (JsonElement p : o.getAsJsonArray("placeIds")) {
                    if (selectedPlaces.size() < 3) selectedPlaces.add(ContractIds.requireValidId("place", p.getAsString()));
                }
                placeSelection();
            }
            if (o.has("mediaIds") && pendingMediaIds.isEmpty()) {
                for (JsonElement m : o.getAsJsonArray("mediaIds")) {
                    if (pendingMediaIds.size() < 3) {
                        String mid = ContractIds.requireValidId("media", m.getAsString());
                        pendingMediaIds.add(mid);
                        pendingMediaUrls.add("/api/v1/community/media/" + mid);
                    }
                }
                renderMediaPreviewRow();
            }
        } catch (RuntimeException e) {
            showError("INVALID_RESPONSE");
        }
    }

    private String draftJson() {
        JsonObject o = new JsonObject();
        if (bodyField != null) o.addProperty("body", bodyField.getText() == null ? "" : bodyField.getText().toString());
        if (titleField != null) o.addProperty("title", titleField.getText().toString());
        if (communityField != null) o.addProperty("communityName", communityField.getText().toString());
        if (scopeField != null) o.addProperty("scope", SCOPES[index(scopeField)]);
        if (kindField != null) o.addProperty("kind", KINDS[index(kindField)]);
        if (visibilityField != null) o.addProperty("visibility", VISIBILITY[index(visibilityField)]);
        o.add("placeIds", gson.toJsonTree(selectedPlaces));
        o.add("mediaIds", gson.toJsonTree(pendingMediaIds));
        return gson.toJson(o);
    }

    private void saveDraft() {
        if (bodyField == null || draftIdentity == null) return;
        String json = draftJson();
        String key = draftKey();
        CommunityRepository.Identity identity = draftIdentity;
        worker.execute(() -> repo.saveDraftFor(identity, key, json));
    }

    private void sendComposer() {
        try {
            if (!consent.isChecked()) {
                JulangFeedback.showError(this, getString(R.string.rw_community_policy_required));
                return;
            }
            final String activeThreadId = threadId;
            final boolean returnToDetail = editId != null || activeThreadId != null;
            JsonObject payload = JsonParser.parseString(draftJson()).getAsJsonObject();
            payload.addProperty("body", CommunityRules.text(payload.get("body").getAsString(), 4000));
            String method;
            String path;
            if (editId != null) {
                method = "PUT";
                path = "/content/" + editId;
                payload.remove("community");
                payload.remove("kind");
                payload.remove("visibility");
                payload.addProperty("revision", editRevision);
                if (titleField != null && titleField.getText().length() == 0) payload.remove("title");
            } else if (threadId != null) {
                method = "POST";
                path = "/threads/" + threadId + "/comments";
                payload.add("parentId", replyParent == null ? JsonNull.INSTANCE : new JsonPrimitive(replyParent));
            } else {
                method = "POST";
                path = "/threads";
                payload.addProperty("title", CommunityRules.text(payload.get("title").getAsString(), 160));
                String scope = payload.get("scope").getAsString();
                if ("place".equals(scope) && selectedPlaces.isEmpty()) throw new IllegalArgumentException("place");
                payload.addProperty("community", "place".equals(scope)
                        ? CommunityRules.placeCommunity(selectedPlaces.get(0))
                        : CommunityRules.communityId(scope, payload.get("communityName").getAsString()));
            }
            payload.remove("scope");
            payload.remove("communityName");

            final CommunityRepository.Identity identity = draftIdentity;
            String key = draftKey();
            notice.setVisibility(View.VISIBLE);
            notice.setText(R.string.rw_community_pending_notice);
            job(() -> {
                repo.queueFor(identity, "POST", "/policy", body("version", "community-v1"));
                repo.queueFor(identity, method, path, payload);
                repo.saveDraftFor(identity, key, "{}");
                repo.sync();
                return repo.pending().isEmpty();
            }, syncedAll -> {
                restoredDraft = null;
                replyParent = null;
                editId = null;
                pendingMediaIds.clear();
                pendingMediaUrls.clear();
                if (!Boolean.TRUE.equals(syncedAll)) {
                    threadId = null;
                    screen = "pending";
                    pending();
                } else if (returnToDetail) {
                    threadId = activeThreadId;
                    screen = "detail";
                    render();
                } else {
                    threadId = null;
                    screen = "feed";
                    render();
                }
            });
        } catch (RuntimeException e) {
            showError("VALIDATION_ERROR");
        }
    }

    private void placeSelection() {
        if (selectedPlaceViews == null) return;
        selectedPlaceViews.removeAllViews();
        for (String p : selectedPlaces) {
            TextView label = ui.text(R.string.rw_community_place_pending, 14, false);
            selectedPlaceViews.addView(label);
            job(() -> host.communityPlaces().findById(p), r -> label.setText(
                    r.getState() == AppResult.State.SUCCESS && allowedPlace(r.getData())
                            ? r.getData().getDisplayName()
                            : getString(R.string.rw_community_place_unavailable)));
        }
        if (!selectedPlaces.isEmpty()) {
            ui.button(selectedPlaceViews, R.string.rw_community_clear_places, false, () -> {
                selectedPlaces.clear();
                placeSelection();
            });
        }
    }

    private void placePicker(boolean filter) {
        LinearLayout box = ui.column();
        box.setPadding(ui.dp(20), ui.dp(12), ui.dp(20), ui.dp(12));
        EditText field = ui.input(box, R.string.rw_community_place_search, 100, false);
        LinearLayout results = ui.column();
        box.addView(results);
        AlertDialog dialog = dialog().setTitle(R.string.rw_community_place).setView(box)
                .setNegativeButton(R.string.rw_community_cancel, null).create();

        ui.button(box, R.string.rw_community_search, false, () -> {
            String q = field.getText().toString();
            job(() -> host.communityPlaces().search(q, 10), r -> {
                results.removeAllViews();
                if (!dialog.isShowing()) return;
                if (r.getData() == null || r.getData().isEmpty()) {
                    results.addView(ui.text(R.string.rw_community_place_unavailable, 15, false));
                    return;
                }
                for (PlaceRef p : r.getData().subList(0, Math.min(10, r.getData().size()))) {
                    if (allowedPlace(p)) {
                        ui.button(results, p.getDisplayName(), false, () -> {
                            if (filter) {
                                placeFilter = p.getPlaceId();
                                cursor = null;
                                dialog.dismiss();
                                feed();
                            } else {
                                if (selectedPlaces.size() < 3 && !selectedPlaces.contains(p.getPlaceId())) {
                                    selectedPlaces.add(p.getPlaceId());
                                }
                                placeSelection();
                                dialog.dismiss();
                            }
                        });
                    }
                }
            });
        });
        dialog.show();
    }

    private boolean allowedPlace(PlaceRef p) {
        return p != null && (!host.communityReleaseBuild() || !p.getProvenance().isFixture());
    }

    private void openPlace(String id) {
        job(() -> host.communityPlaces().findById(CommunityLinks.parsePlace(CommunityLinks.place(id))), r -> {
            if (r.getState() != AppResult.State.SUCCESS || !allowedPlace(r.getData()) || !id.equals(r.getData().getPlaceId())) {
                notice.setVisibility(View.VISIBLE);
                notice.setText(R.string.rw_community_place_unavailable);
                return;
            }
            PlaceRef p = r.getData();
            dialog().setTitle(p.getDisplayName()).setItems(new String[]{
                    getString(R.string.rw_community_open_place, p.getDisplayName()),
                    getString(R.string.rw_community_reviews),
                    getString(R.string.rw_community_route)
            }, (d, n) -> host.communityOpenPlace(p, new String[]{"DETAIL", "REVIEWS", "ROUTE"}[n])).show();
        });
    }

    private void filters() {
        LinearLayout box = ui.column();
        box.setPadding(ui.dp(20), 0, ui.dp(20), 0);
        EditText room = ui.input(box, R.string.rw_community_community, 64, false);
        room.setText(community.isEmpty() ? "" : CommunityRules.communityName(community));
        RadioGroup scopes = choices(box, R.string.rw_community_scope, R.array.rw_community_scopes);
        for (int i = 0; i < SCOPES.length; i++) if (community.startsWith(SCOPES[i] + "_")) select(scopes, i);
        RadioGroup types = choices(box, R.string.rw_community_type, R.array.rw_community_kinds);
        if (!kind.isEmpty()) select(types, Arrays.asList(KINDS).indexOf(kind));
        RadioGroup orders = choices(box, R.string.rw_community_order, R.array.rw_community_orders);
        int curOrderIdx = Math.max(0, Arrays.asList(SORT_ORDERS).indexOf(order));
        select(orders, curOrderIdx);
        ScrollView sc = new ScrollView(requireContext());
        sc.addView(box);

        dialog().setTitle(R.string.rw_community_filters).setView(sc).setPositiveButton(R.string.rw_community_apply, (d, n) -> {
            try {
                String name = room.getText().toString().trim();
                community = name.isEmpty() ? "" : index(scopes) == 3
                        ? (placeFilter == null ? "" : CommunityRules.placeCommunity(placeFilter))
                        : CommunityRules.communityId(SCOPES[index(scopes)], name);
            } catch (IllegalArgumentException e) {
                showError("VALIDATION_ERROR");
                return;
            }
            kind = KINDS[index(types)];
            int ordIdx = index(orders);
            order = (ordIdx >= 0 && ordIdx < SORT_ORDERS.length) ? SORT_ORDERS[ordIdx] : "NEWEST";
            cursor = null;
            feed();
        }).setNeutralButton(R.string.rw_community_all, (d, n) -> {
            community = "";
            kind = "";
            placeFilter = null;
            cursor = null;
            feed();
        }).setNegativeButton(R.string.rw_community_place, (d, n) -> placePicker(true)).show();
    }

    private RadioGroup choices(LinearLayout parent, int label, int array) {
        parent.addView(ui.text(label, 14, true));
        RadioGroup group = new RadioGroup(requireContext());
        for (String s : getResources().getStringArray(array)) {
            RadioButton b = new RadioButton(requireContext());
            b.setId(View.generateViewId());
            b.setText(s);
            b.setTextColor(ui.tokens.ink);
            b.setButtonTintList(ColorStateList.valueOf(ui.tokens.primary));
            b.setMinHeight(ui.dp(48));
            group.addView(b);
        }
        parent.addView(group);
        select(group, 0);
        return group;
    }

    private int index(RadioGroup group) {
        for (int i = 0; i < group.getChildCount(); i++) {
            if (group.getChildAt(i).getId() == group.getCheckedRadioButtonId()) return i;
        }
        return 0;
    }

    private void select(RadioGroup group, int index) {
        if (index >= 0 && index < group.getChildCount()) group.check(group.getChildAt(index).getId());
    }

    private void mutate(String method, String path, JsonObject payload, Runnable success) {
        CommunityRepository.Identity identity = repo.current();
        if (identity == null) {
            host.communitySignIn();
            return;
        }
        job(() -> {
            repo.queueFor(identity, method, path, payload);
            repo.sync();
            return repo.pending().isEmpty();
        }, synced -> {
            if (synced) success.run();
            else {
                screen = "pending";
                pending();
            }
        });
    }

    private void pending() {
        configureHeader(R.string.rw_community_outbox, false);
        job(repo::pending, items -> {
            if (items.isEmpty()) {
                LinearLayout okCard = ui.card(ui.tokens.surface);
                okCard.addView(ui.text(R.string.rw_community_no_pending, 15, false));
                subviewContainer.addView(okCard);
                return;
            }
            for (CommunityModels.Pending p : items) {
                LinearLayout pCard = ui.card(ui.tokens.surface);
                int label = "REJECTED".equals(p.state) ? R.string.rw_community_rejected
                        : "AUTH_REQUIRED".equals(p.state) ? R.string.rw_community_auth_required
                        : R.string.rw_community_pending;
                pCard.addView(ui.text(label, 15, true));
                try {
                    JsonObject payload = JsonParser.parseString(p.json).getAsJsonObject();
                    if (payload.has("body")) pCard.addView(ui.text(payload.get("body").getAsString(), 15, false));
                } catch (RuntimeException e) {
                    showError("INVALID_RESPONSE");
                }
                LinearLayout pActions = ui.row();
                pActions.addView(ui.chip(getString(R.string.rw_community_copy_draft), false, () -> copyPending(p)));
                TextView discard = ui.chip(getString(R.string.rw_community_discard), false, () -> job(() -> {
                    repo.discard(p.operationId);
                    return true;
                }, x -> pending()));
                LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(-2, -2);
                dLp.setMarginStart(ui.dp(8));
                pActions.addView(discard, dLp);
                pCard.addView(pActions);

                LinearLayout.LayoutParams pcLp = new LinearLayout.LayoutParams(-1, -2);
                pcLp.topMargin = ui.dp(8);
                subviewContainer.addView(pCard, pcLp);
            }
        });
        ui.button(footer, R.string.rw_community_sync, true, () -> job(() -> {
            repo.resumeAfterLogin();
            repo.sync();
            return true;
        }, x -> pending()));
    }

    private void copyPending(CommunityModels.Pending p) {
        try {
            JsonObject b = JsonParser.parseString(p.json).getAsJsonObject();
            if (!b.has("body")) {
                showError("VALIDATION_ERROR");
                return;
            }
            String copy = b.get("body").getAsString();
            if (p.path.startsWith("/content/") && ("PATCH".equals(p.method) || "PUT".equals(p.method))) {
                String id = p.path.split("/")[2];
                job(() -> repo.detail(id), r -> {
                    if (r.data != null) openComposer(r.data, null, copy);
                    else showError(r.code);
                });
            } else {
                threadId = p.path.contains("/comments") ? p.path.split("/")[2] : null;
                openComposer(null, b.has("parentId") && !b.get("parentId").isJsonNull()
                        ? b.get("parentId").getAsString() : null, copy);
                restoreDraft(p.json);
            }
        } catch (RuntimeException e) {
            showError("INVALID_RESPONSE");
        }
    }

    private void report(String id) {
        LinearLayout box = ui.column();
        box.setPadding(ui.dp(16), ui.dp(8), ui.dp(16), 0);
        RadioGroup reasons = choices(box, R.string.rw_community_report, R.array.rw_community_reports);
        EditText note = ui.input(box, R.string.rw_community_report_hint, 500, true);
        dialog().setTitle(R.string.rw_community_report).setView(box).setPositiveButton(R.string.rw_community_confirm, (d, n) -> {
            JsonObject b = body("reason", new String[]{"SPAM", "HARASSMENT", "UNSAFE", "OTHER"}[index(reasons)]);
            b.addProperty("note", note.getText().toString());
            mutate("POST", "/content/" + id + "/reports", b, () -> {
                notice.setVisibility(View.VISIBLE);
                notice.setText(R.string.rw_community_report_sent);
            });
        }).setNegativeButton(R.string.rw_community_cancel, null).show();
    }

    private void moderation() {
        configureHeader(R.string.rw_community_moderation, false);
        job(() -> repo.moderation(moderationCursor), r -> {
            state(r.state, r.code);
            if (r.data == null) return;
            JsonArray items = r.data.getAsJsonObject().getAsJsonArray("items");
            if (items.isEmpty()) {
                LinearLayout empty = ui.card(ui.tokens.surface);
                empty.addView(ui.text(R.string.rw_community_mod_empty, 15, false));
                subviewContainer.addView(empty);
            }
            for (JsonElement e : items) {
                JsonObject o = e.getAsJsonObject();
                String id = o.get("id").getAsString();
                LinearLayout mCard = ui.card(ui.tokens.surface);
                mCard.addView(ui.text(o.get("title").getAsString(), 18, true));
                mCard.addView(ui.text(o.get("body").getAsString(), 15, false));
                for (String field : new String[]{"reports", "appeals"}) {
                    if (o.has(field)) {
                        for (JsonElement note : o.getAsJsonArray(field)) {
                            mCard.addView(ui.text(note.getAsJsonObject().get("note").getAsString(), 13, false));
                        }
                    }
                }
                LinearLayout actRow = ui.row();
                for (String action : new String[]{"HIDE", "RESTORE", "APPROVE"}) {
                    int labelRes = "HIDE".equals(action) ? R.string.rw_community_hide
                            : "RESTORE".equals(action) ? R.string.rw_community_restore
                            : R.string.rw_community_approve;
                    TextView aBtn = ui.chip(getString(labelRes), false, () -> askText(R.string.rw_community_mod_reason, note -> {
                        JsonObject b = body("action", action);
                        b.addProperty("reason", note);
                        mutate("POST", "/content/" + id + "/moderation", b, this::moderation);
                    }));
                    LinearLayout.LayoutParams aLp = new LinearLayout.LayoutParams(-2, -2);
                    aLp.setMarginEnd(ui.dp(6));
                    actRow.addView(aBtn, aLp);
                }
                mCard.addView(actRow);
                LinearLayout.LayoutParams mcLp = new LinearLayout.LayoutParams(-1, -2);
                mcLp.topMargin = ui.dp(8);
                subviewContainer.addView(mCard, mcLp);
            }
            nextPage(r.data.getAsJsonObject(), v -> {
                moderationCursor = v;
                moderation();
            });
        });
    }

    private void owned() {
        statusTarget = null;
        configureHeader(R.string.rw_community_status, false);
        job(() -> repo.owned(ownedCursor), r -> {
            state(r.state, r.code);
            if (r.data == null) return;
            for (JsonElement e : r.data.getAsJsonObject().getAsJsonArray("items")) {
                JsonObject o = e.getAsJsonObject();
                ui.button(subviewContainer, o.get("title").getAsString(), false, () -> status(o.get("id").getAsString()));
            }
            nextPage(r.data.getAsJsonObject(), v -> {
                ownedCursor = v;
                owned();
            });
        });
    }

    private void status(String id) {
        statusTarget = id;
        screen = "status";
        configureHeader(R.string.rw_community_status, false);
        job(() -> repo.status(id), r -> {
            state(r.state, r.code);
            if (r.data == null) return;
            JsonObject o = r.data.getAsJsonObject();
            String stateVal = o.get("state").getAsString();
            LinearLayout sCard = ui.card(ui.tokens.surface);
            sCard.addView(ui.text("HIDDEN".equals(stateVal) ? R.string.rw_community_hidden
                    : "PENDING".equals(o.get("approval").getAsString()) ? R.string.rw_community_approval_pending
                    : R.string.rw_community_active, 17, true));
            for (JsonElement e : o.getAsJsonArray("decisions")) {
                sCard.addView(ui.text(e.getAsJsonObject().get("reason").getAsString(), 15, false));
            }
            subviewContainer.addView(sCard);
            ui.button(subviewContainer, R.string.rw_community_appeal, false,
                    () -> askText(R.string.rw_community_appeal_hint,
                            note -> mutate("POST", "/content/" + id + "/appeals", body("note", note), () -> status(id))));
        });
    }

    private void blocked() {
        configureHeader(R.string.rw_community_unblock, false);
        job(() -> repo.blocked(blockedCursor), r -> {
            state(r.state, r.code);
            if (r.data == null) return;
            for (JsonElement e : r.data.getAsJsonObject().getAsJsonArray("items")) {
                JsonObject obj = e.getAsJsonObject();
                String id = obj.get("target").getAsString();
                String name = (obj.has("displayName") && !obj.get("displayName").isJsonNull())
                        ? obj.get("displayName").getAsString()
                        : getString(R.string.rw_community_member);
                ui.button(subviewContainer, getString(R.string.rw_community_unblock) + " · " + name, false,
                        () -> mutate("PUT", "/accounts/" + id + "/block", body("blocked", false), this::blocked));
            }
            nextPage(r.data.getAsJsonObject(), v -> {
                blockedCursor = v;
                blocked();
            });
        });
    }

    private void nextPage(JsonObject page, Consumer<String> open) {
        if (page.has("nextCursor") && !page.get("nextCursor").isJsonNull()) {
            ui.button(subviewContainer, R.string.rw_community_next, false, () -> open.accept(page.get("nextCursor").getAsString()));
        }
    }

    private void askText(int label, Consumer<String> result) {
        LinearLayout box = ui.column();
        box.setPadding(ui.dp(16), ui.dp(8), ui.dp(16), 0);
        EditText field = ui.input(box, label, 500, true);
        dialog().setTitle(label).setView(box).setPositiveButton(R.string.rw_community_confirm, (d, n) -> {
            try {
                result.accept(CommunityRules.text(field.getText().toString(), 500));
            } catch (IllegalArgumentException e) {
                showError("VALIDATION_ERROR");
            }
        }).setNegativeButton(R.string.rw_community_cancel, null).show();
    }

    private AlertDialog.Builder dialog() {
        return new AlertDialog.Builder(requireContext()) {
            @Override
            public AlertDialog create() {
                AlertDialog d = super.create();
                dialogs.add(d);
                d.setOnDismissListener(x -> dialogs.remove(d));
                return d;
            }
        };
    }

    private void dismissDialogs() {
        for (AlertDialog d : new ArrayList<>(dialogs)) d.dismiss();
        dialogs.clear();
    }

    private void confirm(int text, Runnable action) {
        dialog().setMessage(text)
                .setPositiveButton(R.string.rw_community_confirm, (d, n) -> action.run())
                .setNegativeButton(R.string.rw_community_cancel, null)
                .show();
    }

    private void state(String stateVal, String code) {
        if ("STALE".equals(stateVal)) {
            notice.setVisibility(View.VISIBLE);
            notice.setText(R.string.rw_community_stale);
        } else if ("OFFLINE".equals(stateVal)) {
            notice.setVisibility(View.VISIBLE);
            notice.setText(R.string.rw_community_offline);
        } else if ("SUCCESS".equals(stateVal)) {
            notice.setVisibility(View.GONE);
            notice.setText("");
        } else {
            showError(code);
        }
    }

    private void showError(String code) {
        if (notice == null) return;
        notice.setVisibility(View.VISIBLE);
        notice.setText("OUTBOX_FULL".equals(code) ? R.string.rw_community_outbox_full
                : "UNAUTHORIZED".equals(code) ? R.string.rw_community_auth_required
                : "CONFLICT".equals(code) ? R.string.rw_community_conflict
                : "FORBIDDEN".equals(code) ? R.string.rw_community_forbidden
                : "RATE_LIMITED".equals(code) ? R.string.rw_community_limited
                : "VALIDATION_ERROR".equals(code) ? R.string.rw_community_invalid
                : R.string.rw_community_error);
    }

    private JsonObject body(String key, Object value) {
        JsonObject o = new JsonObject();
        if (value instanceof Number) o.addProperty(key, (Number) value);
        else if (value instanceof Boolean) o.addProperty(key, (Boolean) value);
        else o.addProperty(key, String.valueOf(value));
        return o;
    }

    /** Called by shell only after parsing a typed SourceRef route. Detail load reauthorizes it. */
    public void openSource(String uri) {
        String[] ids = CommunityLinks.parseThread(uri);
        threadId = ids[0];
        focusedComment = ids[1];
        screen = "detail";
        if (root != null) detail();
    }
}
