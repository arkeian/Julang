package com.example.julang.ui.discussion;

import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.example.julang.R;
import com.example.julang.data.ChatMessage;
import com.example.julang.databinding.ItemMessageMineBinding;
import com.example.julang.databinding.ItemMessageOtherBinding;
import com.example.julang.util.DateFormatUtils;
import com.example.julang.util.UiUtils;

import java.util.ArrayList;
import java.util.List;

/** Adapter gelembung chat dua arah. */
public class ChatAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

    private static final int TYPE_OTHER = 0;
    private static final int TYPE_MINE = 1;

    private final List<ChatMessage> messages = new ArrayList<>();
    private final String me;

    public ChatAdapter(String me) {
        this.me = me == null ? "" : me;
    }

    public void submit(List<ChatMessage> data) {
        messages.clear();
        if (data != null) {
            messages.addAll(data);
        }
        notifyDataSetChanged();
    }

    @Override
    public int getItemViewType(int position) {
        return me.equalsIgnoreCase(messages.get(position).sender) ? TYPE_MINE : TYPE_OTHER;
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LayoutInflater inflater = LayoutInflater.from(parent.getContext());
        if (viewType == TYPE_MINE) {
            return new MineVH(ItemMessageMineBinding.inflate(inflater, parent, false));
        }
        return new OtherVH(ItemMessageOtherBinding.inflate(inflater, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        ChatMessage message = messages.get(position);
        if (holder instanceof MineVH) {
            MineVH vh = (MineVH) holder;
            vh.binding.tvMessageText.setText(message.text);
            vh.binding.tvTime.setText(DateFormatUtils.messageTime(message.timestamp));
        } else {
            OtherVH vh = (OtherVH) holder;
            vh.binding.tvSender.setText(message.sender);
            vh.binding.tvMessageText.setText(message.text);
            vh.binding.tvTime.setText(DateFormatUtils.messageTime(message.timestamp));
            vh.binding.tvAvatar.setText(UiUtils.initials(message.sender));
            int color = message.sender == null ? 0 : Math.abs(message.sender.hashCode()) % 3;
            if (color == 0) {
                vh.binding.tvAvatar.setBackgroundResource(R.drawable.bg_avatar_gold);
                vh.binding.tvAvatar.setTextColor(ContextCompat.getColor(
                        vh.itemView.getContext(), R.color.on_secondary_container));
            } else if (color == 1) {
                vh.binding.tvAvatar.setBackgroundResource(R.drawable.bg_avatar_primary);
                vh.binding.tvAvatar.setTextColor(ContextCompat.getColor(
                        vh.itemView.getContext(), R.color.on_primary_container));
            } else {
                vh.binding.tvAvatar.setBackgroundResource(R.drawable.bg_avatar_terracotta);
                vh.binding.tvAvatar.setTextColor(ContextCompat.getColor(
                        vh.itemView.getContext(), R.color.on_tertiary_container));
            }
        }
    }

    @Override
    public int getItemCount() {
        return messages.size();
    }

    public static class MineVH extends RecyclerView.ViewHolder {
        final ItemMessageMineBinding binding;

        MineVH(ItemMessageMineBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }

    public static class OtherVH extends RecyclerView.ViewHolder {
        final ItemMessageOtherBinding binding;

        OtherVH(ItemMessageOtherBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}
