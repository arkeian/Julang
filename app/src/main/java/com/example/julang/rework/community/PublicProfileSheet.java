package com.example.julang.rework.community;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;

import com.example.julang.R;
import com.example.julang.rework.design.JulangTokens;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.Locale;
import java.util.concurrent.ExecutorService;

/**
 * Clean profile inspection dialog showing a community author's display name, bio,
 * avatar, and optional block action when clicking an author or @mention.
 */
final class PublicProfileSheet {

    private PublicProfileSheet() {}

    static AlertDialog show(
            @NonNull Context ctx,
            @NonNull JulangTokens tokens,
            @NonNull String userId,
            @NonNull String fallbackName,
            @Nullable String fallbackAvatarUrl,
            boolean isSelf,
            @NonNull CommunityRepository repo,
            @NonNull ExecutorService worker,
            @Nullable Runnable onBlock) {
        float d = ctx.getResources().getDisplayMetrics().density;
        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(Math.round(22 * d), Math.round(18 * d), Math.round(22 * d), Math.round(8 * d));

        LinearLayout header = new LinearLayout(ctx);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        FrameLayout avatarBox = new FrameLayout(ctx);
        int avSize = Math.round(52 * d);
        GradientDrawable avBg = new GradientDrawable();
        avBg.setShape(GradientDrawable.OVAL);
        avBg.setColor(tokens.primaryContainer);
        avatarBox.setBackground(avBg);

        TextView initialTv = new TextView(ctx);
        initialTv.setGravity(Gravity.CENTER);
        initialTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f);
        initialTv.setTextColor(tokens.primary);
        initialTv.setText(fallbackName.isEmpty() ? "?" : fallbackName.substring(0, 1).toUpperCase(Locale.ROOT));
        avatarBox.addView(initialTv, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        ImageView avatarImg = new ImageView(ctx);
        avatarImg.setScaleType(ImageView.ScaleType.CENTER_CROP);
        avatarImg.setClipToOutline(true);
        avatarImg.setVisibility(View.GONE);
        avatarBox.addView(avatarImg, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        header.addView(avatarBox, new LinearLayout.LayoutParams(avSize, avSize));

        LinearLayout nameCol = new LinearLayout(ctx);
        nameCol.setOrientation(LinearLayout.VERTICAL);
        nameCol.setPadding(Math.round(14 * d), 0, 0, 0);

        TextView nameTv = new TextView(ctx);
        nameTv.setText(fallbackName);
        nameTv.setTextColor(tokens.ink);
        nameTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f);
        nameCol.addView(nameTv);

        TextView handleTv = new TextView(ctx);
        handleTv.setText("@" + userId);
        handleTv.setTextColor(tokens.inkMuted);
        handleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        nameCol.addView(handleTv);

        header.addView(nameCol, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(header);

        TextView bioTv = new TextView(ctx);
        bioTv.setText(ctx.getString(R.string.rw_community_profile_bio_empty));
        bioTv.setTextColor(tokens.inkMuted);
        bioTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        bioTv.setPadding(0, Math.round(14 * d), 0, Math.round(4 * d));
        root.addView(bioTv);

        CommunityMediaHelper.bindImage(avatarImg, fallbackAvatarUrl, repo, worker);

        Handler main = new Handler(Looper.getMainLooper());
        worker.execute(() -> {
            CommunityRepository.Result<CommunityModels.PublicProfile> res = repo.publicProfile(userId);
            if (res.data == null) return;
            CommunityModels.PublicProfile p = res.data;
            main.post(() -> {
                if (p.displayName != null && !p.displayName.isEmpty()) {
                    nameTv.setText(p.displayName);
                }
                if (p.username != null && !p.username.isEmpty()) {
                    handleTv.setText("@" + p.username);
                }
                if (p.bio != null && !p.bio.trim().isEmpty()) {
                    bioTv.setText(p.bio);
                    bioTv.setTextColor(tokens.ink);
                }
                if (p.avatarUrl != null && !p.avatarUrl.isEmpty()) {
                    CommunityMediaHelper.bindImage(avatarImg, p.avatarUrl, repo, worker);
                }
            });
        });

        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(ctx)
                .setView(root)
                .setPositiveButton(android.R.string.ok, null);
        if (!isSelf && onBlock != null) {
            builder.setNeutralButton(R.string.rw_community_block, (d1, w) -> onBlock.run());
        }
        return builder.show();
    }
}
