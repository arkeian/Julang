package com.example.julang.rework.design;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.ColorUtils;

import com.example.julang.R;

import java.util.ArrayDeque;
import java.util.Queue;

/**
 * Root-mounted floating Sonner-style pill toast overlay.
 * Replaces system Toast.makeText and inconsistent Snackbars with theme-locked,
 * non-blocking top pill notifications with optional action and swipe-up dismissal.
 */
public class JulangToastOverlay extends FrameLayout {

    public enum Tone {
        INFO,
        SUCCESS,
        ERROR
    }

    private static final class ToastItem {
        final CharSequence message;
        final int durationMs;
        @Nullable final CharSequence actionLabel;
        @Nullable final Runnable onAction;
        final Tone tone;
        final JulangTokens tokens;
        final boolean reducedMotion;

        ToastItem(
                CharSequence message,
                int durationMs,
                @Nullable CharSequence actionLabel,
                @Nullable Runnable onAction,
                Tone tone,
                JulangTokens tokens,
                boolean reducedMotion) {
            this.message = message;
            this.durationMs = durationMs;
            this.actionLabel = actionLabel;
            this.onAction = onAction;
            this.tone = tone;
            this.tokens = tokens;
            this.reducedMotion = reducedMotion;
        }
    }

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Queue<ToastItem> queue = new ArrayDeque<>();
    private final LinearLayout pillContainer;
    private final ImageView toneIcon;
    private final TextView messageView;
    private final TextView actionView;

    private int topSystemInsetPx = 0;
    private ToastItem activeItem;
    private float dragStartY;
    private final Runnable dismissTask = this::dismissCurrent;

    public JulangToastOverlay(@NonNull Context context) {
        this(context, null);
    }

    public JulangToastOverlay(@NonNull Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public JulangToastOverlay(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        setClipChildren(false);
        setClipToPadding(false);
        setVisibility(GONE);

        pillContainer = new LinearLayout(context);
        pillContainer.setOrientation(LinearLayout.HORIZONTAL);
        pillContainer.setGravity(Gravity.CENTER_VERTICAL);
        pillContainer.setMinimumHeight(dp(44));
        pillContainer.setPadding(dp(14), dp(10), dp(14), dp(10));
        pillContainer.setElevation(dp(8));
        pillContainer.setClickable(true);
        pillContainer.setFocusable(true);

        toneIcon = new ImageView(context);
        toneIcon.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(dp(18), dp(18));
        iconLp.setMarginEnd(dp(10));
        pillContainer.addView(toneIcon, iconLp);

        messageView = new TextView(context);
        messageView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        messageView.setMaxLines(3);
        messageView.setEllipsize(TextUtils.TruncateAt.END);
        messageView.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams msgLp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        pillContainer.addView(messageView, msgLp);

        actionView = new TextView(context);
        actionView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        actionView.setPadding(dp(10), dp(6), dp(4), dp(6));
        actionView.setVisibility(GONE);
        actionView.setClickable(true);
        actionView.setFocusable(true);
        pillContainer.addView(actionView, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        LayoutParams lp = new LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        int maxW = Math.min(dp(420), context.getResources().getDisplayMetrics().widthPixels - dp(32));
        lp.width = Math.max(dp(240), maxW);
        lp.topMargin = dp(8);
        lp.bottomMargin = dp(8);
        addView(pillContainer, lp);

        pillContainer.setOnTouchListener((v, event) -> {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                dragStartY = event.getRawY();
            } else if (event.getActionMasked() == MotionEvent.ACTION_MOVE) {
                float delta = event.getRawY() - dragStartY;
                if (delta < 0f) {
                    pillContainer.setTranslationY(delta * 0.65f);
                    pillContainer.setAlpha(Math.max(0.25f, 1f + (delta / dp(80))));
                }
            } else if (event.getActionMasked() == MotionEvent.ACTION_UP
                    || event.getActionMasked() == MotionEvent.ACTION_CANCEL) {
                float delta = event.getRawY() - dragStartY;
                if (delta < -dp(24)) {
                    dismissCurrent();
                    return true;
                }
                pillContainer.animate().translationY(0f).alpha(1f).setDuration(140).start();
            }
            return false;
        });
    }

    public void setTopSystemInset(int topPx) {
        int clamped = Math.max(0, topPx);
        if (this.topSystemInsetPx != clamped) {
            this.topSystemInsetPx = clamped;
            setPadding(dp(16), clamped + dp(6), dp(16), 0);
        }
    }

    public void enqueue(
            @NonNull CharSequence message,
            int durationMs,
            @Nullable CharSequence actionLabel,
            @Nullable Runnable onAction,
            @NonNull Tone tone,
            @NonNull JulangTokens tokens,
            boolean reducedMotion) {
        if (message.length() == 0) {
            return;
        }
        if (activeItem != null && TextUtils.equals(activeItem.message, message)) {
            handler.removeCallbacks(dismissTask);
            handler.postDelayed(dismissTask, Math.max(1500, durationMs));
            return;
        }
        queue.clear();
        queue.add(new ToastItem(message, Math.max(1500, durationMs), actionLabel, onAction, tone, tokens, reducedMotion));
        if (activeItem == null) {
            showNext();
        } else {
            dismissCurrent();
        }
    }

    private void showNext() {
        ToastItem next = queue.poll();
        if (next == null) {
            activeItem = null;
            setVisibility(GONE);
            return;
        }
        activeItem = next;
        handler.removeCallbacks(dismissTask);

        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setCornerRadius(dp(22));
        bg.setColor(next.tokens.surfaceElevated);
        int border = next.tone == Tone.ERROR
                ? ColorUtils.setAlphaComponent(next.tokens.error, 140)
                : next.tokens.outline;
        bg.setStroke(Math.max(1, dp(1)), border);
        pillContainer.setBackground(bg);

        int iconRes;
        int iconTint;
        if (next.tone == Tone.ERROR) {
            iconRes = R.drawable.rw_design_ic_error_circle;
            iconTint = next.tokens.error;
        } else if (next.tone == Tone.SUCCESS) {
            iconRes = R.drawable.rw_design_ic_check_circle;
            iconTint = next.tokens.primary;
        } else {
            iconRes = R.drawable.rw_design_ic_info_help;
            iconTint = next.tokens.primary;
        }
        toneIcon.setImageResource(iconRes);
        toneIcon.setColorFilter(iconTint);

        messageView.setText(next.message);
        messageView.setTextColor(next.tokens.ink);

        if (next.actionLabel != null && next.onAction != null) {
            actionView.setVisibility(VISIBLE);
            actionView.setText(next.actionLabel);
            actionView.setTextColor(next.tokens.primary);
            actionView.setOnClickListener(v -> {
                Runnable r = next.onAction;
                dismissCurrent();
                r.run();
            });
        } else {
            actionView.setVisibility(GONE);
            actionView.setOnClickListener(null);
        }

        pillContainer.setOnClickListener(v -> dismissCurrent());
        pillContainer.setContentDescription(next.message + ". " + getContext().getString(R.string.rw_design_toast_dismiss));

        setVisibility(VISIBLE);
        pillContainer.animate().cancel();
        if (next.reducedMotion) {
            pillContainer.setAlpha(1f);
            pillContainer.setTranslationY(0f);
        } else {
            pillContainer.setAlpha(0f);
            pillContainer.setTranslationY(-dp(24));
            pillContainer.animate()
                    .alpha(1f)
                    .translationY(0f)
                    .setDuration(220)
                    .setInterpolator(new DecelerateInterpolator(1.6f))
                    .start();
        }
        announceForAccessibility(next.message);
        handler.postDelayed(dismissTask, next.durationMs);
    }

    public void dismissCurrent() {
        handler.removeCallbacks(dismissTask);
        if (activeItem == null) {
            setVisibility(GONE);
            return;
        }
        boolean reduced = activeItem.reducedMotion;
        activeItem = null;
        pillContainer.animate().cancel();
        if (reduced) {
            setVisibility(GONE);
            if (!queue.isEmpty()) {
                showNext();
            }
            return;
        }
        pillContainer.animate()
                .alpha(0f)
                .translationY(-dp(18))
                .setDuration(160)
                .setListener(new AnimatorListenerAdapter() {
                    @Override
                    public void onAnimationEnd(Animator animation) {
                        pillContainer.animate().setListener(null);
                        setVisibility(GONE);
                        if (!queue.isEmpty()) {
                            showNext();
                        }
                    }
                })
                .start();
    }

    @Override
    protected void onDetachedFromWindow() {
        handler.removeCallbacks(dismissTask);
        pillContainer.animate().cancel();
        super.onDetachedFromWindow();
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}

