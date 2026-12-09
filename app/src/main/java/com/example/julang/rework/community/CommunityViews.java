package com.example.julang.rework.community;

import android.animation.AnimatorInflater;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Build;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.DrawableRes;
import androidx.core.content.ContextCompat;
import androidx.core.content.res.ResourcesCompat;
import androidx.core.graphics.drawable.DrawableCompat;
import androidx.core.view.ViewCompat;

import com.example.julang.R;
import com.example.julang.rework.core.contracts.PreferencesContract;
import com.example.julang.rework.design.JulangTactileButton;
import com.example.julang.rework.design.JulangThemeResolver;
import com.example.julang.rework.design.JulangTokens;

/**
 * Nusantara Canopy Craft UI helpers for Julang Community.
 * Uses W01 semantic tokens, chunky Duolingo tactile surfaces, and StateListAnimator press feedback.
 */
final class CommunityViews {
    final Context context;
    final JulangTokens tokens;
    final PreferencesContract.PreferencesSnapshot prefs;

    CommunityViews(Context c, PreferencesContract.PreferencesSnapshot p) {
        context = c;
        prefs = p;
        tokens = JulangThemeResolver.resolve(c, p);
    }

    int dp(int n) {
        return Math.round(n * context.getResources().getDisplayMetrics().density);
    }

    float fontScale() {
        return prefs == null ? 1f : prefs.textScalePercent / 100f;
    }

    boolean reducedMotion() {
        return prefs != null && prefs.reducedMotion;
    }

    LinearLayout column() {
        LinearLayout v = new LinearLayout(context);
        v.setOrientation(LinearLayout.VERTICAL);
        return v;
    }

    LinearLayout row() {
        LinearLayout v = new LinearLayout(context);
        v.setOrientation(LinearLayout.HORIZONTAL);
        v.setGravity(Gravity.CENTER_VERTICAL);
        return v;
    }

    LayerDrawable tactileCardBg() {
        GradientDrawable lip = new GradientDrawable();
        lip.setShape(GradientDrawable.RECTANGLE);
        lip.setColor(tokens.outline);
        lip.setCornerRadius(dp(20));

        GradientDrawable face = new GradientDrawable();
        face.setShape(GradientDrawable.RECTANGLE);
        face.setColor(tokens.surface);
        face.setCornerRadius(dp(20));
        face.setStroke(dp(Math.max(1, tokens.outlineStrokeDp)), tokens.outline);

        LayerDrawable layered = new LayerDrawable(new Drawable[]{lip, face});
        layered.setLayerInset(1, 0, 0, 0, dp(3));
        return layered;
    }

    void applyTactilePress(View view) {
        if (reducedMotion()) {
            view.setStateListAnimator(null);
            return;
        }
        try {
            view.setStateListAnimator(
                    AnimatorInflater.loadStateListAnimator(context, R.animator.rw_design_tactile_press));
        } catch (Throwable ignored) {
            // Safe fallback on hosts without resource animator
        }
    }

    LinearLayout card(int fillColor) {
        LinearLayout v = column();
        if (fillColor == tokens.surface) {
            v.setBackground(tactileCardBg());
        } else {
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(fillColor);
            bg.setCornerRadius(dp(18));
            bg.setStroke(dp(Math.max(1, tokens.outlineStrokeDp)), tokens.outline);
            v.setBackground(bg);
        }
        v.setPadding(dp(16), dp(14), dp(16), dp(14));
        return v;
    }

    ImageView icon(@DrawableRes int resId, int tintColor, int sizeDp) {
        ImageView iv = new ImageView(context);
        Drawable d = ContextCompat.getDrawable(context, resId);
        if (d != null) {
            Drawable wrapped = DrawableCompat.wrap(d.mutate());
            DrawableCompat.setTint(wrapped, tintColor);
            iv.setImageDrawable(wrapped);
        }
        iv.setLayoutParams(new LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp)));
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        return iv;
    }

    TextView chip(CharSequence label, boolean selected, Runnable action) {
        TextView tv = new TextView(context);
        tv.setText(label);
        tv.setSelected(selected);
        tv.setGravity(Gravity.CENTER);
        tv.setMinHeight(dp(48));
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f * fontScale());
        tv.setTypeface(Typeface.create(selected ? "sans-serif-medium" : "sans-serif", selected ? Typeface.BOLD : Typeface.NORMAL));
        tv.setTextColor(selected ? tokens.onPrimary : tokens.ink);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(24));
        bg.setColor(selected ? tokens.primary : tokens.surface);
        bg.setStroke(dp(selected ? 0 : Math.max(1, tokens.outlineStrokeDp)), selected ? Color.TRANSPARENT : tokens.outline);
        tv.setBackground(bg);
        tv.setPadding(dp(14), dp(8), dp(14), dp(8));
        tv.setClickable(true);
        tv.setFocusable(true);
        tv.setOnClickListener(v -> action.run());
        applyTactilePress(tv);
        return tv;
    }

    TextView text(CharSequence value, int sp, boolean heading) {
        TextView v = new TextView(context);
        v.setText(value);
        v.setTextColor(heading ? tokens.ink : tokens.inkMuted);
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp * fontScale());
        v.setPadding(0, dp(4), 0, dp(4));
        v.setLineSpacing(dp(3), 1f);
        v.setTextIsSelectable(!heading);
        if (heading) {
            v.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            ViewCompat.setAccessibilityHeading(v, true);
        } else {
            v.setTypeface(Typeface.SANS_SERIF, (prefs != null && prefs.boldReadability) ? Typeface.BOLD : Typeface.NORMAL);
        }
        return v;
    }

    TextView text(int resource, int size, boolean heading) {
        return text(context.getText(resource), size, heading);
    }

    EditText input(LinearLayout parent, int label, int max, boolean multiline) {
        EditText field = new EditText(context);
        configureInput(parent, field, label, max, multiline);
        return field;
    }

    RichContentEditText richInput(LinearLayout parent, int label, int max) {
        RichContentEditText field = new RichContentEditText(context);
        configureInput(parent, field, label, max, true);
        return field;
    }

    private void configureInput(LinearLayout parent, EditText field, int label, int max, boolean multiline) {
        TextView l = text(label, 14, true);
        l.setPadding(0, dp(8), 0, dp(4));
        parent.addView(l);

        field.setTextColor(tokens.ink);
        field.setHintTextColor(tokens.inkMuted);
        field.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15 * fontScale());
        field.setSingleLine(!multiline);
        field.setMinLines(multiline ? 4 : 1);
        field.setGravity(Gravity.TOP);
        field.setPadding(dp(14), dp(12), dp(14), dp(12));
        field.setMinimumHeight(dp(52));
        field.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(max)});
        field.setInputType(android.text.InputType.TYPE_CLASS_TEXT | (multiline
                ? android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
                : android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES));
        field.setId(View.generateViewId());
        l.setLabelFor(field.getId());
        field.setContentDescription(context.getText(label));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            field.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        }

        StateListDrawable bg = new StateListDrawable();
        bg.addState(new int[]{android.R.attr.state_focused}, outline(tokens.focusRing, 2));
        bg.addState(new int[]{}, outline(tokens.outline, Math.max(1, tokens.outlineStrokeDp)));
        field.setBackground(bg);
        parent.addView(field, new LinearLayout.LayoutParams(-1, -2));
    }

    private GradientDrawable outline(int color, int width) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(tokens.surface);
        d.setCornerRadius(dp(14));
        d.setStroke(dp(width), color);
        return d;
    }

    JulangTactileButton button(LinearLayout parent, int label, boolean primary, Runnable action) {
        return button(parent, context.getText(label), primary, action);
    }

    JulangTactileButton button(LinearLayout parent, CharSequence label, boolean primary, Runnable action) {
        JulangTactileButton b = new JulangTactileButton(context);
        b.setText(label);
        b.setButtonStyle(primary ? JulangTactileButton.Style.PRIMARY : JulangTactileButton.Style.SECONDARY);
        b.applyTokens(
                tokens,
                reducedMotion(),
                prefs == null || prefs.hapticsEnabled,
                prefs == null || prefs.soundFeedbackEnabled,
                prefs != null && prefs.largerTouchTargets,
                fontScale());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, dp(8), 0, 0);
        parent.addView(b, lp);
        b.setOnClickListener(v -> action.run());
        return b;
    }
}
