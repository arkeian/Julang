package com.example.julang.rework.design;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.julang.rework.core.contracts.DesignTokenContract;

/**
 * Reusable typographic pill chip with 48dp accessible hit target, clean neutral resting surface,
 * and vibrant brand primary fill ONLY when active. Replaces neon AI-styled tags.
 */
public class JulangFilterChip extends FrameLayout {

    private final TextView pillLabel;
    private JulangTokens tokens = JulangTokens.forVariant(DesignTokenContract.ThemeVariant.LIGHT);
    private float fontScaleMultiplier = 1.0f;
    private boolean chipSelected = false;

    public JulangFilterChip(@NonNull Context context) {
        this(context, null);
    }

    public JulangFilterChip(@NonNull Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public JulangFilterChip(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        setClickable(true);
        setFocusable(true);
        setMinimumHeight(dp(48));
        setPadding(0, dp(5), dp(8), dp(5));

        pillLabel = new TextView(context);
        pillLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        pillLabel.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        pillLabel.setGravity(Gravity.CENTER);
        pillLabel.setMinHeight(dp(36));
        pillLabel.setPadding(dp(14), dp(7), dp(14), dp(7));
        pillLabel.setSingleLine(true);

        LayoutParams lp = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        addView(pillLabel, lp);
        render();
    }

    public void setText(@NonNull CharSequence text) {
        pillLabel.setText(text);
        setContentDescription(text);
    }

    public void setCategoryIcon(int resource, int color) {
        android.graphics.drawable.Drawable icon = androidx.appcompat.content.res.AppCompatResources
                .getDrawable(getContext(), resource);
        if (icon == null) return;
        icon = icon.mutate();
        icon.setTint(color);
        icon.setBounds(0, 0, dp(18), dp(18));
        pillLabel.setCompoundDrawablesRelative(icon, null, null, null);
        pillLabel.setCompoundDrawablePadding(dp(6));
    }

    public void setChipSelected(boolean selected) {
        if (this.chipSelected != selected) {
            this.chipSelected = selected;
            setSelected(selected);
            render();
        }
    }

    public boolean isChipSelected() {
        return chipSelected;
    }

    public void applyTokens(@NonNull JulangTokens tokens, float fontScaleMultiplier) {
        this.tokens = tokens;
        this.fontScaleMultiplier = Math.max(0.85f, Math.min(2.0f, fontScaleMultiplier));
        pillLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f * this.fontScaleMultiplier);
        render();
    }

    private void render() {
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setCornerRadius(dp(18));
        if (chipSelected) {
            bg.setColor(tokens.primary);
            bg.setStroke(dp(tokens.outlineStrokeDp), tokens.primary);
            pillLabel.setTextColor(tokens.onPrimary);
        } else {
            bg.setColor(tokens.surface);
            bg.setStroke(dp(tokens.outlineStrokeDp), tokens.outline);
            pillLabel.setTextColor(tokens.ink);
        }
        android.graphics.drawable.Drawable icon = pillLabel.getCompoundDrawablesRelative()[0];
        if (icon != null) icon.setTint(chipSelected ? tokens.onPrimary : 0xFF0B7D4B);
        pillLabel.setBackground(bg);
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}

