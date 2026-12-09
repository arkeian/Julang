package com.example.julang.rework.community;

import android.graphics.drawable.GradientDrawable;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.example.julang.R;

import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.ExecutorService;

/**
 * RecyclerView adapter for ITS Now-parity community feed cards featuring separate up/down
 * vote counts, comment counts, inline photo previews, clickable authors, and 3-dot overflow menus.
 */
final class CommunityFeedAdapter extends ListAdapter<CommunityModels.Content, CommunityFeedAdapter.PostViewHolder> {

    interface Listener {
        void onOpenThread(CommunityModels.Content content);
        void onVoteFromFeed(CommunityModels.Content content, int targetVote);
        void onOpenAuthorProfile(CommunityModels.Content content);
        void onOpenPostMenu(CommunityModels.Content content);
        String formatCommunity(String communityId);
        String formatKind(String kind);
        String currentAccountId();
        CommunityRepository repository();
        ExecutorService mediaExecutor();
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
                            && a.upvotes == b.upvotes
                            && a.downvotes == b.downvotes
                            && a.commentCount == b.commentCount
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
        private final ImageButton moreBtn;
        private final View authorRow;
        private final TextView avatarTv;
        private final ImageView avatarImg;
        private final TextView authorTv;
        private final TextView titleTv;
        private final TextView excerptTv;
        private final ImageView mediaImg;
        private final LinearLayout upBtn;
        private final ImageView upIcon;
        private final TextView upCount;
        private final LinearLayout downBtn;
        private final ImageView downIcon;
        private final TextView downCount;
        private final LinearLayout commentBtn;
        private final ImageView commentIcon;
        private final TextView commentCount;

        PostViewHolder(@NonNull View itemView) {
            super(itemView);
            kindBadge = itemView.findViewById(R.id.rw_community_post_kind_badge);
            roomTv = itemView.findViewById(R.id.rw_community_post_room);
            moreBtn = itemView.findViewById(R.id.rw_community_post_more);
            authorRow = itemView.findViewById(R.id.rw_community_post_author_row);
            avatarTv = itemView.findViewById(R.id.rw_community_post_avatar);
            avatarImg = itemView.findViewById(R.id.rw_community_post_avatar_img);
            avatarImg.setClipToOutline(true);
            authorTv = itemView.findViewById(R.id.rw_community_post_author);
            titleTv = itemView.findViewById(R.id.rw_community_post_title);
            excerptTv = itemView.findViewById(R.id.rw_community_post_excerpt);
            mediaImg = itemView.findViewById(R.id.rw_community_post_image);
            mediaImg.setClipToOutline(true);
            upBtn = itemView.findViewById(R.id.rw_community_post_up_btn);
            upIcon = itemView.findViewById(R.id.rw_community_post_up_icon);
            upCount = itemView.findViewById(R.id.rw_community_post_up_count);
            downBtn = itemView.findViewById(R.id.rw_community_post_down_btn);
            downIcon = itemView.findViewById(R.id.rw_community_post_down_icon);
            downCount = itemView.findViewById(R.id.rw_community_post_down_count);
            commentBtn = itemView.findViewById(R.id.rw_community_post_comment_btn);
            commentIcon = itemView.findViewById(R.id.rw_community_post_comment_icon);
            commentCount = itemView.findViewById(R.id.rw_community_post_comment_count);
        }

        void bind(CommunityModels.Content c, CommunityViews ui, Listener listener) {
            itemView.setBackground(ui.tactileCardBg());
            ui.applyTactilePress(itemView);
            itemView.setOnClickListener(v -> listener.onOpenThread(c));

            // Quiet typographic eyebrow (no neon bordered boxes)
            kindBadge.setBackground(null);
            kindBadge.setPadding(0, 0, 0, 0);
            kindBadge.setTextColor("QUESTION".equals(c.kind) ? ui.tokens.accentAmber : ui.tokens.primary);
            kindBadge.setText(listener.formatKind(c.kind));

            roomTv.setTextColor(ui.tokens.inkMuted);
            roomTv.setText("· " + listener.formatCommunity(c.community));

            moreBtn.setColorFilter(ui.tokens.inkMuted);
            moreBtn.setOnClickListener(v -> listener.onOpenPostMenu(c));

            boolean isOwn = c.authorUserId.equals(listener.currentAccountId());
            String authorName = isOwn
                    ? ui.context.getString(R.string.rw_community_own)
                    : (c.authorDisplayName == null || c.authorDisplayName.trim().isEmpty())
                            ? ui.context.getString(R.string.rw_community_member)
                            : c.authorDisplayName;
            String initial = authorName.substring(0, 1).toUpperCase(Locale.ROOT);
            GradientDrawable avBg = new GradientDrawable();
            avBg.setShape(GradientDrawable.OVAL);
            avBg.setColor(isOwn ? ui.tokens.primary : ui.tokens.primaryContainer);
            avatarTv.setBackground(avBg);
            avatarTv.setTextColor(isOwn ? ui.tokens.onPrimary : ui.tokens.primary);
            avatarTv.setText(initial);

            CommunityMediaHelper.bindImage(avatarImg, c.authorAvatarUrl, listener.repository(), listener.mediaExecutor());

            String dateStr = DateFormat.getDateTimeInstance(
                            DateFormat.MEDIUM, DateFormat.SHORT, new Locale("id", "ID"))
                    .format(new Date(c.updatedAtEpochMs));
            authorTv.setTextColor(ui.tokens.inkMuted);
            authorTv.setText(ui.context.getString(R.string.rw_community_author, authorName, dateStr));
            authorRow.setOnClickListener(v -> listener.onOpenAuthorProfile(c));

            titleTv.setTextColor(ui.tokens.ink);
            titleTv.setText(c.title);

            excerptTv.setTextColor(ui.tokens.inkMuted);
            excerptTv.setText(c.body);

            String firstMedia = (c.mediaUrls != null && !c.mediaUrls.isEmpty()) ? c.mediaUrls.get(0) : null;
            CommunityMediaHelper.bindImage(mediaImg, firstMedia, listener.repository(), listener.mediaExecutor());

            int upDisplay = c.upvotes > 0 || c.downvotes > 0 ? c.upvotes : Math.max(0, c.score);
            styleVotePill(upBtn, upIcon, upCount, c.myVote == 1, String.valueOf(upDisplay), ui, true);
            upBtn.setOnClickListener(v -> listener.onVoteFromFeed(c, c.myVote == 1 ? 0 : 1));

            styleVotePill(downBtn, downIcon, downCount, c.myVote == -1, String.valueOf(c.downvotes), ui, false);
            downBtn.setOnClickListener(v -> listener.onVoteFromFeed(c, c.myVote == -1 ? 0 : -1));

            styleNeutralPill(commentBtn, commentIcon, commentCount, String.valueOf(c.commentCount), ui);
            commentBtn.setOnClickListener(v -> listener.onOpenThread(c));
        }

        private static void styleVotePill(
                LinearLayout pill,
                ImageView icon,
                TextView countTv,
                boolean active,
                String label,
                CommunityViews ui,
                boolean upvote) {
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(ui.dp(16));
            int activeBg = upvote ? ui.tokens.primary : ui.tokens.error;
            int activeFg = upvote ? ui.tokens.onPrimary : ui.tokens.onError;
            bg.setColor(active ? activeBg : ui.tokens.surfaceElevated);
            bg.setStroke(ui.dp(1), active ? activeBg : ui.tokens.outline);
            pill.setBackground(bg);
            icon.setColorFilter(active ? activeFg : ui.tokens.inkMuted);
            countTv.setTextColor(active ? activeFg : ui.tokens.ink);
            countTv.setText(label);
        }

        private static void styleNeutralPill(
                LinearLayout pill,
                ImageView icon,
                TextView countTv,
                String label,
                CommunityViews ui) {
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(ui.dp(16));
            bg.setColor(ui.tokens.surfaceElevated);
            bg.setStroke(ui.dp(1), ui.tokens.outline);
            pill.setBackground(bg);
            icon.setColorFilter(ui.tokens.inkMuted);
            countTv.setTextColor(ui.tokens.ink);
            countTv.setText(label);
        }
    }
}
