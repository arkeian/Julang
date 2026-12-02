package com.example.julang.ui.weather;

import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.julang.R;
import com.example.julang.data.WeatherCodes;
import com.example.julang.data.WeatherData;
import com.example.julang.databinding.ItemDailyBinding;
import com.example.julang.util.DateFormatUtils;
import com.example.julang.util.UiUtils;

import java.util.ArrayList;
import java.util.List;

/** Daftar prakiraan 7 hari. */
public class DailyAdapter extends RecyclerView.Adapter<DailyAdapter.VH> {

    private final List<WeatherData.Daily> items = new ArrayList<>();

    public void submit(List<WeatherData.Daily> data) {
        items.clear();
        if (data != null) {
            items.addAll(data);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemDailyBinding binding = ItemDailyBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false);
        return new VH(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull VH holder, int position) {
        WeatherData.Daily item = items.get(position);
        holder.binding.tvDay.setText(DateFormatUtils.dayShort(item.date));
        holder.binding.tvDayEmoji.setText(WeatherCodes.emoji(item.code));
        holder.binding.tvDayRain.setText(item.rainChance + "%");
        holder.binding.tvDayMax.setText(UiUtils.temp(item.tempMax));
        holder.binding.tvDayMin.setText(UiUtils.temp(item.tempMin));
        int color = item.rainChance >= 60
                ? holder.itemView.getContext().getColor(R.color.error)
                : holder.itemView.getContext().getColor(R.color.info);
        holder.binding.tvDayRain.setTextColor(color);
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    public static class VH extends RecyclerView.ViewHolder {
        final ItemDailyBinding binding;

        VH(ItemDailyBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}
