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
import com.example.julang.rework.core.contracts.WeatherSnapshot;
import com.example.julang.rework.design.JulangTokens;
import com.example.julang.rework.settings.AccessibilityEffectApplier;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Accessible horizontal adapter rendering FORECAST hourly WeatherSnapshot entries ([WTH004], [WTH011]).
 */
public final class WeatherHourlyAdapter extends RecyclerView.Adapter<WeatherHourlyAdapter.Holder> {

    private final List<WeatherSnapshot> items = new ArrayList<>();
    private JulangTokens tokens;
    private AccessibilityEffectApplier.AppliedProfile profile;

    public WeatherHourlyAdapter(JulangTokens tokens, AccessibilityEffectApplier.AppliedProfile profile) {
        this.tokens = tokens;
        this.profile = profile;
    }

    public void submit(
            List<WeatherSnapshot> snapshots,
            JulangTokens tokens,
            AccessibilityEffectApplier.AppliedProfile profile) {
        this.items.clear();
        if (snapshots != null) {
            this.items.addAll(snapshots);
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
                .inflate(R.layout.rw_weather_item_hourly, parent, false);
        return new Holder(v);
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        WeatherSnapshot snap = items.get(position);
        float density = holder.root.getResources().getDisplayMetrics().density;
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setCornerRadius(14 * density);
        bg.setColor(tokens.surface);
        bg.setStroke(Math.round(tokens.outlineStrokeDp * density), tokens.outline);
        holder.root.setBackground(bg);

        SimpleDateFormat hourFmt = new SimpleDateFormat("HH:mm", Locale.US);
        hourFmt.setTimeZone(TimeZone.getTimeZone(snap.getIanaTimezone()));
        String timeLabel = hourFmt.format(new Date(snap.getObservedOrIssuedAtEpochMs()));
        WmoWeatherCatalog.Entry entry = WmoWeatherCatalog.lookup(snap.getWeatherCode());
        String temp = snap.getTemperatureCelsius() == null
                ? "—" : String.format(Locale.US, "%.0f°C", snap.getTemperatureCelsius());
        String rain = (snap.getRainProbabilityPercent() == null ? 0 : snap.getRainProbabilityPercent()) + "%";

        holder.timeTv.setText(timeLabel);
        holder.timeTv.setTextColor(tokens.inkMuted);
        holder.timeTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f * profile.fontScaleMultiplier);

        holder.tempTv.setText(temp);
        holder.tempTv.setTextColor(tokens.ink);
        holder.tempTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f * profile.fontScaleMultiplier);

        holder.rainTv.setText(holder.root.getContext().getString(R.string.rw_weather_hourly_rain_fmt, rain));
        holder.rainTv.setTextColor(tokens.inkMuted);
        holder.rainTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f * profile.fontScaleMultiplier);

        holder.icon.setImageResource("rw_design_ic_warning".equals(entry.iconKey)
                ? R.drawable.rw_design_ic_warning
                : ("rw_design_ic_info_help".equals(entry.iconKey)
                ? R.drawable.rw_design_ic_info_help
                : R.drawable.rw_design_ic_weather));
        holder.icon.setColorFilter(entry.severity == WmoWeatherCatalog.Severity.SEVERE
                ? tokens.error : (entry.severity == WmoWeatherCatalog.Severity.CAUTION
                ? tokens.warning : tokens.primary));

        holder.root.setContentDescription(
                "Prakiraan pukul " + timeLabel + ": " + entry.label + ", suhu " + temp + ", peluang hujan " + rain);
    }

    static final class Holder extends RecyclerView.ViewHolder {
        final View root;
        final TextView timeTv;
        final ImageView icon;
        final TextView tempTv;
        final TextView rainTv;

        Holder(@NonNull View itemView) {
            super(itemView);
            root = itemView.findViewById(R.id.rw_weather_hourly_item_root);
            timeTv = itemView.findViewById(R.id.rw_weather_hourly_time_tv);
            icon = itemView.findViewById(R.id.rw_weather_hourly_icon);
            tempTv = itemView.findViewById(R.id.rw_weather_hourly_temp_tv);
            rainTv = itemView.findViewById(R.id.rw_weather_hourly_rain_tv);
        }
    }
}
