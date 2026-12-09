package com.example.julang.rework.ai;

import android.animation.AnimatorInflater;
import android.content.Context;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.example.julang.R;
import com.example.julang.rework.design.JulangTactileButton;
import com.example.julang.rework.design.JulangTokens;

import java.text.DateFormat;
import java.util.Date;
import java.util.Objects;

/**
 * DiffUtil-backed conversation turn adapter rendering grounded AI summaries,
 * classification pills, safe source cards, and user-confirmed forum draft proposals ([AI005]-[AI007]).
 */
final class AiConversationAdapter extends ListAdapter<AiModels.AiTurn, AiConversationAdapter.TurnViewHolder> {

    interface Listener {
        void onOpenSource(AiModels.AiSourceCard source);
        void onOpenForumDraft(AiModels.ForumDraftSuggestion draft);
    }

    private static final DiffUtil.ItemCallback<AiModels.AiTurn> DIFF =
            new DiffUtil.ItemCallback<AiModels.AiTurn>() {
                @Override
                public boolean areItemsTheSame(@NonNull AiModels.AiTurn a, @NonNull AiModels.AiTurn b) {
                    return Objects.equals(a.turnId, b.turnId);
                }

                @Override
                public boolean areContentsTheSame(@NonNull AiModels.AiTurn a, @NonNull AiModels.AiTurn b) {
                    return Objects.equals(a.userQuery, b.userQuery)
                            && a.createdAtEpochMs == b.createdAtEpochMs
                            && Objects.equals(a.answer.summaryText, b.answer.summaryText)
                            && Objects.equals(a.answer.primaryClassification, b.answer.primaryClassification)
                            && a.answer.abstained == b.answer.abstained
                            && a.answer.sources.size() == b.answer.sources.size();
                }
            };

    private JulangTokens tokens;
    private boolean reducedMotion;
    private float fontScale;
    private final Listener listener;

    AiConversationAdapter(JulangTokens tokens, boolean reducedMotion, float fontScale, Listener listener) {
        super(DIFF);
        this.tokens = tokens;
        this.reducedMotion = reducedMotion;
        this.fontScale = fontScale;
        this.listener = listener;
    }

    void updateTheme(JulangTokens tokens, boolean reducedMotion, float fontScale) {
        this.tokens = tokens;
        this.reducedMotion = reducedMotion;
        this.fontScale = fontScale;
    }

    @NonNull
    @Override
    public TurnViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.rw_ai_turn_card, parent, false);
        return new TurnViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull TurnViewHolder holder, int position) {
        holder.bind(getItem(position), tokens, reducedMotion, fontScale, listener);
    }

    static final class TurnViewHolder extends RecyclerView.ViewHolder {
        private final TextView youLabelTv;
        private final TextView queryTv;
        private final TextView badgeTv;
        private final TextView answerTv;
        private final TextView injectionTv;
        private final TextView limitsTv;
        private final LinearLayout draftBox;
        private final TextView draftNoteTv;
        private final TextView draftPreviewTv;
        private final JulangTactileButton draftBtn;
        private final TextView sourcesHeadingTv;
        private final LinearLayout sourcesContainer;

        TurnViewHolder(@NonNull View itemView) {
            super(itemView);
            youLabelTv = itemView.findViewById(R.id.rw_ai_turn_you_label);
            queryTv = itemView.findViewById(R.id.rw_ai_turn_query_tv);
            badgeTv = itemView.findViewById(R.id.rw_ai_turn_classification_badge);
            answerTv = itemView.findViewById(R.id.rw_ai_turn_answer_tv);
            injectionTv = itemView.findViewById(R.id.rw_ai_turn_injection_tv);
            limitsTv = itemView.findViewById(R.id.rw_ai_turn_limits_tv);
            draftBox = itemView.findViewById(R.id.rw_ai_turn_draft_box);
            draftNoteTv = itemView.findViewById(R.id.rw_ai_turn_draft_note);
            draftPreviewTv = itemView.findViewById(R.id.rw_ai_turn_draft_preview);
            draftBtn = itemView.findViewById(R.id.rw_ai_turn_draft_btn);
            sourcesHeadingTv = itemView.findViewById(R.id.rw_ai_turn_sources_heading);
            sourcesContainer = itemView.findViewById(R.id.rw_ai_turn_sources_container);
        }

        void bind(
                AiModels.AiTurn turn,
                JulangTokens tokens,
                boolean reducedMotion,
                float fontScale,
                Listener listener) {
            Context ctx = itemView.getContext();
            itemView.setBackground(tactileCardBg(ctx, tokens));

            youLabelTv.setTextColor(tokens.primary);
            queryTv.setTextColor(tokens.ink);
            queryTv.setText(turn.userQuery);

            AiModels.AiAnswerResult ans = turn.answer;
            bindBadge(ctx, badgeTv, ans.primaryClassification, tokens);

            answerTv.setTextColor(tokens.ink);
            answerTv.setText(ans.summaryText);

            injectionTv.setVisibility(ans.injectionSignalsFiltered ? View.VISIBLE : View.GONE);
            injectionTv.setTextColor(tokens.warning);

            limitsTv.setTextColor(tokens.inkMuted);
            limitsTv.setText(ans.limitationsNotice);

            if (ans.forumDraft != null) {
                draftBox.setVisibility(View.VISIBLE);
                GradientDrawable dBg = new GradientDrawable();
                dBg.setColor(tokens.primaryContainer);
                dBg.setCornerRadius(dp(ctx, 14));
                dBg.setStroke(dp(ctx, Math.max(1, tokens.outlineStrokeDp)), tokens.outline);
                draftBox.setBackground(dBg);
                draftNoteTv.setTextColor(tokens.inkMuted);
                draftPreviewTv.setTextColor(tokens.ink);
                draftPreviewTv.setText(ctx.getString(
                        R.string.rw_ai_draft_preview_format, ans.forumDraft.title, ans.forumDraft.body));
                draftBtn.applyTokens(tokens, reducedMotion, true, fontScale > 1.2f, fontScale);
                draftBtn.setButtonStyle(JulangTactileButton.Style.PRIMARY);
                draftBtn.setText(ctx.getString(R.string.rw_ai_open_forum_draft));
                draftBtn.setOnClickListener(v -> listener.onOpenForumDraft(ans.forumDraft));
            } else {
                draftBox.setVisibility(View.GONE);
            }

            sourcesContainer.removeAllViews();
            if (ans.sources.isEmpty()) {
                sourcesHeadingTv.setVisibility(View.GONE);
            } else {
                sourcesHeadingTv.setVisibility(View.VISIBLE);
                sourcesHeadingTv.setTextColor(tokens.inkMuted);
                sourcesHeadingTv.setText(ctx.getResources().getQuantityString(
                        R.plurals.rw_ai_source_count, ans.sources.size(), ans.sources.size()));
                LayoutInflater inf = LayoutInflater.from(ctx);
                DateFormat fmt = DateFormat.getDateInstance(DateFormat.MEDIUM);
                for (AiModels.AiSourceCard src : ans.sources) {
                    View card = inf.inflate(R.layout.rw_ai_source_card, sourcesContainer, false);
                    GradientDrawable sBg = new GradientDrawable();
                    sBg.setColor(tokens.canvas);
                    sBg.setCornerRadius(dp(ctx, 14));
                    sBg.setStroke(dp(ctx, Math.max(1, tokens.outlineStrokeDp)), tokens.outline);
                    card.setBackground(sBg);
                    if (!reducedMotion) {
                        card.setStateListAnimator(
                                AnimatorInflater.loadStateListAnimator(ctx, R.animator.rw_design_tactile_press));
                    } else {
                        card.setStateListAnimator(null);
                    }

                    TextView sBadge = card.findViewById(R.id.rw_ai_source_badge);
                    TextView sDate = card.findViewById(R.id.rw_ai_source_date);
                    TextView sOpen = card.findViewById(R.id.rw_ai_source_open);
                    TextView sSnippet = card.findViewById(R.id.rw_ai_source_snippet);

                    bindBadge(ctx, sBadge, src.classification, tokens);
                    sDate.setTextColor(tokens.inkMuted);
                    sDate.setText(src.timestampEpochMs > 0L ? fmt.format(new Date(src.timestampEpochMs)) : "");
                    sOpen.setTextColor(tokens.primary);
                    sSnippet.setTextColor(tokens.ink);
                    sSnippet.setText(src.snippet);

                    card.setOnClickListener(v -> listener.onOpenSource(src));
                    sourcesContainer.addView(card);
                }
            }
        }

        private static void bindBadge(
                Context ctx,
                TextView tv,
                AiModels.ClaimClassification cls,
                JulangTokens tokens) {
            int bg = tokens.primaryContainer;
            int fg = tokens.onPrimaryContainer;
            if (cls == AiModels.ClaimClassification.OUTDATED_REPORT) {
                bg = tokens.warning;
                fg = tokens.onWarning;
            } else if (cls == AiModels.ClaimClassification.COMMUNITY_OPINION) {
                bg = tokens.info;
                fg = tokens.onInfo;
            }
            GradientDrawable pill = new GradientDrawable();
            pill.setCornerRadius(dp(ctx, 99));
            pill.setColor(bg);
            tv.setBackground(pill);
            tv.setTextColor(fg);
            tv.setText(cls.badgeIndonesian);
        }

        private static Drawable tactileCardBg(Context ctx, JulangTokens tokens) {
            GradientDrawable lip = new GradientDrawable();
            lip.setColor(tokens.outline);
            lip.setCornerRadius(dp(ctx, 18));

            GradientDrawable body = new GradientDrawable();
            body.setColor(tokens.surface);
            body.setCornerRadius(dp(ctx, 18));
            body.setStroke(dp(ctx, Math.max(1, tokens.outlineStrokeDp)), tokens.outline);

            LayerDrawable ld = new LayerDrawable(new Drawable[]{lip, body});
            ld.setLayerInset(1, 0, 0, 0, dp(ctx, 3));
            return ld;
        }

        private static int dp(Context ctx, int value) {
            return Math.round(value * ctx.getResources().getDisplayMetrics().density);
        }
    }
}
