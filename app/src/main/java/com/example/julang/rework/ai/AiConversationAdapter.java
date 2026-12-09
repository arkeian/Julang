package com.example.julang.rework.ai;

import android.animation.AnimatorInflater;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.ColorUtils;
import androidx.recyclerview.widget.RecyclerView;

import com.example.julang.R;
import com.example.julang.rework.design.JulangTactileButton;
import com.example.julang.rework.design.JulangTokens;
import com.example.julang.rework.mascot.JulangMascotView;
import com.example.julang.rework.mascot.MascotAnimationState;

import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Messaging-style RecyclerView adapter displaying right-aligned user bubbles,
 * animated 3-dot hornbill typing bubbles, and left-aligned hornbill AI bubbles
 * with word-by-word progressive reveal and quiet inline citations.
 */
final class AiConversationAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

    interface Listener {
        void onOpenSource(AiModels.AiSourceCard source);
        void onOpenForumDraft(AiModels.ForumDraftSuggestion draft);
    }

    private static final int VIEW_TYPE_USER = 1;
    private static final int VIEW_TYPE_AI = 2;
    private static final int VIEW_TYPE_TYPING = 3;

    private static final class ChatRow {
        final int viewType;
        final String key;
        @Nullable final String userText;
        @Nullable final AiModels.AiTurn turn;

        ChatRow(int viewType, String key, @Nullable String userText, @Nullable AiModels.AiTurn turn) {
            this.viewType = viewType;
            this.key = key;
            this.userText = userText;
            this.turn = turn;
        }
    }

    private final List<ChatRow> rows = new ArrayList<>();
    private final Set<String> revealedTurnIds = new HashSet<>();
    private boolean initializedHistory = false;

    private JulangTokens tokens;
    private boolean reducedMotion;
    private float fontScale;
    private final Listener listener;

    AiConversationAdapter(JulangTokens tokens, boolean reducedMotion, float fontScale, Listener listener) {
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

    void submitConversation(
            @NonNull List<AiModels.AiTurn> turns,
            @Nullable String pendingUserQuery,
            boolean isTyping) {
        if (!initializedHistory) {
            initializedHistory = true;
            for (AiModels.AiTurn t : turns) {
                revealedTurnIds.add(t.turnId);
            }
        }
        rows.clear();
        for (AiModels.AiTurn t : turns) {
            rows.add(new ChatRow(VIEW_TYPE_USER, "u_" + t.turnId, t.userQuery, null));
            rows.add(new ChatRow(VIEW_TYPE_AI, "a_" + t.turnId, null, t));
        }
        if (isTyping && pendingUserQuery != null && !pendingUserQuery.trim().isEmpty()) {
            rows.add(new ChatRow(VIEW_TYPE_USER, "u_pending", pendingUserQuery.trim(), null));
            rows.add(new ChatRow(VIEW_TYPE_TYPING, "typing", null, null));
        }
        notifyDataSetChanged();
    }

    @Override
    public int getItemViewType(int position) {
        return rows.get(position).viewType;
    }

    @Override
    public int getItemCount() {
        return rows.size();
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LayoutInflater inf = LayoutInflater.from(parent.getContext());
        if (viewType == VIEW_TYPE_USER) {
            return new UserHolder(inf.inflate(R.layout.rw_ai_bubble_user, parent, false));
        }
        if (viewType == VIEW_TYPE_TYPING) {
            return new TypingHolder(inf.inflate(R.layout.rw_ai_bubble_typing, parent, false));
        }
        return new AiHolder(inf.inflate(R.layout.rw_ai_bubble_ai, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        ChatRow row = rows.get(position);
        if (holder instanceof UserHolder && row.userText != null) {
            ((UserHolder) holder).bind(row.userText, tokens, fontScale);
        } else if (holder instanceof TypingHolder) {
            ((TypingHolder) holder).bind(tokens, reducedMotion);
        } else if (holder instanceof AiHolder && row.turn != null) {
            boolean animateWords = !reducedMotion && revealedTurnIds.add(row.turn.turnId);
            ((AiHolder) holder).bind(row.turn, tokens, reducedMotion, fontScale, animateWords, listener);
        }
    }

    @Override
    public void onViewRecycled(@NonNull RecyclerView.ViewHolder holder) {
        if (holder instanceof TypingHolder) {
            ((TypingHolder) holder).stopAnim();
        } else if (holder instanceof AiHolder) {
            ((AiHolder) holder).cancelStream();
        }
        super.onViewRecycled(holder);
    }

    static final class UserHolder extends RecyclerView.ViewHolder {
        private final TextView bubbleTv;

        UserHolder(@NonNull View itemView) {
            super(itemView);
            bubbleTv = itemView.findViewById(R.id.rw_ai_user_bubble_tv);
        }

        void bind(String text, JulangTokens tokens, float fontScale) {
            float d = itemView.getResources().getDisplayMetrics().density;
            float rLg = 18f * d;
            float rSm = 5f * d;
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(tokens.primary);
            bg.setCornerRadii(new float[]{rLg, rLg, rLg, rLg, rSm, rSm, rLg, rLg});
            bubbleTv.setBackground(bg);
            bubbleTv.setTextColor(tokens.onPrimary);
            bubbleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f * fontScale);
            bubbleTv.setText(text);
        }
    }

    static final class TypingHolder extends RecyclerView.ViewHolder {
        private final View avatarBadge;
        private final JulangMascotView avatar;
        private final View bubble;
        private final View dot1;
        private final View dot2;
        private final View dot3;
        private final List<ObjectAnimator> anims = new ArrayList<>();

        TypingHolder(@NonNull View itemView) {
            super(itemView);
            avatarBadge = itemView.findViewById(R.id.rw_ai_typing_avatar_badge);
            avatar = itemView.findViewById(R.id.rw_ai_typing_avatar);
            bubble = itemView.findViewById(R.id.rw_ai_typing_bubble);
            dot1 = itemView.findViewById(R.id.rw_ai_dot_1);
            dot2 = itemView.findViewById(R.id.rw_ai_dot_2);
            dot3 = itemView.findViewById(R.id.rw_ai_dot_3);
            avatar.setBustCropMode(true);
            avatar.setFacingRight(true);
            avatar.setBaselineLoopState(MascotAnimationState.THINK);
        }

        void bind(JulangTokens tokens, boolean reducedMotion) {
            stopAnim();
            float d = itemView.getResources().getDisplayMetrics().density;

            GradientDrawable avBg = new GradientDrawable();
            avBg.setShape(GradientDrawable.OVAL);
            avBg.setColor(tokens.surfaceElevated);
            avBg.setStroke(Math.max(1, Math.round(d)), tokens.outline);
            avatarBadge.setBackground(avBg);

            float rLg = 18f * d;
            float rSm = 5f * d;
            GradientDrawable bBg = new GradientDrawable();
            bBg.setColor(tokens.surfaceElevated);
            bBg.setCornerRadii(new float[]{rLg, rLg, rLg, rLg, rLg, rLg, rSm, rSm});
            bBg.setStroke(Math.max(1, Math.round(tokens.outlineStrokeDp * d)), tokens.outline);
            bubble.setBackground(bBg);

            int dotColor = ColorUtils.setAlphaComponent(tokens.inkMuted, 195);
            View[] dots = {dot1, dot2, dot3};
            for (int i = 0; i < dots.length; i++) {
                GradientDrawable dg = new GradientDrawable();
                dg.setShape(GradientDrawable.OVAL);
                dg.setColor(dotColor);
                dots[i].setBackground(dg);
                dots[i].setTranslationY(0f);
                if (!reducedMotion) {
                    ObjectAnimator anim = ObjectAnimator.ofFloat(dots[i], View.TRANSLATION_Y, 0f, -5f * d, 0f);
                    anim.setDuration(680L);
                    anim.setStartDelay(i * 150L);
                    anim.setRepeatCount(ValueAnimator.INFINITE);
                    anim.start();
                    anims.add(anim);
                }
            }
        }

        void stopAnim() {
            for (ObjectAnimator a : anims) {
                a.cancel();
            }
            anims.clear();
            dot1.setTranslationY(0f);
            dot2.setTranslationY(0f);
            dot3.setTranslationY(0f);
        }
    }

    static final class AiHolder extends RecyclerView.ViewHolder {
        private final View avatarBadge;
        private final JulangMascotView avatar;
        private final View bubble;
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

        private final Handler streamHandler = new Handler(Looper.getMainLooper());
        @Nullable private Runnable streamTask;

        AiHolder(@NonNull View itemView) {
            super(itemView);
            avatarBadge = itemView.findViewById(R.id.rw_ai_avatar_badge);
            avatar = itemView.findViewById(R.id.rw_ai_bubble_avatar);
            bubble = itemView.findViewById(R.id.rw_ai_bot_bubble);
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

            avatar.setBustCropMode(true);
            avatar.setFacingRight(true);
            avatar.setBaselineLoopState(MascotAnimationState.IDLE);
        }

        void cancelStream() {
            if (streamTask != null) {
                streamHandler.removeCallbacks(streamTask);
                streamTask = null;
            }
        }

        void bind(
                AiModels.AiTurn turn,
                JulangTokens tokens,
                boolean reducedMotion,
                float fontScale,
                boolean animateWords,
                Listener listener) {
            cancelStream();
            Context ctx = itemView.getContext();
            float d = ctx.getResources().getDisplayMetrics().density;

            GradientDrawable avBg = new GradientDrawable();
            avBg.setShape(GradientDrawable.OVAL);
            avBg.setColor(tokens.surfaceElevated);
            avBg.setStroke(Math.max(1, Math.round(d)), tokens.outline);
            avatarBadge.setBackground(avBg);

            float rLg = 18f * d;
            float rSm = 5f * d;
            GradientDrawable bBg = new GradientDrawable();
            bBg.setColor(tokens.surfaceElevated);
            bBg.setCornerRadii(new float[]{rLg, rLg, rLg, rLg, rLg, rLg, rSm, rSm});
            bBg.setStroke(Math.max(1, Math.round(tokens.outlineStrokeDp * d)), tokens.outline);
            bubble.setBackground(bBg);

            AiModels.AiAnswerResult ans = turn.answer;
            badgeTv.setBackground(null);
            badgeTv.setPadding(0, 0, 0, 0);
            badgeTv.setTextColor(ans.primaryClassification == AiModels.ClaimClassification.OUTDATED_REPORT
                    ? tokens.warning : tokens.primary);
            badgeTv.setText(ans.primaryClassification.badgeIndonesian);

            answerTv.setTextColor(tokens.ink);
            answerTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f * fontScale);

            if (animateWords && ans.summaryText != null && !ans.summaryText.isEmpty()) {
                String full = ans.summaryText;
                String[] words = full.split("(?<=\\s)");
                if (words.length <= 2) {
                    answerTv.setText(full);
                } else {
                    final int[] idx = {1};
                    final StringBuilder sb = new StringBuilder(words[0]);
                    answerTv.setText(sb.toString());
                    streamTask = new Runnable() {
                        @Override
                        public void run() {
                            if (idx[0] >= words.length) {
                                answerTv.setText(full);
                                streamTask = null;
                                return;
                            }
                            int step = Math.min(words.length, idx[0] + 2);
                            for (; idx[0] < step; idx[0]++) {
                                sb.append(words[idx[0]]);
                            }
                            answerTv.setText(sb.toString());
                            streamHandler.postDelayed(this, 26L);
                        }
                    };
                    streamHandler.postDelayed(streamTask, 26L);
                }
            } else {
                answerTv.setText(ans.summaryText);
            }

            injectionTv.setVisibility(ans.injectionSignalsFiltered ? View.VISIBLE : View.GONE);
            injectionTv.setTextColor(tokens.warning);

            limitsTv.setTextColor(tokens.inkMuted);
            limitsTv.setText(ans.limitationsNotice);

            if (ans.forumDraft != null) {
                draftBox.setVisibility(View.VISIBLE);
                GradientDrawable dBg = new GradientDrawable();
                dBg.setColor(tokens.canvas);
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
                    sBg.setCornerRadius(dp(ctx, 12));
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

                    sBadge.setBackground(null);
                    sBadge.setPadding(0, 0, 0, 0);
                    sBadge.setTextColor(tokens.primary);
                    sBadge.setText(src.classification.badgeIndonesian);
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

        private static int dp(Context ctx, int value) {
            return Math.round(value * ctx.getResources().getDisplayMetrics().density);
        }
    }
}
