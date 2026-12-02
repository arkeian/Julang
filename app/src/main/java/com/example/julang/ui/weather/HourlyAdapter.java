package com.example.julang.ui.weather;

import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.julang.R;
import com.example.julang.data.WeatherCodes;
import com.example.julang.data.WeatherData;
import com.example.julang.databinding.ItemHourlyBinding;
import com.example.julang.util.DateFormatUtils;
import com.example.julang.util.UiUtils;

import java.util.ArrayList;
import java.util.List;

/** Daftar prakiraan per jam secara horizontal. */
public class HourlyAdapter extends RecyclerView.Adapter<HourlyAdapter.VH> {

    private final List<WeatherData.Hourly> items = new ArrayList<>();

    public void submit(List<WeatherData.Hourly> data) {
        items.clear();
        if (data != null) {
            items.addAll(data);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemHourlyBinding binding = ItemHourlyBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false);
        return new VH(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull VH holder, int position) {
        WeatherData.Hourly item = items.get(position);
        holder.binding.tvHour.setText(DateFormatUtils.hour(item.time));
        holder.binding.tvHourEmoji.setText(WeatherCodes.emoji(item.code));
        holder.binding.tvHourTemp.setText(UiUtils.temp(item.temperature));
        holder.binding.tvHourRain.setText(item.rainChance + "%");
        int color = item.rainChance >= 60
                ? holder.itemView.getContext().getColor(R.color.error)
                : holder.itemView.getContext().getColor(R.color.info);
        holder.binding.tvHourRain.setTextColor(color);
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    public static class VH extends RecyclerView.ViewHolder {
        final ItemHourlyBinding binding;

        VH(ItemHourlyBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}
