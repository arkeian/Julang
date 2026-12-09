package com.example.julang.rework.design;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.drawable.GradientDrawable;
import android.util.AttributeSet;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.ColorUtils;

import com.example.julang.R;
import com.example.julang.rework.core.contracts.DesignTokenContract;
import com.example.julang.rework.core.contracts.PreferencesContract;
import com.example.julang.rework.mascot.JulangMascotView;
import com.example.julang.rework.mascot.MascotAnimationState;

/**
 * Full-page offline experience depicting Julang lost in the jungle holding a folded map,
 * with clear Retry and Exit App actions rather than broken skeletons.
 */
public class JulangOfflineOverlayView extends FrameLayout {

    private final Paint canopyPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path canopyPathBack = new Path();
    private final Path canopyPathFront = new Path();

    private final View sceneBadge;
    private final JulangMascotView mascotView;
    private final TextView titleView;
    private final TextView bodyView;
    private final JulangTactileButton retryBtn;
    private final JulangTactileButton exitBtn;

    private JulangTokens tokens = JulangTokens.forVariant(DesignTokenContract.ThemeVariant.LIGHT);
    @Nullable private Runnable onRetry;

    public JulangOfflineOverlayView(@NonNull Context context) {
        this(context, null);
    }

    public JulangOfflineOverlayView(@NonNull Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public JulangOfflineOverlayView(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        setWillNotDraw(false);
        LayoutInflater.from(context).inflate(R.layout.rw_scene_jungle_offline, this, true);

        sceneBadge = findViewById(R.id.rw_offline_scene_badge);
        mascotView = findViewById(R.id.rw_offline_mascot);
        titleView = findViewById(R.id.rw_offline_title);
        bodyView = findViewById(R.id.rw_offline_body);
        retryBtn = findViewById(R.id.rw_offline_retry_btn);
        exitBtn = findViewById(R.id.rw_offline_exit_btn);

        mascotView.setBaselineLoopState(MascotAnimationState.LOST_MAP);

        retryBtn.setText(context.getString(R.string.rw_design_action_retry));
        retryBtn.setButtonStyle(JulangTactileButton.Style.PRIMARY);
        retryBtn.setOnClickListener(v -> {
            if (onRetry != null) {
                onRetry.run();
            }
        });

        exitBtn.setText(context.getString(R.string.rw_design_exit_app));
        exitBtn.setButtonStyle(JulangTactileButton.Style.SECONDARY);
        exitBtn.setOnClickListener(v -> {
            if (getContext() instanceof Activity) {
                ((Activity) getContext()).finishAffinity();
            }
        });

        applyTokens(tokens, PreferencesContract.PreferencesSnapshot.defaults(), 1.0f);
    }

    public void setOnRetryListener(@Nullable Runnable onRetry) {
        this.onRetry = onRetry;
    }

    public void setMessage(@Nullable CharSequence title, @Nullable CharSequence body) {
        if (title != null) {
            titleView.setText(title);
        }
        if (body != null) {
            bodyView.setText(body);
        }
    }

    public void applyTokens(
            @NonNull JulangTokens tokens,
            @NonNull PreferencesContract.PreferencesSnapshot snap,
            float fontScale) {
        this.tokens = tokens;
        boolean isDark = tokens.variant == DesignTokenContract.ThemeVariant.DARK
                || tokens.variant == DesignTokenContract.ThemeVariant.HIGH_CONTRAST_DARK;
        setBackgroundColor(tokens.canvas);

        GradientDrawable badgeBg = new GradientDrawable();
        badgeBg.setShape(GradientDrawable.OVAL);
        badgeBg.setColor(ColorUtils.setAlphaComponent(tokens.primary, isDark ? 36 : 24));
        badgeBg.setStroke(dp(1.5f), ColorUtils.setAlphaComponent(tokens.primary, isDark ? 92 : 64));
        sceneBadge.setBackground(badgeBg);

        mascotView.applyPreferences(snap);
        titleView.setTextColor(tokens.ink);
        bodyView.setTextColor(tokens.inkMuted);
        retryBtn.applyTokens(tokens, snap.reducedMotion, snap.hapticsEnabled, snap.soundFeedbackEnabled,
                snap.largerTouchTargets, fontScale);
        exitBtn.applyTokens(tokens, snap.reducedMotion, snap.hapticsEnabled, snap.soundFeedbackEnabled,
                snap.largerTouchTargets, fontScale);
        invalidate();
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0f || h <= 0f) {
            return;
        }
        boolean isDark = tokens.variant == DesignTokenContract.ThemeVariant.DARK
                || tokens.variant == DesignTokenContract.ThemeVariant.HIGH_CONTRAST_DARK;

        canopyPathBack.reset();
        canopyPathBack.moveTo(0f, h * 0.84f);
        canopyPathBack.quadTo(w * 0.25f, h * 0.76f, w * 0.52f, h * 0.83f);
        canopyPathBack.quadTo(w * 0.78f, h * 0.89f, w, h * 0.79f);
        canopyPathBack.lineTo(w, h);
        canopyPathBack.lineTo(0f, h);
        canopyPathBack.close();
        canopyPaint.setColor(ColorUtils.setAlphaComponent(tokens.primary, isDark ? 26 : 18));
        canvas.drawPath(canopyPathBack, canopyPaint);

        canopyPathFront.reset();
        canopyPathFront.moveTo(0f, h * 0.90f);
        canopyPathFront.quadTo(w * 0.32f, h * 0.84f, w * 0.65f, h * 0.91f);
        canopyPathFront.quadTo(w * 0.86f, h * 0.95f, w, h * 0.88f);
        canopyPathFront.lineTo(w, h);
        canopyPathFront.lineTo(0f, h);
        canopyPathFront.close();
        canopyPaint.setColor(ColorUtils.setAlphaComponent(tokens.primary, isDark ? 42 : 28));
        canvas.drawPath(canopyPathFront, canopyPaint);
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
