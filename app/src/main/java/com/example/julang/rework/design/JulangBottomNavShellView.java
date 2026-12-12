package com.example.julang.rework.design;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.SoundEffectConstants;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.ColorUtils;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.example.julang.R;
import com.example.julang.rework.core.contracts.DesignTokenContract;
import com.example.julang.rework.shell.ReworkTab;

import java.util.EnumMap;
import java.util.Map;

/**
 * Five-tab bottom navigation bar with a sculpted cubic-Bezier center arch cradling
 * a prominent circular emerald AI orb, compact inner active pills on side tabs,
 * fixed-weight labels to avoid selection twitch, and preserved system bottom insets.
 */
public class JulangBottomNavShellView extends FrameLayout {

    public interface OnTabSelectedListener {
        void onTabSelected(ReworkTab tab);
    }

    private static final int ARCH_RISE_DP = 16;
    private static final int DECK_HEIGHT_DP = 74;

    private final LinearLayout row;
    private final Map<ReworkTab, TabHolder> holders = new EnumMap<>(ReworkTab.class);
    private final Paint surfacePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint orbShadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path archFillPath = new Path();
    private final Path archStrokePath = new Path();

    private ReworkTab selectedTab = ReworkTab.MAP;
    private JulangTokens tokens = JulangTokens.forVariant(DesignTokenContract.ThemeVariant.LIGHT);
    private float fontScaleMultiplier = 1.0f;
    private boolean soundEnabled = true;
    private boolean reducedMotion = false;
    private int systemBottomInsetPx = 0;
    private OnTabSelectedListener listener;

    private static final class TabHolder {
        final LinearLayout container;
        final FrameLayout indicatorOrOrb;
        final ImageView icon;
        final TextView label;
        final int outlineIcon;
        final int filledIcon;
        final boolean isCenterOrb;

        TabHolder(
                LinearLayout container,
                FrameLayout indicatorOrOrb,
                ImageView icon,
                TextView label,
                int outlineIcon,
                int filledIcon,
                boolean isCenterOrb) {
            this.container = container;
            this.indicatorOrOrb = indicatorOrOrb;
            this.icon = icon;
            this.label = label;
            this.outlineIcon = outlineIcon;
            this.filledIcon = filledIcon;
            this.isCenterOrb = isCenterOrb;
        }
    }

    public JulangBottomNavShellView(@NonNull Context context) {
        this(context, null);
    }

    public JulangBottomNavShellView(@NonNull Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public JulangBottomNavShellView(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        setWillNotDraw(false);
        setClipChildren(false);
        setClipToPadding(false);

        surfacePaint.setStyle(Paint.Style.FILL);
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(Math.max(1f, dp(1)));
        orbShadowPaint.setStyle(Paint.Style.FILL);

        row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.BOTTOM);
        row.setClipChildren(false);
        row.setClipToPadding(false);
        addView(row, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

        addTab(ReworkTab.MAP, R.string.rw_design_tab_map,
                R.drawable.rw_design_ic_nav_map_outline, R.drawable.rw_design_ic_nav_map_filled, false);
        addTab(ReworkTab.DISCOVER, R.string.rw_design_tab_discover,
                R.drawable.rw_design_ic_nav_discover_outline, R.drawable.rw_design_ic_nav_discover_filled, false);
        addTab(ReworkTab.AI, R.string.rw_design_tab_ai,
                R.drawable.rw_design_ic_nav_ai_outline, R.drawable.rw_design_ic_nav_ai_filled, true);
        addTab(ReworkTab.COMMUNITY, R.string.rw_design_tab_community,
                R.drawable.rw_design_ic_nav_community_outline, R.drawable.rw_design_ic_nav_community_filled, false);
        addTab(ReworkTab.SETTINGS, R.string.rw_design_tab_settings,
                R.drawable.rw_design_ic_nav_settings_outline, R.drawable.rw_design_ic_nav_settings_filled, false);

        ViewCompat.setOnApplyWindowInsetsListener(this, (v, insets) -> {
            int bottom = insets.getInsets(WindowInsetsCompat.Type.systemBars()).bottom;
            setSystemBottomInset(bottom);
            return insets;
        });

        setSystemBottomInset(0);
        render();
    }

    public int getDeckHeightPx() {
        return Math.max(dp(DECK_HEIGHT_DP), getMeasuredHeight() - dp(ARCH_RISE_DP) - systemBottomInsetPx);
    }

    public int getArchRisePx() {
        return dp(ARCH_RISE_DP);
    }

    public void setSystemBottomInset(int bottomPx) {
        int clamped = Math.max(0, bottomPx);
        if (this.systemBottomInsetPx != clamped) {
            this.systemBottomInsetPx = clamped;
            row.setPadding(dp(6), 0, dp(6), clamped + dp(8));
            invalidate();
        } else {
            row.setPadding(dp(6), 0, dp(6), clamped + dp(8));
        }
    }

    private void addTab(ReworkTab tab, int labelRes, int outlineRes, int filledRes, boolean isCenterOrb) {
        Context ctx = getContext();
        LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL | Gravity.TOP);
        col.setClickable(true);
        col.setFocusable(true);
        col.setSoundEffectsEnabled(true);
        col.setClipChildren(false);
        col.setClipToPadding(false);
        col.setMinimumWidth(dp(48));

        String title = ctx.getString(labelRes);
        col.setContentDescription(title);

        // Math ensures all 5 labels share the exact same baseline:
        // Side tabs: 16dp (arch rise) + 8dp top + 32dp pill + 4dp gap = 60dp before label.
        // Center AI tab: 2dp top + 54dp orb + 4dp gap = 60dp before label.
        if (isCenterOrb) {
            col.setPadding(dp(2), dp(2), dp(2), dp(4));
        } else {
            col.setPadding(dp(2), dp(ARCH_RISE_DP + 8), dp(2), dp(4));
        }

        FrameLayout pillOrOrb = new FrameLayout(ctx);
        LinearLayout.LayoutParams boxLp;
        if (isCenterOrb) {
            boxLp = new LinearLayout.LayoutParams(dp(54), dp(54));
            boxLp.bottomMargin = dp(4);
        } else {
            boxLp = new LinearLayout.LayoutParams(dp(52), dp(32));
            boxLp.bottomMargin = dp(4);
        }
        col.addView(pillOrOrb, boxLp);

        ImageView iv = new ImageView(ctx);
        iv.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        int iconSize = dp(isCenterOrb ? 26 : 22);
        FrameLayout.LayoutParams iconLp = new FrameLayout.LayoutParams(iconSize, iconSize, Gravity.CENTER);
        pillOrOrb.addView(iv, iconLp);

        TextView tv = new TextView(ctx);
        tv.setText(title);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        // Fixed typeface weight guarantees zero glyph-width jump or tab jitter
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        tv.setGravity(Gravity.CENTER);
        tv.setMaxLines(2);
        tv.setPadding(dp(4), 0, dp(4), 0);
        tv.setEllipsize(TextUtils.TruncateAt.END);
        col.addView(tv, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        LinearLayout.LayoutParams colLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1.0f);
        row.addView(col, colLp);

        holders.put(tab, new TabHolder(col, pillOrOrb, iv, tv, outlineRes, filledRes, isCenterOrb));
        col.setOnFocusChangeListener((v, hasFocus) -> render());
        col.setOnClickListener(v -> {
            if (soundEnabled) {
                v.playSoundEffect(SoundEffectConstants.CLICK);
            }
            selectTab(tab);
        });
    }

    public void setOnTabSelectedListener(@Nullable OnTabSelectedListener listener) {
        this.listener = listener;
    }

    public void selectTab(@Nullable ReworkTab tab) {
        if (tab == null) {
            return;
        }
        selectedTab = tab;
        render();
        if (listener != null) {
            listener.onTabSelected(tab);
        }
    }

    public ReworkTab getSelectedTab() {
        return selectedTab;
    }

    public void applyTokens(JulangTokens tokens, float fontScaleMultiplier, boolean soundEnabled) {
        applyTokens(tokens, fontScaleMultiplier, soundEnabled, false);
    }

    public void applyTokens(
            JulangTokens tokens,
            float fontScaleMultiplier,
            boolean soundEnabled,
            boolean reducedMotion) {
        this.tokens = tokens;
        this.fontScaleMultiplier = Math.max(0.85f, Math.min(1.6f, fontScaleMultiplier));
        this.soundEnabled = soundEnabled;
        this.reducedMotion = reducedMotion;
        setSoundEffectsEnabled(soundEnabled);
        render();
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0f || h <= 0f) {
            return;
        }
        float archTop = dp(1);
        float deckY = dp(ARCH_RISE_DP);
        float cx = w * 0.5f;
        float archHalfSpan = dp(44);
        float shoulderSpread = dp(20);
        float leftJoin = Math.max(0f, cx - archHalfSpan);
        float rightJoin = Math.min(w, cx + archHalfSpan);

        surfacePaint.setColor(tokens.surface);
        borderPaint.setColor(tokens.outline);

        archStrokePath.reset();
        archStrokePath.moveTo(0f, deckY);
        archStrokePath.lineTo(leftJoin, deckY);
        archStrokePath.cubicTo(
                leftJoin + shoulderSpread, deckY,
                cx - dp(26), archTop,
                cx, archTop);
        archStrokePath.cubicTo(
                cx + dp(26), archTop,
                rightJoin - shoulderSpread, deckY,
                rightJoin, deckY);
        archStrokePath.lineTo(w, deckY);

        archFillPath.reset();
        archFillPath.addPath(archStrokePath);
        archFillPath.lineTo(w, h);
        archFillPath.lineTo(0f, h);
        archFillPath.close();

        canvas.drawPath(archFillPath, surfacePaint);
        canvas.drawPath(archStrokePath, borderPaint);
    }

    private void render() {
        boolean isDark = tokens.variant == DesignTokenContract.ThemeVariant.DARK
                || tokens.variant == DesignTokenContract.ThemeVariant.HIGH_CONTRAST_DARK;
        int sideActivePill = ColorUtils.setAlphaComponent(tokens.primary, isDark ? 56 : 34);

        for (Map.Entry<ReworkTab, TabHolder> entry : holders.entrySet()) {
            ReworkTab tab = entry.getKey();
            TabHolder holder = entry.getValue();
            boolean selected = tab == selectedTab;

            holder.label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f * fontScaleMultiplier);
            holder.label.setMinLines(getResources().getConfiguration().fontScale * fontScaleMultiplier > 1.3f ? 2 : 1);
            holder.container.setSelected(selected);

            if (holder.isCenterOrb) {
                holder.icon.setImageResource(selected ? holder.filledIcon : holder.outlineIcon);
                holder.icon.setColorFilter(tokens.onPrimary);

                GradientDrawable orbBg = new GradientDrawable();
                orbBg.setShape(GradientDrawable.OVAL);
                orbBg.setColor(tokens.primary);
                int collarColor = holder.container.hasFocus()
                        ? tokens.focusRing
                        : (selected ? tokens.primaryLip : tokens.surface);
                orbBg.setStroke(dp(selected ? 2 : 2), collarColor);
                holder.indicatorOrOrb.setBackground(orbBg);
                holder.indicatorOrOrb.setElevation(dp(selected ? 8 : 5));
                float targetScale = selected ? 1.05f : 1.0f;
                if (reducedMotion) {
                    holder.indicatorOrOrb.setScaleX(targetScale);
                    holder.indicatorOrOrb.setScaleY(targetScale);
                } else {
                    holder.indicatorOrOrb.animate().scaleX(targetScale).scaleY(targetScale).setDuration(160L).start();
                }
                holder.label.setTextColor(selected ? tokens.primary : tokens.inkMuted);
            } else {
                holder.icon.setImageResource(selected ? holder.filledIcon : holder.outlineIcon);
                holder.icon.setColorFilter(selected ? tokens.primary : tokens.inkMuted);
                holder.label.setTextColor(selected ? tokens.primary : tokens.inkMuted);

                if (selected || holder.container.hasFocus()) {
                    GradientDrawable pill = new GradientDrawable();
                    pill.setShape(GradientDrawable.RECTANGLE);
                    pill.setCornerRadius(dp(16));
                    pill.setColor(selected ? sideActivePill : 0x00000000);
                    if (holder.container.hasFocus()) {
                        pill.setStroke(dp(2), tokens.focusRing);
                    }
                    holder.indicatorOrOrb.setBackground(pill);
                } else {
                    holder.indicatorOrOrb.setBackground(null);
                }
            }
        }
        invalidate();
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
