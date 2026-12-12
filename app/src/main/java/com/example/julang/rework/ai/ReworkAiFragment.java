package com.example.julang.rework.ai;

import android.app.ActivityManager;
import android.app.AlertDialog;
import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.julang.BuildConfig;
import com.example.julang.rework.auth.AuthSessionManager;
import com.example.julang.JulangApplication;
import com.example.julang.R;
import com.example.julang.data.AppPrefs;
import com.example.julang.rework.core.contracts.AccountRef;
import com.example.julang.rework.core.contracts.MascotEvent;
import com.example.julang.rework.core.contracts.PreferencesContract;
import com.example.julang.rework.core.contracts.SourceRef;
import com.example.julang.rework.design.JulangFeedback;
import com.example.julang.rework.design.JulangThemeResolver;
import com.example.julang.rework.design.JulangTokens;
import com.example.julang.rework.mascot.CompanionAiSessionBridge;
import com.example.julang.rework.mascot.JulangMascotView;
import com.example.julang.rework.places.CanonicalPlaceRepository;
import com.example.julang.rework.sensors.JulangVoiceSearchHelper;
import com.example.julang.rework.settings.AccessibilityEffectApplier;
import com.example.julang.rework.settings.JulangPreferencesStore;
import com.example.julang.rework.shell.ReworkDeepLink;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Grounded Bahasa Indonesia AI assistant screen sharing the single W02 CompanionAiSessionBridge
 * session, real JulangMascotView reactions, accessible source navigation, and explicit
 * progressive-disclosure privacy & capability controls ([AI001]-[AI026]).
 */
public class ReworkAiFragment extends Fragment
        implements JulangAiSessionController.Observer, AiConversationAdapter.Listener {

    public interface AiHost {
        AccountRef currentAccount();
        JulangPreferencesStore preferencesStore();
        CanonicalPlaceRepository placeRepository();
        CompanionAiSessionBridge companionBridge();
        List<SourceRef> additionalAuthorizedSources();
        default List<SourceRef> additionalAuthorizedSources(String query) {
            return additionalAuthorizedSources();
        }
        void openDeepLink(ReworkDeepLink deepLink);
        void openPhotoRecognition();
        void openCommunityDraft(AiModels.ForumDraftSuggestion draft);
    }

    private static final String STATE_SNAPSHOT_JSON = "rw_ai_snapshot_json";
    private static final String ARG_PROMPT_SEED = "rw_ai_prompt_seed";

    private JulangTokens tokens;
    private AccessibilityEffectApplier.AppliedProfile profile;
    private JulangPreferencesStore prefsStore;
    private JulangAiSessionController controller;
    private AiConversationAdapter adapter;
    private ExecutorService executor;
    private List<SourceRef> cachedCorpus = Collections.emptyList();

    private JulangMascotView mascotView;
    private View statusRow;
    private TextView statusTv;
    private View emptyCard;
    private TextView emptyTitleTv;
    private TextView emptyBodyTv;
    private EditText queryInput;
    private ImageButton micBtn;
    private ImageButton sendBtn;
    private RecyclerView turnsRecycler;
    private AlertDialog activeDialog;

    private final Handler uiHandler = new Handler(Looper.getMainLooper());
    private AuthSessionManager observedSessionManager;
    private final PreferencesContract.PreferenceObserver preferenceObserver = snapshot -> {
        if (controller != null) controller.updatePreferences(snapshot);
    };
    private final AuthSessionManager.SessionObserver sessionObserver = session -> {
        if (controller != null) {
            controller.switchAccount(session.getAccountRef());
            controller.updatePreferences(prefsStore.snapshot());
        }
    };
    private TypewriterHintController hintController;
    private JulangVoiceSearchHelper voiceHelper;
    private String pendingQueryText = null;
    private long pendingStartedUptimeMs = 0L;
    private JulangAiSessionController.State deferredState = null;
    private Runnable deliverReplyTask = null;

    public static ReworkAiFragment newInstance(@Nullable String promptSeed) {
        ReworkAiFragment fragment = new ReworkAiFragment();
        if (promptSeed != null && !promptSeed.trim().isEmpty()) {
            Bundle args = new Bundle();
            args.putString(ARG_PROMPT_SEED, promptSeed);
            fragment.setArguments(args);
        }
        return fragment;
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        voiceHelper = new JulangVoiceSearchHelper(this);
    }

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState) {
        Context ctx = requireContext();
        AiHost host = getActivity() instanceof AiHost ? (AiHost) getActivity() : null;

        AccountRef account = host != null && host.currentAccount() != null
                ? host.currentAccount()
                : AccountRef.guest();
        prefsStore = host != null
                ? host.preferencesStore()
                : JulangPreferencesStore.create(ctx, account.getUserId());
        PreferencesContract.PreferencesSnapshot snap = prefsStore.snapshot();
        tokens = JulangThemeResolver.resolve(ctx, snap);
        float animScale = android.provider.Settings.Global.getFloat(
                ctx.getContentResolver(),
                android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
                1f);
        profile = AccessibilityEffectApplier.compute(snap, animScale);
        CompanionAiSessionBridge bridge = host != null && host.companionBridge() != null
                ? host.companionBridge()
                : new CompanionAiSessionBridge();
        CanonicalPlaceRepository repo = loadPlaceRepo(ctx, host);
        cachedCorpus = LocalCatalogSourceAdapter.buildCatalogSources(repo, 0L);

        ActivityManager am = (ActivityManager) ctx.getSystemService(Context.ACTIVITY_SERVICE);
        ActivityManager.MemoryInfo memInfo = new ActivityManager.MemoryInfo();
        long totalRam = 2L * 1024L * 1024L * 1024L;
        boolean lowRam = false;
        if (am != null) {
            am.getMemoryInfo(memInfo);
            if (memInfo.totalMem > 0L) {
                totalRam = memInfo.totalMem;
            }
            lowRam = am.isLowRamDevice();
        }
        AiModels.CapabilityTier capTier = LocalCapabilityEvaluator.evaluate(
                totalRam,
                Runtime.getRuntime().maxMemory(),
                lowRam,
                Arrays.asList(Build.SUPPORTED_ABIS));

        controller = new JulangAiSessionController(
                bridge,
                account,
                snap,
                capTier,
                new RetrievalOnlyGroundedProvider(),
                System::currentTimeMillis
        );
        if (ctx.getApplicationContext() instanceof JulangApplication) {
            JulangApplication app = (JulangApplication) ctx.getApplicationContext();
            String geminiKey = AppPrefs.getGeminiKey(ctx);
            if (geminiKey == null || geminiKey.trim().isEmpty()) {
                geminiKey = BuildConfig.GEMINI_API_KEY == null ? "" : BuildConfig.GEMINI_API_KEY.trim();
            }
            observedSessionManager = app.getSessionManager();
            controller.setRemoteProvider(new RemoteBackendAiProvider(
                    app.getEndpointConfig(),
                    app.getSessionManager(),
                    geminiKey));
        }
        if (savedInstanceState != null) {
            controller.restoreSnapshotJson(savedInstanceState.getString(STATE_SNAPSHOT_JSON), account);
        }

        executor = Executors.newSingleThreadExecutor();

        View root = inflater.inflate(R.layout.rw_ai_fragment, container, false);
        root.setBackgroundColor(tokens.canvas);
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.ime());
            v.setPadding(dp(20), dp(12) + bars.top, dp(20), dp(14) + bars.bottom);
            return insets;
        });

        mascotView = root.findViewById(R.id.rw_ai_mascot);
        mascotView.setBustCropMode(true);
        mascotView.setFacingRight(true);

        TextView subtitleTv = root.findViewById(R.id.rw_ai_subtitle_tv);
        subtitleTv.setTextColor(tokens.inkMuted);

        ImageButton privacyBtn = root.findViewById(R.id.rw_ai_privacy_btn);
        privacyBtn.setColorFilter(tokens.inkMuted);
        privacyBtn.setOnClickListener(v -> showSettingsDialog());

        LinearLayout chipsRow = root.findViewById(R.id.rw_ai_chips_row);
        addPromptChip(chipsRow, getString(R.string.rw_ai_chip_borobudur));
        addPromptChip(chipsRow, getString(R.string.rw_ai_chip_tirta));
        addPromptChip(chipsRow, getString(R.string.rw_ai_chip_keraton));
        addActionChip(chipsRow, getString(R.string.rw_ai_photo_btn), () -> {
            if (host != null) host.openPhotoRecognition();
        });

        statusRow = root.findViewById(R.id.rw_ai_status_row);
        statusTv = root.findViewById(R.id.rw_ai_status_tv);
        styleCard(statusRow);
        statusTv.setTextColor(tokens.ink);
        TextView cancelBtn = root.findViewById(R.id.rw_ai_cancel_btn);
        cancelBtn.setTextColor(tokens.primary);
        cancelBtn.setOnClickListener(v -> controller.cancelInFlight());

        emptyCard = root.findViewById(R.id.rw_ai_empty_card);
        emptyTitleTv = root.findViewById(R.id.rw_ai_empty_title);
        emptyBodyTv = root.findViewById(R.id.rw_ai_empty_body);
        styleCard(emptyCard);
        emptyTitleTv.setTextColor(tokens.ink);
        emptyBodyTv.setTextColor(tokens.inkMuted);

        turnsRecycler = root.findViewById(R.id.rw_ai_turns_recycler);
        adapter = new AiConversationAdapter(tokens, profile.reducedMotionEffective, profile.fontScaleMultiplier, this);
        turnsRecycler.setLayoutManager(new LinearLayoutManager(ctx));
        turnsRecycler.setAdapter(adapter);

        LinearLayout composerBox = root.findViewById(R.id.rw_ai_composer_box);
        GradientDrawable compBg = new GradientDrawable();
        compBg.setColor(tokens.surface);
        compBg.setCornerRadius(dp(22));
        compBg.setStroke(dp(Math.max(1, tokens.outlineStrokeDp)), tokens.outline);
        composerBox.setBackground(compBg);

        micBtn = root.findViewById(R.id.rw_ai_mic_btn);
        micBtn.setColorFilter(tokens.primary);
        micBtn.setOnClickListener(v -> {
            if (voiceHelper != null) {
                voiceHelper.startVoiceInput(text -> {
                    if (queryInput != null) {
                        queryInput.setText(text);
                        submitCurrentInput();
                    }
                });
            }
        });

        queryInput = root.findViewById(R.id.rw_ai_query_input);
        queryInput.setTextColor(tokens.ink);
        queryInput.setHintTextColor(tokens.inkMuted);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            queryInput.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        }
        hintController = new TypewriterHintController(
                queryInput,
                Arrays.asList(
                        "Tanyakan sejarah Candi Borobudur…",
                        "Tanyakan rute ke Candi Prambanan…",
                        "Tanyakan etika wisata budaya…",
                        "Tanyakan cerita Keraton Yogyakarta…"
                ),
                profile.reducedMotionEffective);
        queryInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEND) {
                submitCurrentInput();
                return true;
            }
            return false;
        });

        sendBtn = root.findViewById(R.id.rw_ai_send_btn);
        GradientDrawable sendBg = new GradientDrawable();
        sendBg.setShape(GradientDrawable.OVAL);
        sendBg.setColor(tokens.primary);
        sendBtn.setBackground(sendBg);
        sendBtn.setColorFilter(tokens.onPrimary);
        sendBtn.setOnClickListener(v -> submitCurrentInput());

        prefsStore.addObserver(preferenceObserver);
        if (observedSessionManager != null) observedSessionManager.addObserver(sessionObserver);
        controller.addObserver(this);
        onMascotEvent(new MascotEvent(
                MascotEvent.Type.WELCOME, 15, MascotEvent.InterruptPolicy.DROP_IF_BUSY, profile.reducedMotionEffective, null));

        if (savedInstanceState == null && getArguments() != null) {
            String seed = getArguments().getString(ARG_PROMPT_SEED);
            if (seed != null && !seed.trim().isEmpty()) {
                queryInput.setText(seed);
                submitCurrentInput();
            }
        }

        return root;
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        if (controller != null) {
            outState.putString(STATE_SNAPSHOT_JSON, controller.saveSnapshotJson());
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        if (hintController != null) {
            hintController.start();
        }
    }

    @Override
    public void onPause() {
        if (hintController != null) {
            hintController.stop();
        }
        super.onPause();
    }

    @Override
    public void onDestroyView() {
        if (hintController != null) {
            hintController.stop();
            hintController = null;
        }
        if (deliverReplyTask != null) {
            uiHandler.removeCallbacks(deliverReplyTask);
            deliverReplyTask = null;
        }
        if (prefsStore != null) prefsStore.removeObserver(preferenceObserver);
        if (observedSessionManager != null) {
            observedSessionManager.removeObserver(sessionObserver);
            observedSessionManager = null;
        }
        if (controller != null) {
            controller.cancelInFlight();
            controller.removeObserver(this);
        }
        if (executor != null) {
            executor.shutdownNow();
            executor = null;
        }
        if (activeDialog != null) {
            activeDialog.dismiss();
            activeDialog = null;
        }
        if (voiceHelper != null) {
            voiceHelper.release();
        }
        super.onDestroyView();
    }

    @Override
    public void onStateChanged(JulangAiSessionController.State snapshot) {
        if (getView() == null) return;
        getView().post(() -> {
            if (getView() == null || !snapshot.sessionId.equals(controller.getState().sessionId)) return;
            adapter.updateTheme(tokens, profile.reducedMotionEffective, profile.fontScaleMultiplier);

            if (!snapshot.busy && pendingQueryText != null && !profile.reducedMotionEffective) {
                long elapsed = SystemClock.uptimeMillis() - pendingStartedUptimeMs;
                long remain = 560L - elapsed;
                if (remain > 40L) {
                    deferredState = snapshot;
                    if (deliverReplyTask != null) {
                        uiHandler.removeCallbacks(deliverReplyTask);
                    }
                    deliverReplyTask = () -> {
                        pendingQueryText = null;
                        if (deferredState != null && getView() != null) {
                            applySnapshotToUi(deferredState);
                            deferredState = null;
                        }
                    };
                    uiHandler.postDelayed(deliverReplyTask, remain);
                    applySnapshotToUi(snapshot);
                    return;
                }
            }

            if (!snapshot.busy) {
                pendingQueryText = null;
            }
            applySnapshotToUi(snapshot);
        });
    }

    private void applySnapshotToUi(JulangAiSessionController.State snapshot) {
        boolean typingNow = snapshot.busy || (pendingQueryText != null && deferredState != null);
        adapter.submitConversation(snapshot.turns, pendingQueryText, typingNow);

        boolean showEmpty = (snapshot.turns.isEmpty() && !typingNow) || !snapshot.aiEnabled;
        emptyCard.setVisibility(showEmpty ? View.VISIBLE : View.GONE);
        if (!snapshot.aiEnabled) {
            emptyTitleTv.setText(R.string.rw_ai_off_title);
            emptyBodyTv.setText(R.string.rw_ai_off_body);
        } else {
            emptyTitleTv.setText(R.string.rw_ai_welcome_title);
            emptyBodyTv.setText(R.string.rw_ai_welcome_body);
        }

        if (snapshot.lastError != null && !snapshot.lastError.isEmpty()) {
            statusRow.setVisibility(View.VISIBLE);
            statusTv.setText(snapshot.lastError);
            sendBtn.setEnabled(true);
        } else {
            statusRow.setVisibility(View.GONE);
            sendBtn.setEnabled(!typingNow);
        }

        if (adapter.getItemCount() > 0) {
            turnsRecycler.smoothScrollToPosition(adapter.getItemCount() - 1);
        }
    }

    @Override
    public void onMascotEvent(MascotEvent event) {
        if (mascotView != null && event != null) {
            mascotView.post(() -> {
                if (mascotView != null) mascotView.dispatchMascotEvent(event);
            });
        }
    }

    @Override
    public void onOpenSource(AiModels.AiSourceCard source) {
        String rawLink = source.canonicalLink;
        if (rawLink != null && rawLink.startsWith("julang://community/thread/")) {
            String rest = rawLink.substring("julang://community/thread/".length());
            int slash = rest.indexOf('/');
            if (slash > 0) {
                rawLink = "julang://community/thread/" + rest.substring(0, slash);
            }
        }
        String safe = PromptInjectionGuard.safeDeepLinkOrNull(rawLink);
        if (safe == null) return;
        AiHost host = getActivity() instanceof AiHost ? (AiHost) getActivity() : null;
        if (host != null) {
            host.openDeepLink(ReworkDeepLink.parse(safe));
        }
    }

    @Override
    public void onOpenForumDraft(AiModels.ForumDraftSuggestion draft) {
        AiHost host = getActivity() instanceof AiHost ? (AiHost) getActivity() : null;
        if (host != null && draft != null) {
            host.openCommunityDraft(draft);
        }
    }

    private void submitCurrentInput() {
        String q = queryInput == null ? "" : queryInput.getText().toString().trim();
        if (q.isEmpty() || executor == null || controller == null) return;
        if (!controller.getState().aiEnabled) {
            controller.submitQuery(q, Collections.emptyList(), Collections.emptySet(), Collections.emptySet(), false);
            return;
        }
        queryInput.setText("");
        pendingQueryText = q;
        pendingStartedUptimeMs = SystemClock.uptimeMillis();
        deferredState = null;
        if (deliverReplyTask != null) {
            uiHandler.removeCallbacks(deliverReplyTask);
            deliverReplyTask = null;
        }
        if (adapter != null && controller != null) {
            emptyCard.setVisibility(View.GONE);
            adapter.submitConversation(controller.getState().turns, pendingQueryText, true);
            if (adapter.getItemCount() > 0) {
                turnsRecycler.smoothScrollToPosition(adapter.getItemCount() - 1);
            }
            sendBtn.setEnabled(false);
        }
        boolean remoteAllowed = prefsStore != null && prefsStore.snapshot().remoteAiConsent;
        final AiHost bgHost = getActivity() instanceof AiHost ? (AiHost) getActivity() : null;
        final List<SourceRef> baseCorpus = cachedCorpus;
        final JulangAiSessionController queryController = controller;
        final String querySessionId = queryController.getState().sessionId;
        executor.execute(() -> {
            JulangAiSessionController.State queuedState = queryController.getState();
            if (!queuedState.aiEnabled || !querySessionId.equals(queuedState.sessionId)) return;
            List<SourceRef> fullCorpus = new java.util.ArrayList<>(baseCorpus);
            if (bgHost != null) {
                try {
                    List<SourceRef> extra = bgHost.additionalAuthorizedSources(q);
                    if (extra != null && !extra.isEmpty()) {
                        fullCorpus.addAll(extra);
                    }
                } catch (Exception ignored) {
                    // Best-effort community enrichment
                }
            }
            queryController.submitQueryForSession(
                    querySessionId, q, fullCorpus, Collections.emptySet(), Collections.emptySet(), remoteAllowed);
        });
    }

    private void addPromptChip(LinearLayout row, String label) {
        addActionChip(row, label, () -> {
            if (queryInput != null) {
                queryInput.setText(label);
                submitCurrentInput();
            }
        });
    }

    private void addActionChip(LinearLayout row, String label, Runnable action) {
        TextView chip = new TextView(requireContext());
        chip.setText(label);
        chip.setTextColor(tokens.primary);
        chip.setMinHeight(dp(48));
        chip.setGravity(android.view.Gravity.CENTER_VERTICAL);
        chip.setPadding(dp(14), dp(8), dp(14), dp(8));
        stylePill(chip, false);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.setMarginEnd(dp(8));
        chip.setOnClickListener(v -> action.run());
        row.addView(chip, lp);
    }

    private void showSettingsDialog() {
        if (activeDialog != null) activeDialog.dismiss();
        Context ctx = requireContext();
        PreferencesContract.PreferencesSnapshot snap = prefsStore.snapshot();
        JulangAiSessionController.State st = controller.getState();
        LinearLayout body = new LinearLayout(ctx);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(20), dp(14), dp(20), dp(8));

        CheckBox aiSwitch = new CheckBox(ctx);
        aiSwitch.setText(R.string.rw_ai_settings_toggle_ai);
        aiSwitch.setChecked(st.aiEnabled);
        body.addView(aiSwitch);

        CheckBox remoteBox = new CheckBox(ctx);
        remoteBox.setText(R.string.rw_ai_settings_remote_consent);
        remoteBox.setChecked(snap.remoteAiConsent);
        body.addView(remoteBox);

        TextView capTv = new TextView(ctx);
        capTv.setPadding(0, dp(10), 0, dp(4));
        capTv.setText(getString(R.string.rw_ai_settings_capability, st.capabilityTier.labelIndonesian));
        body.addView(capTv);

        TextView modeTv = new TextView(ctx);
        modeTv.setPadding(0, 0, 0, dp(10));
        modeTv.setText(getString(R.string.rw_ai_settings_mode, modeLabel(st.activeMode)));
        body.addView(modeTv);

        aiSwitch.setOnCheckedChangeListener((b, checked) -> controller.setAiEnabled(checked));
        remoteBox.setOnCheckedChangeListener((b, checked) -> {
            prefsStore.setRemoteAiConsent(checked);
            controller.updatePreferences(prefsStore.snapshot());
        });

        activeDialog = new AlertDialog.Builder(ctx)
                .setTitle(R.string.rw_ai_settings_title)
                .setView(body)
                .setNeutralButton(R.string.rw_ai_settings_clear_history, (d, w) -> {
                    controller.clearHistory();
                    JulangFeedback.showShort(ReworkAiFragment.this, getString(R.string.rw_ai_settings_cleared));
                })
                .setPositiveButton(R.string.rw_ai_settings_close, null)
                .show();
    }

    private String modeLabel(AiModels.AiProviderMode mode) {
        if (mode == AiModels.AiProviderMode.OFF) return getString(R.string.rw_ai_mode_off);
        if (mode == AiModels.AiProviderMode.LOCAL_PACK_READY) return getString(R.string.rw_ai_mode_local_pack);
        if (mode == AiModels.AiProviderMode.REMOTE_OPT_IN) return getString(R.string.rw_ai_mode_remote);
        return getString(R.string.rw_ai_mode_retrieval);
    }

    private void stylePill(TextView view, boolean active) {
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(12));
        bg.setColor(active ? tokens.primary : tokens.surface);
        bg.setStroke(dp(Math.max(1, tokens.outlineStrokeDp)), active ? tokens.primary : tokens.outline);
        view.setBackground(bg);
        view.setTextColor(active ? tokens.onPrimary : tokens.primary);
    }

    private void styleCard(View view) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(tokens.surface);
        bg.setCornerRadius(dp(16));
        bg.setStroke(dp(Math.max(1, tokens.outlineStrokeDp)), tokens.outline);
        view.setBackground(bg);
    }

    private static CanonicalPlaceRepository loadPlaceRepo(Context ctx, @Nullable AiHost host) {
        if (host != null && host.placeRepository() != null) {
            return host.placeRepository();
        }
        try (BufferedReader br = new BufferedReader(new InputStreamReader(
                ctx.getAssets().open("culture_places.json"), StandardCharsets.UTF_8))) {
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) sb.append(line).append('\n');
            return CanonicalPlaceRepository.fromLegacyJson(sb.toString());
        } catch (Exception ex) {
            return null;
        }
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
