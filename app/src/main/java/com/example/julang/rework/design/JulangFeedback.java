package com.example.julang.rework.design;

import android.app.Activity;
import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.example.julang.R;
import com.google.android.material.snackbar.Snackbar;

/**
 * Unified in-app feedback (Material 3 styled Snackbar) replacing stock Android Toasts.
 * Automatically anchors above rw_main_bottom_nav when hosted in MainActivity so feedback
 * never collides with bottom navigation or system bars.
 */
public final class JulangFeedback {

    private JulangFeedback() {}

    public static void showShort(@Nullable Fragment fragment, @NonNull CharSequence message) {
        if (fragment == null) {
            return;
        }
        View view = fragment.getView();
        if (view != null) {
            show(view, message, Snackbar.LENGTH_SHORT, null, null);
        } else if (fragment.getActivity() != null) {
            showShort(fragment.getActivity(), message);
        }
    }

    public static void showShort(@Nullable Activity activity, @NonNull CharSequence message) {
        showForActivity(activity, message, Snackbar.LENGTH_SHORT);
    }

    public static void showLong(@Nullable Activity activity, @NonNull CharSequence message) {
        showForActivity(activity, message, Snackbar.LENGTH_LONG);
    }

    private static void showForActivity(@Nullable Activity activity, @NonNull CharSequence message, int duration) {
        if (activity == null) {
            return;
        }
        View content = activity.findViewById(R.id.fragment_container);
        if (content == null) {
            content = activity.findViewById(android.R.id.content);
        }
        if (content != null) {
            show(content, message, duration, null, null);
        }
    }

    public static void showLong(@Nullable View anchor, @NonNull CharSequence message) {
        if (anchor != null) {
            show(anchor, message, Snackbar.LENGTH_LONG, null, null);
        }
    }

    public static void showShort(@Nullable View anchor, @NonNull CharSequence message) {
        if (anchor != null) {
            show(anchor, message, Snackbar.LENGTH_SHORT, null, null);
        }
    }

    public static void showAction(
            @Nullable View anchor,
            @NonNull CharSequence message,
            @NonNull CharSequence actionLabel,
            @NonNull Runnable onAction) {
        if (anchor != null) {
            show(anchor, message, Snackbar.LENGTH_LONG, actionLabel, onAction);
        }
    }

    private static void show(
            @NonNull View rootView,
            @NonNull CharSequence message,
            int duration,
            @Nullable CharSequence actionLabel,
            @Nullable Runnable onAction) {
        Context ctx = rootView.getContext();
        com.example.julang.rework.core.contracts.PreferencesContract.PreferencesSnapshot snap =
                ctx.getApplicationContext() instanceof com.example.julang.JulangApplication
                        ? ((com.example.julang.JulangApplication) ctx.getApplicationContext())
                        .getPreferencesStore().snapshot()
                        : com.example.julang.rework.core.contracts.PreferencesContract.PreferencesSnapshot.defaults();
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
            bg.setCornerRadius(12f * density);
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
}
