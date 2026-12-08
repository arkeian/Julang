package com.example.julang.rework.downloads;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.graphics.drawable.DrawableCompat;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.example.julang.R;
import com.example.julang.rework.design.JulangTactileButton;
import com.example.julang.rework.design.JulangTokens;

import java.util.Locale;
import java.util.Objects;

/**
 * RecyclerView adapter for W08 versioned offline asset packs ([3D015]-[3D017], [PER003]).
 */
final class AssetPackAdapter extends ListAdapter<AssetPackDownloadManager.PackState, AssetPackAdapter.PackViewHolder> {

    interface Listener {
        void onRequestDownload(AssetPackManifest pack);
        void onPause(AssetPackManifest pack);
        void onCancel(AssetPackManifest pack);
        void onDelete(AssetPackManifest pack);
    }

    private static final DiffUtil.ItemCallback<AssetPackDownloadManager.PackState> DIFF =
            new DiffUtil.ItemCallback<AssetPackDownloadManager.PackState>() {
                @Override
                public boolean areItemsTheSame(
                        @NonNull AssetPackDownloadManager.PackState a,
                        @NonNull AssetPackDownloadManager.PackState b) {
                    return Objects.equals(a.manifest.packId, b.manifest.packId);
                }

                @Override
                public boolean areContentsTheSame(
                        @NonNull AssetPackDownloadManager.PackState a,
                        @NonNull AssetPackDownloadManager.PackState b) {
                    return Objects.equals(a.status, b.status)
                            && a.downloadedBytes == b.downloadedBytes
                            && a.percent == b.percent
                            && Objects.equals(a.lastErrorCode, b.lastErrorCode);
                }
            };

    private final JulangTokens tokens;
    private final boolean reducedMotion;
    private final Listener listener;

    AssetPackAdapter(JulangTokens tokens, boolean reducedMotion, Listener listener) {
        super(DIFF);
        this.tokens = tokens;
        this.reducedMotion = reducedMotion;
        this.listener = listener;
    }

    @NonNull
    @Override
    public PackViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.rw_downloads_pack_card, parent, false);
        return new PackViewHolder(v);
    }

    @Override
    public void onBindViewHolder(@NonNull PackViewHolder h, int position) {
        h.bind(getItem(position), tokens, reducedMotion, listener);
    }

    static final class PackViewHolder extends RecyclerView.ViewHolder {
        private final ImageView icon;
        private final TextView titleTv;
        private final TextView statusPill;
        private final TextView summaryTv;
        private final TextView metaTv;
        private final ProgressBar progressBar;
        private final LinearLayout actionsRow;

        PackViewHolder(@NonNull View itemView) {
            super(itemView);
            icon = itemView.findViewById(R.id.rw_downloads_card_icon);
            titleTv = itemView.findViewById(R.id.rw_downloads_card_title);
            statusPill = itemView.findViewById(R.id.rw_downloads_card_status);
            summaryTv = itemView.findViewById(R.id.rw_downloads_card_summary);
            metaTv = itemView.findViewById(R.id.rw_downloads_card_meta);
            progressBar = itemView.findViewById(R.id.rw_downloads_card_progress);
            actionsRow = itemView.findViewById(R.id.rw_downloads_card_actions);
        }

        void bind(
                AssetPackDownloadManager.PackState state,
                JulangTokens tokens,
                boolean reducedMotion,
                Listener listener) {
            Context ctx = itemView.getContext();
            AssetPackManifest m = state.manifest;

            if (icon.getDrawable() != null) {
                DrawableCompat.setTint(DrawableCompat.wrap(icon.getDrawable().mutate()), tokens.primary);
            }
            titleTv.setTextColor(tokens.ink);
            titleTv.setText(m.title);

            summaryTv.setTextColor(tokens.inkMuted);
            summaryTv.setText(m.summary);

            String dateShort = (m.updatedAtIso != null && m.updatedAtIso.length() >= 10)
                    ? m.updatedAtIso.substring(0, 10) : "2026-12-09";
            metaTv.setTextColor(tokens.inkMuted);
            metaTv.setText(ctx.getString(R.string.rw_downloads_meta_line,
                    m.version, formatBytes(m.byteSize), m.license, dateShort));

            int pillBg = tokens.primaryContainer;
            int pillInk = tokens.primary;
            String statusText;
            switch (state.status) {
                case WAITING_WIFI:
                    statusText = ctx.getString(R.string.rw_downloads_state_waiting_wifi);
                    pillBg = tokens.warning;
                    pillInk = tokens.onWarning;
                    break;
                case DOWNLOADING:
                    statusText = ctx.getString(R.string.rw_downloads_state_downloading, state.percent);
                    break;
                case PAUSED:
                    statusText = ctx.getString(R.string.rw_downloads_state_paused);
                    break;
                case VERIFYING:
                    statusText = ctx.getString(R.string.rw_downloads_state_verifying);
                    break;
                case INSTALLED:
                    statusText = ctx.getString(R.string.rw_downloads_state_installed);
                    pillBg = tokens.primary;
                    pillInk = tokens.onPrimary;
                    break;
                case FAILED:
                    statusText = ctx.getString(R.string.rw_downloads_state_failed);
                    pillBg = tokens.error;
                    pillInk = tokens.onError;
                    break;
                case INSUFFICIENT_STORAGE:
                    statusText = ctx.getString(R.string.rw_downloads_state_storage);
                    pillBg = tokens.error;
                    pillInk = tokens.onError;
                    break;
                default:
                    statusText = ctx.getString(R.string.rw_downloads_state_available);
                    break;
            }
            GradientDrawable spBg = new GradientDrawable();
            spBg.setColor(pillBg);
            spBg.setCornerRadius(dp(ctx, 99));
            statusPill.setBackground(spBg);
            statusPill.setTextColor(pillInk);
            statusPill.setText(statusText);

            if (state.status == AssetPackDownloadManager.Status.DOWNLOADING
                    || state.status == AssetPackDownloadManager.Status.PAUSED
                    || state.status == AssetPackDownloadManager.Status.VERIFYING) {
                progressBar.setVisibility(View.VISIBLE);
                progressBar.setIndeterminate(state.status == AssetPackDownloadManager.Status.VERIFYING);
                progressBar.setProgress(state.percent);
                progressBar.setProgressTintList(ColorStateList.valueOf(tokens.primary));
                progressBar.setProgressBackgroundTintList(ColorStateList.valueOf(tokens.primaryContainer));
            } else {
                progressBar.setVisibility(View.GONE);
            }

            actionsRow.removeAllViews();
            if (state.status == AssetPackDownloadManager.Status.AVAILABLE
                    || state.status == AssetPackDownloadManager.Status.WAITING_WIFI) {
                addActionBtn(ctx, tokens, reducedMotion, ctx.getString(R.string.rw_downloads_action_download),
                        true, () -> listener.onRequestDownload(m));
            } else if (state.status == AssetPackDownloadManager.Status.DOWNLOADING) {
                addActionBtn(ctx, tokens, reducedMotion, ctx.getString(R.string.rw_downloads_action_pause),
                        false, () -> listener.onPause(m));
                addActionBtn(ctx, tokens, reducedMotion, ctx.getString(R.string.rw_downloads_action_cancel),
                        false, () -> listener.onCancel(m));
            } else if (state.status == AssetPackDownloadManager.Status.PAUSED) {
                addActionBtn(ctx, tokens, reducedMotion, ctx.getString(R.string.rw_downloads_action_resume),
                        true, () -> listener.onRequestDownload(m));
                addActionBtn(ctx, tokens, reducedMotion, ctx.getString(R.string.rw_downloads_action_cancel),
                        false, () -> listener.onCancel(m));
            } else if (state.status == AssetPackDownloadManager.Status.FAILED
                    || state.status == AssetPackDownloadManager.Status.INSUFFICIENT_STORAGE) {
                addActionBtn(ctx, tokens, reducedMotion, ctx.getString(R.string.rw_downloads_action_retry),
                        true, () -> listener.onRequestDownload(m));
            } else if (state.status == AssetPackDownloadManager.Status.INSTALLED) {
                addActionBtn(ctx, tokens, reducedMotion, ctx.getString(R.string.rw_downloads_action_delete),
                        false, () -> listener.onDelete(m));
            }
        }

        private void addActionBtn(
                Context ctx,
                JulangTokens tokens,
                boolean reducedMotion,
                String label,
                boolean primary,
                Runnable onClick) {
            JulangTactileButton b = new JulangTactileButton(ctx);
            b.setText(label);
            b.setButtonStyle(primary ? JulangTactileButton.Style.PRIMARY : JulangTactileButton.Style.SECONDARY);
            b.applyTokens(tokens, reducedMotion, true, true, false, 1.0f);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
            if (actionsRow.getChildCount() > 0) {
                lp.setMarginStart(dp(ctx, 8));
            }
            b.setOnClickListener(v -> onClick.run());
            actionsRow.addView(b, lp);
        }

        static String formatBytes(long bytes) {
            if (bytes < 1024L) return bytes + " B";
            double kb = bytes / 1024.0;
            if (kb < 1024.0) return String.format(Locale.ROOT, "%.0f KB", kb);
            return String.format(Locale.ROOT, "%.1f MB", kb / 1024.0);
        }

        private static int dp(Context ctx, int v) {
            return Math.round(v * ctx.getResources().getDisplayMetrics().density);
        }
    }
}
