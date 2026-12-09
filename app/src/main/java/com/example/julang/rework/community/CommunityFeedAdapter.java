package com.example.julang.rework.community;

import android.graphics.drawable.GradientDrawable;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.graphics.drawable.DrawableCompat;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.example.julang.R;

import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Objects;

/**
 * RecyclerView adapter for tactile Duolingo-inspired community feed cards.
 */
final class CommunityFeedAdapter extends ListAdapter<CommunityModels.Content, CommunityFeedAdapter.PostViewHolder> {

    interface Listener {
        void onOpenThread(CommunityModels.Content content);
        String formatCommunity(String communityId);
        String formatKind(String kind);
        String currentAccountId();
    }

    private static final DiffUtil.ItemCallback<CommunityModels.Content> DIFF =
            new DiffUtil.ItemCallback<CommunityModels.Content>() {
                @Override
                public boolean areItemsTheSame(
                        @NonNull CommunityModels.Content a,
                        @NonNull CommunityModels.Content b) {
                    return Objects.equals(a.id, b.id);
                }

                @Override
                public boolean areContentsTheSame(
                        @NonNull CommunityModels.Content a,
                        @NonNull CommunityModels.Content b) {
                    return a.score == b.score
                            && a.myVote == b.myVote
                            && a.saved == b.saved
                            && a.updatedAtEpochMs == b.updatedAtEpochMs
                            && Objects.equals(a.kind, b.kind)
                            && Objects.equals(a.community, b.community)
                            && Objects.equals(a.title, b.title)
                            && Objects.equals(a.body, b.body);
                }
            };

    private final CommunityViews ui;
    private final Listener listener;

    CommunityFeedAdapter(CommunityViews ui, Listener listener) {
        super(DIFF);
        this.ui = ui;
        this.listener = listener;
    }

    void submitItems(List<CommunityModels.Content> next) {
        submitList(next == null ? null : new ArrayList<>(next));
    }

    @NonNull
    @Override
    public PostViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.rw_community_post_card, parent, false);
        return new PostViewHolder(v);
    }

    @Override
    public void onBindViewHolder(@NonNull PostViewHolder h, int position) {
        h.bind(getItem(position), ui, listener);
    }

    static final class PostViewHolder extends RecyclerView.ViewHolder {
        private final TextView kindBadge;
        private final TextView roomTv;
        private final ImageView chevron;
        private final TextView avatarTv;
        private final TextView authorTv;
        private final TextView titleTv;
        private final TextView excerptTv;
        private final TextView scoreTv;
        private final TextView votedTv;

        PostViewHolder(@NonNull View itemView) {
            super(itemView);
            kindBadge = itemView.findViewById(R.id.rw_community_post_kind_badge);
            roomTv = itemView.findViewById(R.id.rw_community_post_room);
            chevron = itemView.findViewById(R.id.rw_community_post_chevron);
            avatarTv = itemView.findViewById(R.id.rw_community_post_avatar);
            authorTv = itemView.findViewById(R.id.rw_community_post_author);
            titleTv = itemView.findViewById(R.id.rw_community_post_title);
            excerptTv = itemView.findViewById(R.id.rw_community_post_excerpt);
            scoreTv = itemView.findViewById(R.id.rw_community_post_score);
            votedTv = itemView.findViewById(R.id.rw_community_post_voted);
        }

        void bind(CommunityModels.Content c, CommunityViews ui, Listener listener) {
            itemView.setBackground(ui.tactileCardBg());
            ui.applyTactilePress(itemView);
            itemView.setOnClickListener(v -> listener.onOpenThread(c));

            // Semantic kind colors matching DESIGN.md
            int badgeBgColor = ui.tokens.primaryContainer;
            int badgeInkColor = ui.tokens.primary;
            if ("QUESTION".equals(c.kind)) {
                badgeBgColor = ui.tokens.warning;
                badgeInkColor = ui.tokens.onWarning;
            } else if ("BROADCAST".equals(c.kind)) {
                badgeBgColor = ui.tokens.info;
                badgeInkColor = ui.tokens.onInfo;
            }
            GradientDrawable kbBg = new GradientDrawable();
            kbBg.setColor(badgeBgColor);
            kbBg.setCornerRadius(ui.dp(99));
            kindBadge.setBackground(kbBg);
            kindBadge.setTextColor(badgeInkColor);
            kindBadge.setText(listener.formatKind(c.kind));

            roomTv.setTextColor(ui.tokens.inkMuted);
            roomTv.setText(listener.formatCommunity(c.community));

            if (chevron.getDrawable() != null) {
                DrawableCompat.setTint(DrawableCompat.wrap(chevron.getDrawable().mutate()), ui.tokens.inkMuted);
            }

            boolean isOwn = c.authorUserId.equals(listener.currentAccountId());
            String authorName = isOwn
                    ? ui.context.getString(R.string.rw_community_own)
                    : (c.authorDisplayName == null || c.authorDisplayName.trim().isEmpty())
                            ? ui.context.getString(R.string.rw_community_member)
                            : c.authorDisplayName;
            String initial = authorName.substring(0, 1).toUpperCase(java.util.Locale.ROOT);
            GradientDrawable avBg = new GradientDrawable();
            avBg.setShape(GradientDrawable.OVAL);
            avBg.setColor(isOwn ? ui.tokens.primary : ui.tokens.primaryContainer);
            avatarTv.setBackground(avBg);
            avatarTv.setTextColor(isOwn ? ui.tokens.onPrimary : ui.tokens.primary);
            avatarTv.setText(initial);

            String dateStr = DateFormat.getDateTimeInstance(
                            DateFormat.MEDIUM, DateFormat.SHORT, new java.util.Locale("id", "ID"))
                    .format(new Date(c.updatedAtEpochMs));
            authorTv.setTextColor(ui.tokens.inkMuted);
            authorTv.setText(ui.context.getString(R.string.rw_community_author, authorName, dateStr));

            titleTv.setTextColor(ui.tokens.ink);
            titleTv.setText(c.title);

            excerptTv.setTextColor(ui.tokens.inkMuted);
            excerptTv.setText(c.body);

            String scoreText = ui.context.getResources().getQuantityString(
                    R.plurals.rw_community_score, Math.max(0, c.score), c.score);
            GradientDrawable scBg = new GradientDrawable();
            scBg.setCornerRadius(ui.dp(99));
            scBg.setColor(c.myVote == 1 ? ui.tokens.primary : ui.tokens.primaryContainer);
            scoreTv.setBackground(scBg);
            scoreTv.setTextColor(c.myVote == 1 ? ui.tokens.onPrimary : ui.tokens.ink);
            scoreTv.setText(scoreText);

            votedTv.setVisibility(c.myVote == 1 ? View.VISIBLE : View.GONE);
            votedTv.setTextColor(ui.tokens.primary);
        }
    }
}
