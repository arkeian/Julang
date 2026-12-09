package com.example.julang.rework.design;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.SoundEffectConstants;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.res.ResourcesCompat;

import com.example.julang.R;

/**
 * Duolingo-inspired tactile bottom-lipped button respecting 48dp/56dp targets,
 * high-contrast outlines, keyboard focus rings, sound/haptics toggles, and reduced motion.
 */
public class JulangTactileButton extends FrameLayout {

    public enum Style {
        PRIMARY,
        SECONDARY
    }

    private final TextView labelView;
    private Style buttonStyle = Style.PRIMARY;
    private JulangTokens tokens = JulangTokens.forVariant(
            com.example.julang.rework.core.contracts.DesignTokenContract.ThemeVariant.LIGHT);
    private boolean reducedMotion;
    private boolean hapticsEnabled = true;
    private boolean soundEnabled = true;
    private float textScaleMultiplier = 1.0f;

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

        labelView = new TextView(context);
        labelView.setGravity(Gravity.CENTER);
        labelView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        labelView.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        int padH = dp(16);
        int padV = dp(10);
        labelView.setPadding(padH, padV, padH, padV);
        LayoutParams lp = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.CENTER;
        addView(labelView, lp);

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
        super.setEnabled(enabled);
        renderBackground(false);
    }

    @Override
    public boolean performClick() {
        if (soundEnabled) {
            playSoundEffect(SoundEffectConstants.CLICK);
        }
        return super.performClick();
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (!isEnabled()) {
            return super.onTouchEvent(event);
        }
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                renderBackground(true);
                if (!reducedMotion) {
                    animate().scaleX(0.97f).scaleY(0.97f).setDuration(90L).start();
                    labelView.setTranslationY(dp(1));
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
                labelView.setTranslationY(0f);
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
                labelView.setTranslationY(0f);
                return true;
            default:
                return super.onTouchEvent(event);
        }
    }

    @Override
    public CharSequence getAccessibilityClassName() {
        return Button.class.getName();
    }

    private void renderBackground(boolean pressed) {
        boolean animatePress = pressed && !reducedMotion;
        int radius = dp(12);
        int lip = dp(animatePress ? 1 : 2);
        int bgColor;
        int lipColor;
        int textColor;
        int strokeColor = hasFocus() ? tokens.focusRing : tokens.outline;
        int strokeWidth = hasFocus() ? dp(2) : dp(tokens.outlineStrokeDp);

        if (!isEnabled()) {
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
        if (hasFocus() || buttonStyle == Style.SECONDARY || !isEnabled()) {
            faceDrawable.setStroke(strokeWidth, strokeColor);
        }

        LayerDrawable layered = new LayerDrawable(new Drawable[]{lipDrawable, faceDrawable});
        layered.setLayerInset(1, 0, animatePress ? dp(2) : 0, 0, lip);
        setBackground(layered);
        labelView.setTextColor(textColor);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
