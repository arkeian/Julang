package com.example.julang.rework.design;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.provider.Settings;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.LinearInterpolator;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.ColorUtils;

import com.example.julang.rework.core.contracts.DesignTokenContract;

/**
 * Lightweight skeleton shimmer placeholder surface supporting light, dark, high-contrast,
 * and reduced-motion accessibility modes.
 */
public class JulangShimmerView extends View {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Matrix shaderMatrix = new Matrix();
    private LinearGradient gradient;
    private ValueAnimator animator;
    private float cornerRadiusPx;
    private int baseColor;
    private int highlightColor;
    private float shimmerFraction = -1f;
    private boolean reducedMotion = false;

    public JulangShimmerView(@NonNull Context context) {
        this(context, null);
    }

    public JulangShimmerView(@NonNull Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public JulangShimmerView(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        cornerRadiusPx = dp(12);
        applyTokens(JulangTokens.forVariant(DesignTokenContract.ThemeVariant.LIGHT));
    }

    public void setCornerRadiusDp(float dpRadius) {
        this.cornerRadiusPx = dp(dpRadius);
        invalidate();
    }

    public void setReducedMotion(boolean reducedMotion) {
        this.reducedMotion = reducedMotion;
        syncAnimator();
        invalidate();
    }

    public void applyTokens(@NonNull JulangTokens tokens) {
        boolean isDark = tokens.variant == DesignTokenContract.ThemeVariant.DARK
                || tokens.variant == DesignTokenContract.ThemeVariant.HIGH_CONTRAST_DARK;
        baseColor = ColorUtils.blendARGB(tokens.surface, tokens.outline, isDark ? 0.35f : 0.42f);
        highlightColor = ColorUtils.blendARGB(tokens.surfaceElevated, tokens.canvas, isDark ? 0.12f : 0.38f);
        rebuildShader(getWidth());
        invalidate();
    }

    private void rebuildShader(int width) {
        int span = Math.max(dp(120), width);
        gradient = new LinearGradient(
                0f, 0f, span, 0f,
                new int[]{baseColor, highlightColor, baseColor},
                new float[]{0f, 0.5f, 1f},
                Shader.TileMode.CLAMP);
        paint.setShader(gradient);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        rect.set(0f, 0f, w, h);
        rebuildShader(w);
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        if (getWidth() <= 0 || getHeight() <= 0) {
            return;
        }
        if (reducedMotion || gradient == null) {
            paint.setShader(null);
            paint.setColor(baseColor);
            canvas.drawRoundRect(rect, cornerRadiusPx, cornerRadiusPx, paint);
            return;
        }
        float w = getWidth();
        float dx = (-w) + (2f * w * shimmerFraction);
        shaderMatrix.setTranslate(dx, 0f);
        gradient.setLocalMatrix(shaderMatrix);
        paint.setShader(gradient);
        canvas.drawRoundRect(rect, cornerRadiusPx, cornerRadiusPx, paint);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        syncAnimator();
    }

    @Override
    protected void onDetachedFromWindow() {
        stopAnimator();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onVisibilityChanged(@NonNull View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        if (visibility == VISIBLE) {
            syncAnimator();
        } else {
            stopAnimator();
        }
    }

    private void syncAnimator() {
        float scale = 1f;
        try {
            scale = Settings.Global.getFloat(
                    getContext().getContentResolver(), Settings.Global.ANIMATOR_DURATION_SCALE, 1f);
        } catch (Exception ignored) {
            // Fall back to reducedMotion flag only
        }
        if (reducedMotion || scale == 0f || getVisibility() != VISIBLE || !isAttachedToWindow()) {
            stopAnimator();
            return;
        }
        if (animator == null) {
            animator = ValueAnimator.ofFloat(0f, 1f);
            animator.setDuration(1150L);
            animator.setRepeatCount(ValueAnimator.INFINITE);
            animator.setInterpolator(new LinearInterpolator());
            animator.addUpdateListener(a -> {
                shimmerFraction = (float) a.getAnimatedValue();
                invalidate();
            });
            animator.start();
        } else if (!animator.isRunning()) {
            animator.start();
        }
    }

    private void stopAnimator() {
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}

