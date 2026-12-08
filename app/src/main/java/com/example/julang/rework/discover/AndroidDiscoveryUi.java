package com.example.julang.rework.discover;

import android.animation.AnimatorInflater;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Build;
import android.provider.Settings;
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
import com.example.julang.rework.settings.AccessibilityEffectApplier;

/**
 * Shared W01-aligned visual primitives and Nusantara Canopy Craft helpers for Discover & Reviews.
 */
public final class AndroidDiscoveryUi {
    public final Context context;
    public final JulangTokens tokens;
    public final AccessibilityEffectApplier.AppliedProfile profile;

    public AndroidDiscoveryUi(Context c, PreferencesContract.PreferencesSnapshot prefs) {
        context = c;
        tokens = JulangThemeResolver.resolve(c, prefs);
        float scale = 1.0f;
        try {
            scale = Settings.Global.getFloat(
                    c.getContentResolver(),
                    Settings.Global.ANIMATOR_DURATION_SCALE,
                    1.0f);
        } catch (Throwable ignored) {
            scale = 1.0f;
        }
        profile = AccessibilityEffectApplier.compute(prefs, scale);
    }

    public int dp(int n) {
        return Math.round(n * context.getResources().getDisplayMetrics().density);
    }

    public String s(int resource, Object... args) {
        return context.getString(resource, args);
    }

    public LinearLayout column() {
        LinearLayout v = new LinearLayout(context);
        v.setOrientation(LinearLayout.VERTICAL);
        return v;
    }

    public LinearLayout row() {
        LinearLayout v = new LinearLayout(context);
        v.setOrientation(LinearLayout.HORIZONTAL);
        v.setGravity(Gravity.CENTER_VERTICAL);
        return v;
    }

    /**
     * Duolingo-inspired chunky bottom-lipped card background adapting cleanly to Light/Dark/HC tokens.
     */
    public LayerDrawable tactileCardBg() {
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

    public void applyTactilePress(View view) {
        if (profile.reducedMotionEffective) {
            view.setStateListAnimator(null);
            return;
        }
        try {
            view.setStateListAnimator(
                    AnimatorInflater.loadStateListAnimator(context, R.animator.rw_design_tactile_press));
        } catch (Throwable ignored) {
            // Safe fallback on tests without resource animator
        }
    }

    public ImageView icon(@DrawableRes int resId, int tintColor, int sizeDp) {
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

    public TextView badge(String label, int bgColor, int textColor) {
        TextView tv = new TextView(context);
        tv.setText(label);
        tv.setTextColor(textColor);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12 * profile.fontScaleMultiplier);
        Typeface font = ResourcesCompat.getFont(context, R.font.quicksand_bold);
        if (font != null) tv.setTypeface(font);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(bgColor);
        bg.setCornerRadius(dp(99));
        tv.setBackground(bg);
        tv.setPadding(dp(10), dp(4), dp(10), dp(4));
        return tv;
    }

    public TextView text(String value, int sp, boolean heading) {
        TextView t = new TextView(context);
        t.setText(value);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp * profile.fontScaleMultiplier);
        t.setTextColor(heading ? tokens.ink : tokens.inkMuted);
        t.setLineSpacing(dp(3), 1f);
        Typeface font = ResourcesCompat.getFont(context, heading ? R.font.quicksand_bold : R.font.quicksand_medium);
        if (font != null) t.setTypeface(font, (heading || profile.boldText) ? Typeface.BOLD : Typeface.NORMAL);
        t.setPadding(0, dp(4), 0, dp(4));
        ViewCompat.setAccessibilityHeading(t, heading);
        return t;
    }

    public TextView chip(String label, String contentDesc, boolean selected, Runnable action) {
        TextView tv = new TextView(context);
        tv.setText(label);
        tv.setContentDescription(contentDesc);
        tv.setSelected(selected);
        tv.setGravity(Gravity.CENTER);
        tv.setMinHeight(dp(48));
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14 * profile.fontScaleMultiplier);
        Typeface font = ResourcesCompat.getFont(context, selected ? R.font.quicksand_bold : R.font.quicksand_medium);
        if (font != null) tv.setTypeface(font);
        tv.setTextColor(selected ? tokens.onPrimary : tokens.ink);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(24));
        bg.setColor(selected ? tokens.primary : tokens.surface);
        bg.setStroke(dp(selected ? 0 : Math.max(1, tokens.outlineStrokeDp)), selected ? Color.TRANSPARENT : tokens.outline);
        tv.setBackground(bg);
        tv.setPadding(dp(16), dp(8), dp(16), dp(8));
        tv.setClickable(true);
        tv.setFocusable(true);
        tv.setOnClickListener(v -> action.run());
        applyTactilePress(tv);
        return tv;
    }

    public JulangTactileButton button(String label, boolean primary, Runnable action) {
        JulangTactileButton b = new JulangTactileButton(context);
        b.setText(label);
        b.setButtonStyle(primary ? JulangTactileButton.Style.PRIMARY : JulangTactileButton.Style.SECONDARY);
        b.applyTokens(tokens, profile.reducedMotionEffective, profile.hapticsAllowed, profile.soundAllowed,
                profile.minTouchTargetDp >= 56, profile.fontScaleMultiplier);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(8);
        lp.bottomMargin = dp(4);
        b.setLayoutParams(lp);
        b.setOnClickListener(v -> action.run());
        return b;
    }

    public EditText input(String hint, boolean multiline) {
        EditText e = new EditText(context);
        e.setHint(hint);
        e.setContentDescription(hint);
        e.setTextColor(tokens.ink);
        e.setHintTextColor(tokens.inkMuted);
        e.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15 * profile.fontScaleMultiplier);
        e.setSingleLine(!multiline);
        e.setMinHeight(dp(Math.max(48, profile.minTouchTargetDp)));
        e.setPadding(dp(14), dp(12), dp(14), dp(12));
        GradientDrawable background = surface(tokens.surface);
        background.setStroke(dp(1), tokens.inkMuted);
        e.setBackground(background);
        e.setOnFocusChangeListener((view, focused) ->
                background.setStroke(dp(focused ? 2 : 1), focused ? tokens.focusRing : tokens.inkMuted));
        e.setInputType(multiline
                ? android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
                : android.text.InputType.TYPE_CLASS_TEXT);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            e.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        }
        return e;
    }

    public GradientDrawable surface(int color) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(18));
        d.setStroke(dp(tokens.outlineStrokeDp), tokens.outline);
        return d;
    }
}
