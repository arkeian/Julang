package com.example.julang.rework.weather;

import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.julang.R;
import com.example.julang.rework.design.JulangTokens;
import com.example.julang.rework.settings.AccessibilityEffectApplier;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Accessible vertical adapter rendering 7-day FORECAST daily summaries ([WTH004], [WTH011]).
 */
public final class WeatherDailyAdapter extends RecyclerView.Adapter<WeatherDailyAdapter.Holder> {

    private final List<WeatherBundle.DailyEntry> items = new ArrayList<>();
    private JulangTokens tokens;
    private AccessibilityEffectApplier.AppliedProfile profile;

    public WeatherDailyAdapter(JulangTokens tokens, AccessibilityEffectApplier.AppliedProfile profile) {
        this.tokens = tokens;
        this.profile = profile;
    }

    public void submit(
            List<WeatherBundle.DailyEntry> entries,
            JulangTokens tokens,
            AccessibilityEffectApplier.AppliedProfile profile) {
        this.items.clear();
        if (entries != null) {
            this.items.addAll(entries);
        }
        this.tokens = tokens;
        this.profile = profile;
        notifyDataSetChanged();
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.rw_weather_item_daily, parent, false);
        return new Holder(v);
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        WeatherBundle.DailyEntry d = items.get(position);
        float density = holder.root.getResources().getDisplayMetrics().density;
        holder.root.setMinimumHeight(Math.round(profile.minTouchTargetDp * density));

        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setCornerRadius(14 * density);
        bg.setColor(tokens.surface);
        bg.setStroke(Math.round(tokens.outlineStrokeDp * density), tokens.outline);
        holder.root.setBackground(bg);

        WmoWeatherCatalog.Entry entry = WmoWeatherCatalog.lookup(d.weatherCode);
        holder.dateTv.setText(friendlyDate(d.dateIso));
        holder.dateTv.setTextColor(tokens.ink);
        holder.dateTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f * profile.fontScaleMultiplier);

        holder.labelTv.setText(holder.root.getContext().getString(
                R.string.rw_weather_daily_label_fmt,
                WeatherSummaryFormatter.formatConditionBadge(entry),
                d.rainProbabilityPercent));
        holder.labelTv.setTextColor(tokens.inkMuted);
        holder.labelTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f * profile.fontScaleMultiplier);

        holder.tempTv.setText(String.format(Locale.US, "%.0f° / %.0f°C", d.tempMinC, d.tempMaxC));
        holder.tempTv.setTextColor(tokens.ink);
        holder.tempTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f * profile.fontScaleMultiplier);

        holder.icon.setImageResource("rw_design_ic_warning".equals(entry.iconKey)
                ? R.drawable.rw_design_ic_warning
                : ("rw_design_ic_info_help".equals(entry.iconKey)
                ? R.drawable.rw_design_ic_info_help
                : R.drawable.rw_design_ic_weather));
        holder.icon.setColorFilter(entry.severity == WmoWeatherCatalog.Severity.SEVERE
                ? tokens.error : (entry.severity == WmoWeatherCatalog.Severity.CAUTION
                ? tokens.warning : tokens.primary));
    }

    static final class Holder extends RecyclerView.ViewHolder {
        final View root;
        final ImageView icon;
        final TextView dateTv;
        final TextView labelTv;
        final TextView tempTv;

        Holder(@NonNull View itemView) {
            super(itemView);
            root = itemView.findViewById(R.id.rw_weather_daily_item_root);
            icon = itemView.findViewById(R.id.rw_weather_daily_icon);
            dateTv = itemView.findViewById(R.id.rw_weather_daily_date_tv);
            labelTv = itemView.findViewById(R.id.rw_weather_daily_label_tv);
            tempTv = itemView.findViewById(R.id.rw_weather_daily_temp_tv);
        }
    }

    /** "2026-12-12" becomes "Sabtu, 12 Des"; falls back to the raw value if it cannot be parsed. */
    static String friendlyDate(String iso) {
        try {
            java.text.SimpleDateFormat in = new java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US);
            in.setLenient(false);
            java.util.Date date = in.parse(iso);
            return new java.text.SimpleDateFormat("EEEE, d MMM", Locale.getDefault()).format(date);
        } catch (Exception e) {
            return iso;
        }
    }
}
