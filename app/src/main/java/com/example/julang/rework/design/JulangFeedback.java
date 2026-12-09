package com.example.julang.rework.design;

import android.app.Activity;
import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.provider.Settings;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.example.julang.JulangApplication;
import com.example.julang.R;
import com.example.julang.rework.core.contracts.PreferencesContract;
import com.google.android.material.snackbar.Snackbar;

/**
 * Unified in-app feedback dispatcher.
 * Routes notifications to MainActivity's root-mounted Sonner-style JulangToastOverlay
 * when hosted there, and enforces explicit semantic token contrast on Snackbar fallback
 * (zero stock Android Toast.makeText calls).
 */
public final class JulangFeedback {

    private static final int DURATION_SHORT_MS = 2400;
    private static final int DURATION_LONG_MS = 4000;

    private JulangFeedback() {}

    public static void showShort(@Nullable Fragment fragment, @NonNull CharSequence message) {
        showShort(fragment, message, JulangToastOverlay.Tone.INFO);
    }

    public static void showSuccess(@Nullable Fragment fragment, @NonNull CharSequence message) {
        showShort(fragment, message, JulangToastOverlay.Tone.SUCCESS);
    }

    public static void showError(@Nullable Fragment fragment, @NonNull CharSequence message) {
        showLong(fragment, message, JulangToastOverlay.Tone.ERROR);
    }

    public static void showShort(
            @Nullable Fragment fragment,
            @NonNull CharSequence message,
            @NonNull JulangToastOverlay.Tone tone) {
        if (fragment == null) {
            return;
        }
        Activity activity = fragment.getActivity();
        if (activity != null && dispatchToOverlay(activity, message, DURATION_SHORT_MS, null, null, tone)) {
            return;
        }
        View view = fragment.getView();
        if (view != null) {
            show(view, message, Snackbar.LENGTH_SHORT, null, null, tone);
        } else if (activity != null) {
            showForActivity(activity, message, Snackbar.LENGTH_SHORT, tone);
        }
    }

    public static void showLong(
            @Nullable Fragment fragment,
            @NonNull CharSequence message,
            @NonNull JulangToastOverlay.Tone tone) {
        if (fragment == null) {
            return;
        }
        Activity activity = fragment.getActivity();
        if (activity != null && dispatchToOverlay(activity, message, DURATION_LONG_MS, null, null, tone)) {
            return;
        }
        View view = fragment.getView();
        if (view != null) {
            show(view, message, Snackbar.LENGTH_LONG, null, null, tone);
        } else if (activity != null) {
            showForActivity(activity, message, Snackbar.LENGTH_LONG, tone);
        }
    }

    public static void showShort(@Nullable Activity activity, @NonNull CharSequence message) {
        showForActivity(activity, message, Snackbar.LENGTH_SHORT, JulangToastOverlay.Tone.INFO);
    }

    public static void showLong(@Nullable Activity activity, @NonNull CharSequence message) {
        showForActivity(activity, message, Snackbar.LENGTH_LONG, JulangToastOverlay.Tone.INFO);
    }

    public static void showLong(@Nullable View anchor, @NonNull CharSequence message) {
        if (anchor != null) {
            show(anchor, message, Snackbar.LENGTH_LONG, null, null, JulangToastOverlay.Tone.INFO);
        }
    }

    public static void showShort(@Nullable View anchor, @NonNull CharSequence message) {
        if (anchor != null) {
            show(anchor, message, Snackbar.LENGTH_SHORT, null, null, JulangToastOverlay.Tone.INFO);
        }
    }

    public static void showAction(
            @Nullable View anchor,
            @NonNull CharSequence message,
            @NonNull CharSequence actionLabel,
            @NonNull Runnable onAction) {
        if (anchor != null) {
            show(anchor, message, Snackbar.LENGTH_LONG, actionLabel, onAction, JulangToastOverlay.Tone.INFO);
        }
    }

    private static void showForActivity(
            @Nullable Activity activity,
            @NonNull CharSequence message,
            int snackDuration,
            @NonNull JulangToastOverlay.Tone tone) {
        if (activity == null) {
            return;
        }
        int overlayMs = snackDuration == Snackbar.LENGTH_LONG ? DURATION_LONG_MS : DURATION_SHORT_MS;
        if (dispatchToOverlay(activity, message, overlayMs, null, null, tone)) {
            return;
        }
        View content = activity.findViewById(R.id.fragment_container);
        if (content == null) {
            content = activity.findViewById(android.R.id.content);
        }
        if (content != null) {
            show(content, message, snackDuration, null, null, tone);
        }
    }

    private static void show(
            @NonNull View rootView,
            @NonNull CharSequence message,
            int duration,
            @Nullable CharSequence actionLabel,
            @Nullable Runnable onAction,
            @NonNull JulangToastOverlay.Tone tone) {
        Context ctx = rootView.getContext();
        if (ctx instanceof Activity) {
            int overlayMs = duration == Snackbar.LENGTH_LONG ? DURATION_LONG_MS : DURATION_SHORT_MS;
            if (dispatchToOverlay((Activity) ctx, message, overlayMs, actionLabel, onAction, tone)) {
                return;
            }
        }
        PreferencesContract.PreferencesSnapshot snap = readSnapshot(ctx);
        JulangTokens tokens = JulangThemeResolver.resolve(ctx, snap);

        View target = rootView;
        View navAnchor = null;
        if (ctx instanceof Activity) {
            Activity act = (Activity) ctx;
            View fc = act.findViewById(R.id.fragment_container);
            View nav = act.findViewById(R.id.rw_main_bottom_nav);
            if (fc != null && fc.isAttachedToWindow()) {
                target = fc;
            }
            if (nav != null && nav.getVisibility() == View.VISIBLE && nav.isAttachedToWindow()) {
                navAnchor = nav;
            }
        }

        try {
            Snackbar bar = Snackbar.make(target, message, duration);
            if (navAnchor != null) {
                bar.setAnchorView(navAnchor);
            }
            View snackView = bar.getView();
            float density = ctx.getResources().getDisplayMetrics().density;
            GradientDrawable bg = new GradientDrawable();
            bg.setShape(GradientDrawable.RECTANGLE);
            bg.setCornerRadius(18f * density);
            bg.setColor(tokens.surfaceElevated);
            bg.setStroke(Math.max(1, Math.round(1f * density)), tokens.outline);
            snackView.setBackground(bg);

            TextView msgView = snackView.findViewById(com.google.android.material.R.id.snackbar_text);
            if (msgView != null) {
                msgView.setTextColor(tokens.ink);
                msgView.setMaxLines(3);
            }
            if (actionLabel != null && onAction != null) {
                bar.setAction(actionLabel, v -> onAction.run());
                bar.setActionTextColor(tokens.primary);
            }
            bar.show();
        } catch (IllegalArgumentException ignored) {
            // View detached before Snackbar could resolve parent ViewGroup.
        }
    }

    private static boolean dispatchToOverlay(
            @NonNull Activity activity,
            @NonNull CharSequence message,
            int durationMs,
            @Nullable CharSequence actionLabel,
            @Nullable Runnable onAction,
            @NonNull JulangToastOverlay.Tone tone) {
        if (activity.isFinishing() || activity.isDestroyed()) {
            return true;
        }
        JulangToastOverlay overlay = activity.findViewById(R.id.rw_main_toast_overlay);
        if (overlay == null) {
            return false;
        }
        PreferencesContract.PreferencesSnapshot snap = readSnapshot(activity);
        JulangTokens tokens = JulangThemeResolver.resolve(activity, snap);
        float animScale = 1f;
        try {
            animScale = Settings.Global.getFloat(
                    activity.getContentResolver(), Settings.Global.ANIMATOR_DURATION_SCALE, 1f);
        } catch (Exception ignored) {
            // Keep default scale
        }
        boolean reduced = snap.reducedMotion || animScale == 0f;
        overlay.enqueue(message, durationMs, actionLabel, onAction, tone, tokens, reduced);
        return true;
    }

    private static PreferencesContract.PreferencesSnapshot readSnapshot(@NonNull Context ctx) {
        if (ctx.getApplicationContext() instanceof JulangApplication) {
            return ((JulangApplication) ctx.getApplicationContext()).getPreferencesStore().snapshot();
        }
        return PreferencesContract.PreferencesSnapshot.defaults();
    }
}
