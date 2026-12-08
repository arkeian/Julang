package com.example.julang.rework.design;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.SoundEffectConstants;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.example.julang.R;
import com.example.julang.rework.shell.ReworkTab;

import java.util.EnumMap;
import java.util.Map;

/**
 * Five-tab bottom navigation shell prototype (Peta, Jelajah, AI center, Diskusi, Pengaturan)
 * with paired outlined/filled vector icons, pill indicator, focus rings, sound toggle, and safe insets ([D014]).
 */
public class JulangBottomNavShellView extends LinearLayout {

    public interface OnTabSelectedListener {
        void onTabSelected(ReworkTab tab);
    }

    private final Map<ReworkTab, TabHolder> holders = new EnumMap<>(ReworkTab.class);
    private ReworkTab selectedTab = ReworkTab.MAP;
    private JulangTokens tokens = JulangTokens.forVariant(
            com.example.julang.rework.core.contracts.DesignTokenContract.ThemeVariant.LIGHT);
    private float fontScaleMultiplier = 1.0f;
    private boolean soundEnabled = true;
    private OnTabSelectedListener listener;

    private static final class TabHolder {
        final LinearLayout container;
        final ImageView icon;
        final TextView label;
        final int outlineIcon;
        final int filledIcon;

        TabHolder(LinearLayout container, ImageView icon, TextView label, int outlineIcon, int filledIcon) {
            this.container = container;
            this.icon = icon;
            this.label = label;
            this.outlineIcon = outlineIcon;
            this.filledIcon = filledIcon;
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
        setOrientation(HORIZONTAL);
        setGravity(Gravity.CENTER_VERTICAL);
        setMinimumHeight(dp(68));

        addTab(ReworkTab.MAP, R.string.rw_design_tab_map,
                R.drawable.rw_design_ic_nav_map_outline, R.drawable.rw_design_ic_nav_map_filled);
        addTab(ReworkTab.DISCOVER, R.string.rw_design_tab_discover,
                R.drawable.rw_design_ic_nav_discover_outline, R.drawable.rw_design_ic_nav_discover_filled);
        addTab(ReworkTab.AI, R.string.rw_design_tab_ai,
                R.drawable.rw_design_ic_nav_ai_outline, R.drawable.rw_design_ic_nav_ai_filled);
        addTab(ReworkTab.COMMUNITY, R.string.rw_design_tab_community,
                R.drawable.rw_design_ic_nav_community_outline, R.drawable.rw_design_ic_nav_community_filled);
        addTab(ReworkTab.SETTINGS, R.string.rw_design_tab_settings,
                R.drawable.rw_design_ic_nav_settings_outline, R.drawable.rw_design_ic_nav_settings_filled);

        ViewCompat.setOnApplyWindowInsetsListener(this, (v, insets) -> {
            int bottom = insets.getInsets(WindowInsetsCompat.Type.systemBars()).bottom;
            setPadding(dp(4), dp(6), dp(4), dp(6) + bottom);
            return insets;
        });

        render();
    }

    private void addTab(ReworkTab tab, int labelRes, int outlineRes, int filledRes) {
        Context ctx = getContext();
        LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(VERTICAL);
        col.setGravity(Gravity.CENTER);
        col.setClickable(true);
        col.setFocusable(true);
        col.setSoundEffectsEnabled(true);
        col.setMinimumHeight(dp(48));
        col.setMinimumWidth(dp(48));
        col.setPadding(dp(4), dp(4), dp(4), dp(4));
        String title = ctx.getString(labelRes);
        col.setContentDescription(title);

        ImageView iv = new ImageView(ctx);
        iv.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        int iconBox = tab == ReworkTab.AI ? dp(28) : dp(24);
        LayoutParams iconLp = new LayoutParams(iconBox, iconBox);
        iconLp.bottomMargin = dp(2);
        col.addView(iv, iconLp);

        TextView tv = new TextView(ctx);
        tv.setText(title);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        tv.setGravity(Gravity.CENTER);
        tv.setMaxLines(1);
        col.addView(tv, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));

        LayoutParams colLp = new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1.0f);
        addView(col, colLp);

        holders.put(tab, new TabHolder(col, iv, tv, outlineRes, filledRes));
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

    public void selectTab(ReworkTab tab) {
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

    public void applyTokens(JulangTokens tokens) {
        applyTokens(tokens, 1.0f, true);
    }

    public void applyTokens(JulangTokens tokens, float fontScaleMultiplier, boolean soundEnabled) {
        this.tokens = tokens;
        this.fontScaleMultiplier = Math.max(1.0f, Math.min(2.0f, fontScaleMultiplier));
        this.soundEnabled = soundEnabled;
        for (TabHolder h : holders.values()) {
            h.container.setSoundEffectsEnabled(soundEnabled);
        }
        render();
    }

    private void render() {
        setBackgroundColor(tokens.surface);
        float labelSp = Math.min(16f, 11f * fontScaleMultiplier);
        for (Map.Entry<ReworkTab, TabHolder> e : holders.entrySet()) {
            ReworkTab tab = e.getKey();
            TabHolder h = e.getValue();
            boolean active = tab == selectedTab;
            boolean focused = h.container.hasFocus();
            h.container.setSelected(active);
            h.icon.setImageResource(active ? h.filledIcon : h.outlineIcon);
            h.label.setTextSize(TypedValue.COMPLEX_UNIT_SP, labelSp);

            if (tab == ReworkTab.AI) {
                h.icon.setColorFilter(active ? tokens.onPrimary : tokens.primary);
                GradientDrawable pill = new GradientDrawable();
                pill.setShape(GradientDrawable.RECTANGLE);
                pill.setCornerRadius(dp(18));
                pill.setColor(active ? tokens.primary : tokens.primaryContainer);
                pill.setStroke(dp(focused ? 2 : tokens.outlineStrokeDp),
                        focused ? tokens.focusRing : (active ? tokens.primaryLip : tokens.outline));
                h.container.setBackground(pill);
                h.label.setTextColor(active ? tokens.onPrimary : tokens.onPrimaryContainer);
            } else {
                h.icon.setColorFilter(active ? tokens.primary : tokens.inkMuted);
                if (active || focused) {
                    GradientDrawable pill = new GradientDrawable();
                    pill.setShape(GradientDrawable.RECTANGLE);
                    pill.setCornerRadius(dp(16));
                    pill.setColor(active ? tokens.primaryContainer : tokens.surface);
                    if (focused) {
                        pill.setStroke(dp(2), tokens.focusRing);
                    }
                    h.container.setBackground(pill);
                    h.label.setTextColor(active ? tokens.onPrimaryContainer : tokens.inkMuted);
                } else {
                    h.container.setBackground(null);
                    h.label.setTextColor(tokens.inkMuted);
                }
            }
            h.label.setTypeface(null, active ? Typeface.BOLD : Typeface.NORMAL);
        }
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
