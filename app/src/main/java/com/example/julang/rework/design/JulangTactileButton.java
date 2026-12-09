package com.example.julang.rework.design;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.SoundEffectConstants;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.julang.R;

/**
 * Duolingo-inspired tactile bottom-lipped button respecting 48dp/56dp targets,
 * high-contrast outlines, keyboard focus rings, sound/haptics toggles, double-tap
 * debounce, leading icon, LOADING/SUCCESS inline states, and reduced motion.
 */
public class JulangTactileButton extends FrameLayout {

    public enum Style {
        PRIMARY,
        SECONDARY
    }

    public enum ButtonState {
        IDLE,
        LOADING,
        SUCCESS
    }

    private static final long DEBOUNCE_MS = 450L;

    private final LinearLayout contentRow;
    private final ImageView iconView;
    private final ProgressBar progressBar;
    private final TextView labelView;

    private Style buttonStyle = Style.PRIMARY;
    private ButtonState buttonState = ButtonState.IDLE;
    @DrawableRes private int leadingIconRes = 0;
    private boolean preserveIconTint = false;
    private JulangTokens tokens = JulangTokens.forVariant(
            com.example.julang.rework.core.contracts.DesignTokenContract.ThemeVariant.LIGHT);
    private boolean reducedMotion;
    private boolean hapticsEnabled = true;
    private boolean soundEnabled = true;
    private float textScaleMultiplier = 1.0f;
    private long lastClickUptimeMs = 0L;

    public JulangTactileButton(@NonNull Context context) {
        this(context, null);
    }

    public JulangTactileButton(@NonNull Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public JulangTactileButton(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        setClickable(true);
        setFocusable(true);
        setSoundEffectsEnabled(true);
        setMinimumHeight(dp(48));
        setMinimumWidth(dp(48));

        contentRow = new LinearLayout(context);
        contentRow.setOrientation(LinearLayout.HORIZONTAL);
        contentRow.setGravity(Gravity.CENTER);
        contentRow.setPadding(dp(16), dp(10), dp(16), dp(10));

        progressBar = new ProgressBar(context, null, android.R.attr.progressBarStyleSmall);
        progressBar.setIndeterminate(true);
        progressBar.setVisibility(GONE);
        LinearLayout.LayoutParams pbLp = new LinearLayout.LayoutParams(dp(18), dp(18));
        pbLp.setMarginEnd(dp(8));
        contentRow.addView(progressBar, pbLp);

        iconView = new ImageView(context);
        iconView.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        iconView.setVisibility(GONE);
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(dp(18), dp(18));
        iconLp.setMarginEnd(dp(8));
        contentRow.addView(iconView, iconLp);

        labelView = new TextView(context);
        labelView.setGravity(Gravity.CENTER);
        labelView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        labelView.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        contentRow.addView(labelView, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        LayoutParams lp = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        addView(contentRow, lp);

        setOnFocusChangeListener((v, hasFocus) -> renderBackground(false));
        renderBackground(false);
    }

    public void setText(CharSequence text) {
        labelView.setText(text);
        setContentDescription(text);
    }

    public CharSequence getText() {
        return labelView.getText();
    }

    public void setButtonStyle(Style style) {
        this.buttonStyle = style == null ? Style.PRIMARY : style;
        renderBackground(false);
    }

    public void setLeadingIcon(@DrawableRes int iconRes) {
        setLeadingIcon(iconRes, false);
    }

    public void setLeadingIcon(@DrawableRes int iconRes, boolean preserveOriginalColors) {
        this.leadingIconRes = iconRes;
        this.preserveIconTint = preserveOriginalColors;
        renderStateViews();
        renderBackground(false);
    }

    public void setButtonState(@NonNull ButtonState state) {
        this.buttonState = state;
        super.setEnabled(state != ButtonState.LOADING);
        renderStateViews();
        renderBackground(false);
    }

    public ButtonState getButtonState() {
        return buttonState;
    }

    public void applyTokens(JulangTokens tokens, boolean reducedMotion, boolean hapticsEnabled,
                            boolean largeTarget, float textScaleMultiplier) {
        applyTokens(tokens, reducedMotion, hapticsEnabled, true, largeTarget, textScaleMultiplier);
    }

    public void applyTokens(JulangTokens tokens, boolean reducedMotion, boolean hapticsEnabled,
                            boolean soundEnabled, boolean largeTarget, float textScaleMultiplier) {
        this.tokens = tokens;
        this.reducedMotion = reducedMotion;
        this.hapticsEnabled = hapticsEnabled;
        this.soundEnabled = soundEnabled;
        setSoundEffectsEnabled(soundEnabled);
        this.textScaleMultiplier = Math.max(1.0f, Math.min(2.0f, textScaleMultiplier));
        setMinimumHeight(dp(largeTarget ? 56 : 48));
        labelView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f * this.textScaleMultiplier);
        renderBackground(false);
    }

    @Override
    public void setEnabled(boolean enabled) {
        super.setEnabled(enabled && buttonState != ButtonState.LOADING);
        renderBackground(false);
    }

    @Override
    public boolean performClick() {
        if (buttonState == ButtonState.LOADING) {
            return false;
        }
        long now = SystemClock.uptimeMillis();
        if (now - lastClickUptimeMs < DEBOUNCE_MS) {
            return false;
        }
        lastClickUptimeMs = now;
        if (soundEnabled) {
            playSoundEffect(SoundEffectConstants.CLICK);
        }
        return super.performClick();
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (!isEnabled() || buttonState == ButtonState.LOADING) {
            return super.onTouchEvent(event);
        }
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                renderBackground(true);
                if (!reducedMotion) {
                    animate().scaleX(0.97f).scaleY(0.97f).setDuration(90L).start();
                    contentRow.setTranslationY(dp(1));
                }
                return true;
            case MotionEvent.ACTION_UP:
                renderBackground(false);
                if (!reducedMotion) {
                    animate().scaleX(1f).scaleY(1f).setDuration(120L).start();
                } else {
                    setScaleX(1f);
                    setScaleY(1f);
                }
                contentRow.setTranslationY(0f);
                if (hapticsEnabled) {
                    performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                }
                if (event.getX() >= 0 && event.getX() <= getWidth()
                        && event.getY() >= 0 && event.getY() <= getHeight()) {
                    performClick();
                }
                return true;
            case MotionEvent.ACTION_CANCEL:
                renderBackground(false);
                setScaleX(1f);
                setScaleY(1f);
                contentRow.setTranslationY(0f);
                return true;
            default:
                return super.onTouchEvent(event);
        }
    }

    @Override
    public CharSequence getAccessibilityClassName() {
        return Button.class.getName();
    }

    private void renderStateViews() {
        if (buttonState == ButtonState.LOADING) {
            progressBar.setVisibility(VISIBLE);
            iconView.setVisibility(GONE);
        } else if (buttonState == ButtonState.SUCCESS) {
            progressBar.setVisibility(GONE);
            iconView.setImageResource(R.drawable.rw_design_ic_check_circle);
            iconView.setVisibility(VISIBLE);
        } else if (leadingIconRes != 0) {
            progressBar.setVisibility(GONE);
            iconView.setImageResource(leadingIconRes);
            iconView.setVisibility(VISIBLE);
        } else {
            progressBar.setVisibility(GONE);
            iconView.setVisibility(GONE);
        }
    }

    private void renderBackground(boolean pressed) {
        boolean animatePress = pressed && !reducedMotion;
        int radius = dp(14);
        int lip = dp(animatePress ? 1 : 2);
        int bgColor;
        int lipColor;
        int textColor;
        int strokeColor = hasFocus() ? tokens.focusRing : tokens.outline;
        int strokeWidth = hasFocus() ? dp(2) : dp(tokens.outlineStrokeDp);

        if (!isEnabled() && buttonState != ButtonState.LOADING) {
            bgColor = tokens.disabledBg;
            lipColor = tokens.outline;
            textColor = tokens.disabledInk;
            lip = dp(1);
        } else if (buttonStyle == Style.PRIMARY) {
            bgColor = tokens.primary;
            lipColor = tokens.primaryLip;
            textColor = tokens.onPrimary;
        } else {
            bgColor = tokens.surface;
            lipColor = tokens.outline;
            textColor = tokens.ink;
        }

        GradientDrawable lipDrawable = new GradientDrawable();
        lipDrawable.setShape(GradientDrawable.RECTANGLE);
        lipDrawable.setCornerRadius(radius);
        lipDrawable.setColor(lipColor);

        GradientDrawable faceDrawable = new GradientDrawable();
        faceDrawable.setShape(GradientDrawable.RECTANGLE);
        faceDrawable.setCornerRadius(radius);
        faceDrawable.setColor(bgColor);
        if (hasFocus() || buttonStyle == Style.SECONDARY || (!isEnabled() && buttonState != ButtonState.LOADING)) {
            faceDrawable.setStroke(strokeWidth, strokeColor);
        }

        LayerDrawable layered = new LayerDrawable(new Drawable[]{lipDrawable, faceDrawable});
        layered.setLayerInset(1, 0, animatePress ? dp(2) : 0, 0, lip);
        setBackground(layered);
        labelView.setTextColor(textColor);
        if (preserveIconTint && buttonState == ButtonState.IDLE) {
            iconView.clearColorFilter();
        } else {
            iconView.setColorFilter(textColor);
        }
        progressBar.setIndeterminateTintList(ColorStateList.valueOf(textColor));
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
