package com.example.julang.ui.discussion;

import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.julang.data.CulturePlace;
import com.example.julang.databinding.ItemRoomBinding;

import java.util.ArrayList;
import java.util.List;

/** Daftar ruang diskusi per destinasi. */
public class RoomAdapter extends RecyclerView.Adapter<RoomAdapter.VH> {

    public interface OnRoomClick {
        void onClick(CulturePlace place);
    }

    private final List<CulturePlace> places = new ArrayList<>();
    private final OnRoomClick listener;

    public RoomAdapter(OnRoomClick listener) {
        this.listener = listener;
    }

    public void submit(List<CulturePlace> data) {
        places.clear();
        if (data != null) {
            places.addAll(data);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemRoomBinding binding = ItemRoomBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false);
        return new VH(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull VH holder, int position) {
        CulturePlace place = places.get(position);
        holder.binding.tvRoomName.setText(place.name);
        holder.binding.tvRoomMeta.setText(place.region + " · " + place.category);
        holder.binding.tvRoomDesc.setText(place.shortDescription);
        holder.binding.ivRoomImage.setImageResource(place.imageRes(holder.itemView.getContext()));
        holder.itemView.setOnClickListener(v -> {
            if (listener != null) {
                listener.onClick(place);
            }
        });
    }

    @Override
    public int getItemCount() {
        return places.size();
    }

    public static class VH extends RecyclerView.ViewHolder {
        final ItemRoomBinding binding;

        VH(ItemRoomBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}
