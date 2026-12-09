package com.example.julang.rework.settings;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.HapticFeedbackConstants;
import android.view.LayoutInflater;
import android.view.SoundEffectConstants;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.view.ViewCompat;
import androidx.core.widget.TextViewCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.example.julang.R;
import com.example.julang.rework.design.JulangTokens;
import com.google.android.material.materialswitch.MaterialSwitch;

import java.util.ArrayList;
import java.util.List;

/**
 * Accessible RecyclerView adapter rendering categorized Settings rows with live tokens and handedness.
 */
public final class SettingsAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

    public interface Listener {
        void onToggleChanged(SettingsCatalog.Item item, boolean newValue);
        void onItemActivated(SettingsCatalog.Item item);
    }

    private static final int TYPE_HEADER = 0;
    private static final int TYPE_ITEM = 1;

    private final List<SettingsSearchFilter.Row> rows = new ArrayList<>();
    private final Listener listener;
    private JulangTokens tokens;
    private AccessibilityEffectApplier.AppliedProfile profile;
    private String languageTag = "id";

    public SettingsAdapter(JulangTokens tokens, AccessibilityEffectApplier.AppliedProfile profile, Listener listener) {
        this.tokens = tokens;
        this.profile = profile;
        this.listener = listener;
    }

    public void submit(List<SettingsSearchFilter.Row> newRows, JulangTokens tokens,
                       AccessibilityEffectApplier.AppliedProfile profile) {
        submit(newRows, tokens, profile, "id");
    }

    public void submit(List<SettingsSearchFilter.Row> newRows, JulangTokens tokens,
                       AccessibilityEffectApplier.AppliedProfile profile, String languageTag) {
        this.rows.clear();
        this.rows.addAll(newRows);
        this.tokens = tokens;
        this.profile = profile;
        this.languageTag = languageTag == null ? "id" : languageTag;
        notifyDataSetChanged();
    }

    @Override
    public int getItemViewType(int position) {
        return rows.get(position).isHeader ? TYPE_HEADER : TYPE_ITEM;
    }

    @Override
    public int getItemCount() {
        return rows.size();
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LayoutInflater inf = LayoutInflater.from(parent.getContext());
        if (viewType == TYPE_HEADER) {
            return new HeaderHolder(inf.inflate(R.layout.rw_settings_item_header, parent, false));
        }
        return new ItemHolder(inf.inflate(R.layout.rw_settings_item_row, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        SettingsSearchFilter.Row row = rows.get(position);
        if (row.isHeader) {
            HeaderHolder hh = (HeaderHolder) holder;
            hh.title.setText(row.category.localizedTitle(languageTag));
            hh.title.setTextColor(tokens.ink);
            hh.title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f * profile.fontScaleMultiplier);
            TextViewCompat.setLineHeight(hh.title, Math.round(hh.title.getTextSize() * 1.32f));
        } else {
            ((ItemHolder) holder).bind(row.item, tokens, profile, listener);
        }
    }

    static final class HeaderHolder extends RecyclerView.ViewHolder {
        final TextView title;

        HeaderHolder(@NonNull View itemView) {
            super(itemView);
            title = itemView.findViewById(R.id.rw_settings_header_title);
            ViewCompat.setAccessibilityHeading(title, true);
        }
    }

    static final class ItemHolder extends RecyclerView.ViewHolder {
        final LinearLayout root;
        final ImageView icon;
        final View textCol;
        final TextView title;
        final TextView subtitle;
        final TextView status;
        final MaterialSwitch toggle;
        final ImageView chevron;

        ItemHolder(@NonNull View itemView) {
            super(itemView);
            root = itemView.findViewById(R.id.rw_settings_row_root);
            icon = itemView.findViewById(R.id.rw_settings_row_icon);
            textCol = itemView.findViewById(R.id.rw_settings_row_text_col);
            title = itemView.findViewById(R.id.rw_settings_row_title);
            subtitle = itemView.findViewById(R.id.rw_settings_row_subtitle);
            status = itemView.findViewById(R.id.rw_settings_row_status);
            toggle = itemView.findViewById(R.id.rw_settings_row_switch);
            chevron = itemView.findViewById(R.id.rw_settings_row_chevron);
        }

        void bind(SettingsCatalog.Item item, JulangTokens tokens,
                  AccessibilityEffectApplier.AppliedProfile profile, Listener listener) {
            Context ctx = root.getContext();
            float density = ctx.getResources().getDisplayMetrics().density;
            int minPx = Math.round(profile.minTouchTargetDp * density);
            int padVPx = Math.round(profile.rowVerticalPaddingDp * density);
            int padHPx = Math.round(12 * density);

            root.setMinimumHeight(minPx);
            root.setPadding(padHPx, padVPx, padHPx, padVPx);

            GradientDrawable bg = new GradientDrawable();
            bg.setShape(GradientDrawable.RECTANGLE);
            bg.setCornerRadius(14 * density);
            bg.setColor(item.supportedNow ? tokens.surface : tokens.surfaceElevated);
            bg.setStroke(Math.round(tokens.outlineStrokeDp * density), tokens.outline);
            root.setBackground(bg);

            // Apply handedness by ordering primary interactive control on thumb side ([AX009]).
            boolean leftHand = profile.primaryControlGravity == android.view.Gravity.START;
            root.removeAllViews();
            if (leftHand) {
                root.addView(toggle);
                root.addView(chevron);
                root.addView(textCol);
                root.addView(icon);
            } else {
                root.addView(icon);
                root.addView(textCol);
                root.addView(toggle);
                root.addView(chevron);
            }

            icon.setImageResource(resolveIconRes(item.iconName));
            icon.setColorFilter(item.supportedNow ? tokens.primary : tokens.inkMuted);

            title.setText(item.title);
            title.setTextColor(item.supportedNow ? tokens.ink : tokens.inkMuted);
            title.setTypeface(null, Typeface.BOLD);
            title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f * profile.fontScaleMultiplier);
            TextViewCompat.setLineHeight(title, Math.round(title.getTextSize() * 1.32f));

            subtitle.setText(item.subtitle);
            subtitle.setTextColor(tokens.inkMuted);
            subtitle.setTypeface(null, profile.boldText ? Typeface.BOLD : Typeface.NORMAL);
            subtitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f * profile.fontScaleMultiplier);
            TextViewCompat.setLineHeight(subtitle, Math.round(subtitle.getTextSize() * 1.32f));

            if (item.statusBadge != null && !item.statusBadge.isEmpty()) {
                status.setVisibility(View.VISIBLE);
                status.setText(item.statusBadge);
                status.setTextColor(item.supportedNow ? tokens.primary : tokens.warning);
                status.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f * profile.fontScaleMultiplier);
                TextViewCompat.setLineHeight(status, Math.round(status.getTextSize() * 1.32f));
            } else {
                status.setVisibility(View.GONE);
            }

            toggle.setOnCheckedChangeListener(null);
            root.setSoundEffectsEnabled(profile.soundAllowed);
            toggle.setSoundEffectsEnabled(profile.soundAllowed);
            if (item.controlKind == SettingsCatalog.ControlKind.TOGGLE && item.supportedNow) {
                toggle.setVisibility(View.VISIBLE);
                chevron.setVisibility(View.GONE);
                applySwitchColors(toggle, tokens);
                toggle.setChecked(item.toggleValue);
                toggle.setMinHeight(minPx);
                toggle.setContentDescription(item.title);
                toggle.setOnCheckedChangeListener((buttonView, isChecked) -> {
                    if (profile.hapticsAllowed) {
                        buttonView.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                    }
                    if (profile.soundAllowed) {
                        buttonView.playSoundEffect(SoundEffectConstants.CLICK);
                    }
                    listener.onToggleChanged(item, isChecked);
                });
                root.setOnClickListener(v -> toggle.toggle());
                root.setClickable(true);
            } else if (item.supportedNow && (item.controlKind == SettingsCatalog.ControlKind.CHOICE
                    || item.controlKind == SettingsCatalog.ControlKind.ACTION)) {
                toggle.setVisibility(View.GONE);
                chevron.setVisibility(View.VISIBLE);
                chevron.setColorFilter(tokens.inkMuted);
                root.setOnClickListener(v -> {
                    if (profile.hapticsAllowed) {
                        v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                    }
                    if (profile.soundAllowed) {
                        v.playSoundEffect(SoundEffectConstants.CLICK);
                    }
                    listener.onItemActivated(item);
                });
                root.setClickable(true);
            } else {
                toggle.setVisibility(View.GONE);
                chevron.setVisibility(View.GONE);
                root.setOnClickListener(null);
                root.setClickable(false);
            }
        }

        private static void applySwitchColors(MaterialSwitch sw, JulangTokens tokens) {
            int[][] states = new int[][]{
                    new int[]{android.R.attr.state_checked},
                    new int[]{-android.R.attr.state_checked}
            };
            sw.setThumbTintList(new ColorStateList(states, new int[]{tokens.onPrimary, tokens.inkMuted}));
            sw.setTrackTintList(new ColorStateList(states, new int[]{tokens.primary, tokens.surfaceElevated}));
            sw.setTrackDecorationTintList(new ColorStateList(states, new int[]{tokens.primary, tokens.outline}));
        }

        private static int resolveIconRes(String name) {
            if (name == null) {
                return R.drawable.rw_design_ic_info_help;
            }
            switch (name) {
                case "privacy": return R.drawable.rw_design_ic_privacy;
                case "layers": return R.drawable.rw_design_ic_layers;
                case "accessibility": return R.drawable.rw_design_ic_accessibility;
                case "info_help": return R.drawable.rw_design_ic_info_help;
                case "nav_ai_outline": return R.drawable.rw_design_ic_nav_ai_outline;
                case "nav_community_outline": return R.drawable.rw_design_ic_nav_community_outline;
                case "nav_map_outline": return R.drawable.rw_design_ic_nav_map_outline;
                case "navigation": return R.drawable.rw_design_ic_navigation;
                case "weather": return R.drawable.rw_design_ic_weather;
                case "download": return R.drawable.rw_design_ic_download;
                case "offline": return R.drawable.rw_design_ic_offline;
                case "sensor_diag": return R.drawable.rw_design_ic_sensor_diag;
                case "reset": return R.drawable.rw_design_ic_reset;
                default: return R.drawable.rw_design_ic_info_help;
            }
        }
    }
}
