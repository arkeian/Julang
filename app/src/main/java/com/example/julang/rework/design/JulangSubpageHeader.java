package com.example.julang.rework.design;

import android.content.Context;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;

import com.example.julang.R;
import com.example.julang.rework.core.contracts.DesignTokenContract;

/**
 * Consistent subpage top bar featuring a 48x48dp back arrow, crisp heading,
 * optional muted subtitle, optional right utility action, and subtle bottom divider.
 */
public class JulangSubpageHeader extends LinearLayout {

    private final LinearLayout barRow;
    private final ImageButton backBtn;
    private final TextView titleView;
    private final TextView subtitleView;
    private final ImageButton trailingBtn;
    private final View divider;
    private JulangTokens tokens = JulangTokens.forVariant(DesignTokenContract.ThemeVariant.LIGHT);

    public JulangSubpageHeader(@NonNull Context context) {
        this(context, null);
    }

    public JulangSubpageHeader(@NonNull Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public JulangSubpageHeader(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        setOrientation(VERTICAL);

        barRow = new LinearLayout(context);
        barRow.setOrientation(HORIZONTAL);
        barRow.setGravity(Gravity.CENTER_VERTICAL);
        barRow.setMinimumHeight(dp(56));
        barRow.setPadding(dp(8), dp(6), dp(8), dp(6));

        backBtn = new ImageButton(context);
        backBtn.setImageResource(R.drawable.rw_design_ic_arrow_back);
        backBtn.setBackground(null);
        backBtn.setScaleType(ImageButton.ScaleType.CENTER);
        backBtn.setContentDescription(context.getString(R.string.rw_design_back));
        barRow.addView(backBtn, new LayoutParams(dp(48), dp(48)));

        LinearLayout titleCol = new LinearLayout(context);
        titleCol.setOrientation(VERTICAL);
        titleCol.setPadding(dp(6), 0, dp(6), 0);

        titleView = new TextView(context);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f);
        titleView.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        titleView.setMaxLines(1);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        ViewCompat.setAccessibilityHeading(titleView, true);
        titleCol.addView(titleView, new LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

        subtitleView = new TextView(context);
        subtitleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        subtitleView.setMaxLines(1);
        subtitleView.setEllipsize(TextUtils.TruncateAt.END);
        subtitleView.setVisibility(GONE);
        titleCol.addView(subtitleView, new LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

        barRow.addView(titleCol, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));

        trailingBtn = new ImageButton(context);
        trailingBtn.setBackground(null);
        trailingBtn.setScaleType(ImageButton.ScaleType.CENTER);
        trailingBtn.setVisibility(GONE);
        barRow.addView(trailingBtn, new LayoutParams(dp(48), dp(48)));

        addView(barRow, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

        divider = new View(context);
        divider.setAlpha(0.55f);
        addView(divider, new LayoutParams(LayoutParams.MATCH_PARENT, Math.max(1, dp(1))));

        applyTokens(tokens, 1.0f);
    }

    public void setTitle(@NonNull CharSequence title) {
        titleView.setText(title);
    }

    public void setSubtitle(@Nullable CharSequence subtitle) {
        if (subtitle == null || subtitle.length() == 0) {
            subtitleView.setVisibility(GONE);
        } else {
            subtitleView.setText(subtitle);
            subtitleView.setVisibility(VISIBLE);
        }
    }

    public void setOnBackClickListener(@Nullable OnClickListener listener) {
        backBtn.setOnClickListener(listener);
    }

    public void setTrailingAction(
            @DrawableRes int iconRes,
            @NonNull CharSequence contentDescription,
            @Nullable OnClickListener listener) {
        trailingBtn.setImageResource(iconRes);
        trailingBtn.setContentDescription(contentDescription);
        trailingBtn.setOnClickListener(listener);
        trailingBtn.setVisibility(VISIBLE);
    }

    public void clearTrailingAction() {
        trailingBtn.setVisibility(GONE);
        trailingBtn.setOnClickListener(null);
    }

    public void applyTokens(@NonNull JulangTokens tokens, float fontScaleMultiplier) {
        this.tokens = tokens;
        float scale = Math.max(0.85f, Math.min(2.0f, fontScaleMultiplier));
        setBackgroundColor(tokens.surface);
        backBtn.setColorFilter(tokens.ink);
        trailingBtn.setColorFilter(tokens.inkMuted);
        titleView.setTextColor(tokens.ink);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f * scale);
        subtitleView.setTextColor(tokens.inkMuted);
        subtitleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f * scale);
        divider.setBackgroundColor(tokens.outline);
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}

