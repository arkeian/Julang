package com.example.julang.rework.mascot;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.julang.R;
import com.example.julang.rework.core.contracts.MascotEvent;
import com.example.julang.rework.core.contracts.PreferencesContract;
import com.example.julang.rework.design.JulangThemeResolver;
import com.example.julang.rework.design.JulangTokens;
import com.example.julang.rework.settings.AccessibilityEffectApplier;
import com.example.julang.rework.settings.JulangPreferencesStore;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

/**
 * Floating circular Julang AI companion shortcut with contextual snippet bubble,
 * accessible Button semantics, left/right placement toggle, and dismiss/mute/disable controls
 * ([L013]-[L020]).
 */
public class JulangCompanionView extends LinearLayout implements PreferencesContract.PreferenceObserver {

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final JulangCompanionController controller = new JulangCompanionController();
    private final CompanionAiSessionBridge aiBridge = new CompanionAiSessionBridge();

    private final LinearLayout snippetBubble;
    private final TextView snippetTextView;
    private final ImageButton snippetCloseBtn;
    private final FrameLayout mascotBadgeFrame;
    private final JulangMascotView mascotView;
    private JulangCompanionController.EdgePlacement lastRenderedEdge;

    private JulangPreferencesStore preferencesStore;
    private CompanionAiSessionBridge.AiTabNavigator aiNavigator;
    private JulangTokens tokens = JulangTokens.forVariant(
            com.example.julang.rework.core.contracts.DesignTokenContract.ThemeVariant.LIGHT);
    private boolean hapticsEnabled = true;

    public JulangCompanionView(@NonNull Context context) {
        this(context, null);
    }

    public JulangCompanionView(@NonNull Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public JulangCompanionView(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        setOrientation(HORIZONTAL);
        setGravity(Gravity.CENTER_VERTICAL | Gravity.END);

        snippetBubble = new LinearLayout(context);
        snippetBubble.setOrientation(HORIZONTAL);
        snippetBubble.setGravity(Gravity.CENTER_VERTICAL);
        snippetBubble.setVisibility(GONE);
        int hPad = dp(12);
        int vPad = dp(8);
        snippetBubble.setPadding(hPad, vPad, dp(6), vPad);

        snippetTextView = new TextView(context);
        snippetTextView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        snippetTextView.setMaxLines(2);
        LinearLayout.LayoutParams textLp = new LinearLayout.LayoutParams(
                LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, 1f);
        textLp.setMarginEnd(dp(4));
        snippetBubble.addView(snippetTextView, textLp);

        snippetCloseBtn = new ImageButton(context);
        snippetCloseBtn.setImageResource(R.drawable.rw_design_ic_error_circle);
        snippetCloseBtn.setBackground(null);
        snippetCloseBtn.setContentDescription(context.getString(R.string.rw_mascot_snippet_close_cd));
        snippetCloseBtn.setMinimumWidth(dp(48));
        snippetCloseBtn.setMinimumHeight(dp(48));
        snippetCloseBtn.setOnClickListener(v -> {
            controller.dismissSnippetOnly();
            renderState();
        });
        snippetBubble.addView(snippetCloseBtn, new LinearLayout.LayoutParams(dp(48), dp(48)));

        mascotBadgeFrame = new FrameLayout(context) {
            @Override
            public CharSequence getAccessibilityClassName() {
                return Button.class.getName();
            }
        };
        mascotBadgeFrame.setClickable(true);
        mascotBadgeFrame.setFocusable(true);
        mascotBadgeFrame.setClipToOutline(true);
        mascotBadgeFrame.setContentDescription(context.getString(R.string.rw_mascot_companion_cd));

        mascotView = new JulangMascotView(context);
        mascotView.setBaselineLoopState(MascotAnimationState.WAVE);
        mascotView.setBustCropMode(true);
        mascotView.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        mascotBadgeFrame.addView(mascotView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        mascotBadgeFrame.setOnClickListener(v -> {
            if (hapticsEnabled) {
                v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            }
            mascotView.dispatchMascotEvent(new MascotEvent(
                    MascotEvent.Type.SPEAK,
                    65,
                    MascotEvent.InterruptPolicy.PREEMPT_IF_HIGHER,
                    false,
                    null));
            aiBridge.launchSharedAi(aiNavigator,
                    snippetBubble.getVisibility() == VISIBLE ? snippetTextView.getText().toString() : null);
        });
        mascotBadgeFrame.setOnLongClickListener(v -> {
            showCompanionOptionsDialog();
            return true;
        });

        LinearLayout.LayoutParams bubbleLp = new LinearLayout.LayoutParams(
                LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        bubbleLp.setMarginEnd(dp(10));
        addView(snippetBubble, bubbleLp);

        int badgeSize = dp(64);
        addView(mascotBadgeFrame, new LinearLayout.LayoutParams(badgeSize, badgeSize));
        renderState();
    }

    public JulangCompanionController getController() {
        return controller;
    }

    public CompanionAiSessionBridge getAiBridge() {
        return aiBridge;
    }

    public JulangMascotView getMascotView() {
        return mascotView;
    }

    public void bindPreferencesStore(@NonNull JulangPreferencesStore store) {
        if (this.preferencesStore != null) {
            this.preferencesStore.removeObserver(this);
        }
        this.preferencesStore = store;
        this.controller.attachPreferencesStore(store);
        store.addObserver(this);
        applySnapshot(store.snapshot());
    }

    public void setAiNavigator(@Nullable CompanionAiSessionBridge.AiTabNavigator navigator) {
        this.aiNavigator = navigator;
    }

    public void setObstructionFlags(boolean keyboardOpen, boolean dialogOpen, boolean activeNavigation) {
        controller.setObstructionFlags(keyboardOpen, dialogOpen, activeNavigation);
        mascotView.setActiveNavigation(activeNavigation);
        renderState();
    }

    public void presentContextualSnippet(CompanionSnippetCatalog.ContextualSnippet snippet) {
        if (controller.offerSnippet(snippet) && snippet.mascotEvent != null) {
            mascotView.dispatchMascotEvent(snippet.mascotEvent);
        }
        renderState();
    }

    @Override
    protected void onDetachedFromWindow() {
        if (preferencesStore != null) {
            preferencesStore.removeObserver(this);
        }
        super.onDetachedFromWindow();
    }

    @Override
    public void onPreferencesChanged(PreferencesContract.PreferencesSnapshot snapshot) {
        mainHandler.post(() -> {
            if (isAttachedToWindow()) {
                applySnapshot(snapshot);
            }
        });
    }

    private void applySnapshot(PreferencesContract.PreferencesSnapshot snapshot) {
        controller.onPreferencesChanged(snapshot);
        mascotView.applyPreferences(snapshot);
        tokens = JulangThemeResolver.resolve(getContext(), snapshot);
        AccessibilityEffectApplier.AppliedProfile profile =
                AccessibilityEffectApplier.compute(snapshot, systemAnimatorScale());
        this.hapticsEnabled = profile.hapticsAllowed;

        int badgeDp = snapshot.largerTouchTargets ? 72 : 64;
        LayoutParams badgeLp = (LayoutParams) mascotBadgeFrame.getLayoutParams();
        badgeLp.width = dp(badgeDp);
        badgeLp.height = dp(badgeDp);
        mascotBadgeFrame.setLayoutParams(badgeLp);

        snippetTextView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f * profile.fontScaleMultiplier);
        snippetTextView.setTextColor(tokens.ink);
        snippetCloseBtn.setColorFilter(tokens.inkMuted);

        GradientDrawable ring = new GradientDrawable();
        ring.setShape(GradientDrawable.OVAL);
        ring.setColor(tokens.surface);
        ring.setStroke(dp(3), tokens.primary);
        mascotBadgeFrame.setBackground(ring);

        GradientDrawable bubbleBg = new GradientDrawable();
        bubbleBg.setShape(GradientDrawable.RECTANGLE);
        bubbleBg.setCornerRadius(dp(16));
        bubbleBg.setColor(tokens.surfaceElevated);
        bubbleBg.setStroke(dp(tokens.outlineStrokeDp), tokens.primary);
        snippetBubble.setBackground(bubbleBg);

        renderState();
    }

    private void renderState() {
        JulangCompanionController.UiState state = controller.snapshotUiState();
        setVisibility(state.shortcutVisible ? VISIBLE : GONE);
        if (!state.shortcutVisible) {
            return;
        }
        snippetBubble.setVisibility(state.snippetVisible ? VISIBLE : GONE);
        if (state.snippetVisible) {
            snippetTextView.setText(state.snippetText);
        }

        // Order bubble & badge only when edge placement actually changes to avoid detaching focus
        boolean left = state.edgePlacement == JulangCompanionController.EdgePlacement.BOTTOM_LEFT;
        setGravity(Gravity.CENTER_VERTICAL | (left ? Gravity.START : Gravity.END));
        if (lastRenderedEdge != state.edgePlacement || getChildCount() != 2) {
            lastRenderedEdge = state.edgePlacement;
            removeAllViews();
            if (left) {
                addView(mascotBadgeFrame);
                LayoutParams lp = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
                lp.setMarginStart(dp(10));
                addView(snippetBubble, lp);
            } else {
                LayoutParams lp = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
                lp.setMarginEnd(dp(10));
                addView(snippetBubble, lp);
                addView(mascotBadgeFrame);
            }
        }
    }

    private void showCompanionOptionsDialog() {
        JulangCompanionController.UiState state = controller.snapshotUiState();
        String moveLabel = getContext().getString(
                state.edgePlacement == JulangCompanionController.EdgePlacement.BOTTOM_RIGHT
                        ? R.string.rw_mascot_menu_move_left
                        : R.string.rw_mascot_menu_move_right);
        CharSequence[] items = new CharSequence[]{
                getContext().getString(R.string.rw_mascot_menu_open_ai),
                moveLabel,
                getContext().getString(R.string.rw_mascot_menu_mute),
                getContext().getString(R.string.rw_mascot_menu_dismiss),
                getContext().getString(R.string.rw_mascot_menu_disable)
        };
        new MaterialAlertDialogBuilder(getContext())
                .setTitle(R.string.rw_mascot_menu_title)
                .setItems(items, (dialog, which) -> {
                    switch (which) {
                        case 0:
                            aiBridge.launchSharedAi(aiNavigator, null);
                            break;
                        case 1:
                            controller.toggleLeftHandPlacement();
                            break;
                        case 2:
                            controller.muteSnippets(true);
                            break;
                        case 3:
                            controller.dismissForCurrentSession();
                            break;
                        case 4:
                            controller.disableCompanionPermanently();
                            break;
                        default:
                            break;
                    }
                    renderState();
                })
                .show();
    }

    private float systemAnimatorScale() {
        try {
            return Settings.Global.getFloat(
                    getContext().getContentResolver(),
                    Settings.Global.ANIMATOR_DURATION_SCALE, 1.0f);
        } catch (Exception ignored) {
            return 1.0f;
        }
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
