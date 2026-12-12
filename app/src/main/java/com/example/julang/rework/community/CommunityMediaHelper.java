package com.example.julang.rework.community;

import android.content.Context;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.ImageView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.julang.rework.discover.LocalImageDecoder;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.function.BooleanSupplier;
import java.util.function.Function;

/**
 * Compresses selected gallery/camera/sticker frames cleanly to metadata-free JPEG <= 1280px / <= 2MB
 * and decodes fetched community images within bounded dimensions without cross-account caching.
 */
public final class CommunityMediaHelper {
    private static final int MAX_DIM = 1280;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private CommunityMediaHelper() {}

    @Nullable
    public static byte[] compressToSanitizedJpeg(@NonNull Context ctx, @NonNull Uri uri) {
        try {
            InputStream is = ctx.getContentResolver().openInputStream(uri);
            if (is == null) return null;
            Bitmap decoded = LocalImageDecoder.decode(is);
            return compressBitmapToJpeg(decoded);
        } catch (Exception ignored) {
            return null;
        }
    }

    @Nullable
    public static byte[] compressBitmapToJpeg(@NonNull Bitmap bmp) {
        Bitmap current = bmp;
        try {
            int w = current.getWidth();
            int h = current.getHeight();
            if (w > MAX_DIM || h > MAX_DIM) {
                float scale = Math.min((float) MAX_DIM / w, (float) MAX_DIM / h);
                Bitmap scaled = Bitmap.createScaledBitmap(
                        current, Math.max(1, Math.round(w * scale)), Math.max(1, Math.round(h * scale)), true);
                if (scaled != current) current.recycle();
                current = scaled;
            }
            for (int quality : new int[]{84, 72, 60}) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                if (current.compress(Bitmap.CompressFormat.JPEG, quality, out)
                        && out.size() <= CommunityRepository.MAX_UPLOAD_BYTES) {
                    return out.toByteArray();
                }
            }
            return null;
        } catch (Exception ignored) {
            return null;
        } finally {
            if (!current.isRecycled()) current.recycle();
            if (bmp != current && !bmp.isRecycled()) bmp.recycle();
        }
    }

    public static void bindImageWithFetcher(
            @NonNull ImageView target,
            @Nullable String url,
            @NonNull Function<String, byte[]> fetcher,
            @NonNull ExecutorService worker,
            @NonNull BooleanSupplier stillCurrent) {
        if (url == null || url.trim().isEmpty()) {
            target.setImageDrawable(null);
            target.setVisibility(View.GONE);
            target.setTag(null);
            return;
        }
        Object requestTag = new Object();
        target.setTag(requestTag);
        target.setImageDrawable(null);
        target.setVisibility(View.GONE);
        worker.execute(() -> {
            if (!stillCurrent.getAsBoolean()) return;
            byte[] raw = fetcher.apply(url);
            if (raw == null || raw.length == 0) return;
            Bitmap bmp;
            try {
                bmp = LocalImageDecoder.decode(new ByteArrayInputStream(raw));
            } catch (java.io.IOException invalidImage) {
                return;
            }
            MAIN.post(() -> {
                if (requestTag == target.getTag() && stillCurrent.getAsBoolean()) {
                    target.setImageBitmap(bmp);
                    target.setVisibility(View.VISIBLE);
                } else {
                    bmp.recycle();
                }
            });
        });
    }

    static void bindImage(
            @NonNull ImageView target,
            @Nullable String url,
            @NonNull CommunityRepository repo,
            @NonNull ExecutorService worker) {
        CommunityRepository.Identity expected = repo.current();
        bindImageWithFetcher(target, url, repo::loadImageBytes, worker, () -> {
            CommunityRepository.Identity current = repo.current();
            return expected == null ? current == null
                    : current != null && expected.account.equals(current.account)
                    && Objects.equals(expected.session, current.session);
        });
    }
}
