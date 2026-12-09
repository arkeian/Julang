package com.example.julang.rework.design;

import android.content.Context;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.julang.R;
import com.example.julang.rework.core.contracts.AppResult;

/**
 * Designed non-happy states (LOADING, EMPTY, ERROR, OFFLINE, PERMISSION_REQUIRED, STALE)
 * with plain Bahasa Indonesia recovery guidance and non-color-only iconography ([D020]).
 */
public class JulangStateView extends LinearLayout {

    private final ProgressBar progressBar;
    private final ImageView iconView;
    private final TextView titleView;
    private final TextView bodyView;
    private final JulangTactileButton actionButton;
    private JulangTokens tokens = JulangTokens.forVariant(
            com.example.julang.rework.core.contracts.DesignTokenContract.ThemeVariant.LIGHT);

    public JulangStateView(@NonNull Context context) {
        this(context, null);
    }

    public JulangStateView(@NonNull Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public JulangStateView(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER_HORIZONTAL);
        int pad = dp(20);
        setPadding(pad, pad, pad, pad);

        progressBar = new ProgressBar(context);
        progressBar.setVisibility(GONE);
        addView(progressBar, new LayoutParams(dp(40), dp(40)));

        iconView = new ImageView(context);
        iconView.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        LayoutParams iconLp = new LayoutParams(dp(48), dp(48));
        iconLp.bottomMargin = dp(12);
        addView(iconView, iconLp);

        titleView = new TextView(context);
        titleView.setGravity(Gravity.CENTER);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f);
        titleView.setTextAppearance(R.style.RwDesign_TextHeading);
        LayoutParams titleLp = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        titleLp.bottomMargin = dp(6);
        addView(titleView, titleLp);

        bodyView = new TextView(context);
        bodyView.setGravity(Gravity.CENTER);
        bodyView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        bodyView.setTextAppearance(R.style.RwDesign_TextBody);
        LayoutParams bodyLp = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        bodyLp.bottomMargin = dp(16);
        addView(bodyView, bodyLp);

        actionButton = new JulangTactileButton(context);
        actionButton.setText(context.getString(R.string.rw_design_action_retry));
        addView(actionButton, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
    }

    public void applyTokens(JulangTokens tokens, boolean reducedMotion, boolean hapticsEnabled,
                            boolean largeTargets, float textScaleMultiplier) {
        applyTokens(tokens, reducedMotion, hapticsEnabled, true, largeTargets, textScaleMultiplier);
    }

    public void applyTokens(JulangTokens tokens, boolean reducedMotion, boolean hapticsEnabled,
                            boolean soundEnabled, boolean largeTargets, float textScaleMultiplier) {
        this.tokens = tokens;
        titleView.setTextColor(tokens.ink);
        bodyView.setTextColor(tokens.inkMuted);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f * textScaleMultiplier);
        bodyView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f * textScaleMultiplier);
        actionButton.applyTokens(tokens, reducedMotion, hapticsEnabled, soundEnabled,
                largeTargets, textScaleMultiplier);
    }

    public void renderState(AppResult.State state, @Nullable String customBody,
                            @Nullable OnClickListener retryClickListener) {
        progressBar.setVisibility(state == AppResult.State.LOADING ? VISIBLE : GONE);
        iconView.setVisibility(state == AppResult.State.LOADING ? GONE : VISIBLE);

        int iconRes;
        int titleRes;
        int bodyRes;
        int tint = tokens.primary;
        switch (state) {
            case LOADING:
                iconRes = R.drawable.rw_design_ic_info_help;
                titleRes = R.string.rw_design_state_loading_title;
                bodyRes = R.string.rw_design_state_loading_body;
                break;
            case EMPTY:
                iconRes = R.drawable.rw_design_ic_search;
                titleRes = R.string.rw_design_state_empty_title;
                bodyRes = R.string.rw_design_state_empty_body;
                break;
            case OFFLINE:
                iconRes = R.drawable.rw_design_ic_offline;
                titleRes = R.string.rw_design_state_offline_title;
                bodyRes = R.string.rw_design_state_offline_body;
                tint = tokens.warning;
                break;
            case PERMISSION_REQUIRED:
                iconRes = R.drawable.rw_design_ic_privacy;
                titleRes = R.string.rw_design_state_permission_title;
                bodyRes = R.string.rw_design_state_permission_body;
                tint = tokens.warning;
                break;
            case STALE:
                iconRes = R.drawable.rw_design_ic_warning;
                titleRes = R.string.rw_design_state_stale_title;
                bodyRes = R.string.rw_design_state_stale_body;
                tint = tokens.warning;
                break;
            case UNAUTHORIZED:
                iconRes = R.drawable.rw_design_ic_error_circle;
                titleRes = R.string.rw_design_state_auth_title;
                bodyRes = R.string.rw_design_state_auth_body;
                tint = tokens.error;
                break;
            case ERROR:
            default:
                iconRes = R.drawable.rw_design_ic_error_circle;
                titleRes = R.string.rw_design_state_error_title;
                bodyRes = R.string.rw_design_state_error_body;
                tint = tokens.error;
                break;
        }
        iconView.setImageResource(iconRes);
        iconView.setColorFilter(tint);
        titleView.setText(titleRes);
        bodyView.setText(customBody != null && !customBody.trim().isEmpty()
                ? customBody : getContext().getString(bodyRes));

        boolean showAction = retryClickListener != null && state != AppResult.State.LOADING;
        actionButton.setVisibility(showAction ? VISIBLE : GONE);
        actionButton.setOnClickListener(retryClickListener);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
