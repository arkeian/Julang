package com.example.julang.rework.community;

import android.content.ContentResolver;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.widget.ImageView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.concurrent.ExecutorService;

/**
 * Compresses selected gallery/camera/GIF frames cleanly to metadata-free JPEG <= 1280px
 * and caches fetched community images safely in memory.
 */
public final class CommunityMediaHelper {

    private static final int MAX_DIM = 1280;
    private static final LruCache<String, Bitmap> MEMORY_CACHE = new LruCache<>(64);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private CommunityMediaHelper() {}

    @Nullable
    public static byte[] compressToSanitizedJpeg(@NonNull Context ctx, @NonNull Uri uri) {
        try {
            ContentResolver resolver = ctx.getContentResolver();
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            try (InputStream is = resolver.openInputStream(uri)) {
                if (is == null) return null;
                BitmapFactory.decodeStream(is, null, bounds);
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                return null;
            }
            int sample = 1;
            while ((bounds.outWidth / sample) > MAX_DIM * 2 || (bounds.outHeight / sample) > MAX_DIM * 2) {
                sample *= 2;
            }
            BitmapFactory.Options decodeOpts = new BitmapFactory.Options();
            decodeOpts.inSampleSize = sample;
            Bitmap decoded;
            try (InputStream is = resolver.openInputStream(uri)) {
                if (is == null) return null;
                decoded = BitmapFactory.decodeStream(is, null, decodeOpts);
            }
            if (decoded == null) return null;
            int w = decoded.getWidth();
            int h = decoded.getHeight();
            if (w > MAX_DIM || h > MAX_DIM) {
                float scale = Math.min((float) MAX_DIM / w, (float) MAX_DIM / h);
                Bitmap scaled = Bitmap.createScaledBitmap(
                        decoded,
                        Math.max(1, Math.round(w * scale)),
                        Math.max(1, Math.round(h * scale)),
                        true);
                if (scaled != decoded) decoded.recycle();
                decoded = scaled;
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            decoded.compress(Bitmap.CompressFormat.JPEG, 84, out);
            decoded.recycle();
            return out.toByteArray();
        } catch (Exception ignored) {
            return null;
        }
    }

    @Nullable
    public static byte[] compressBitmapToJpeg(@NonNull Bitmap bmp) {
        try {
            int w = bmp.getWidth();
            int h = bmp.getHeight();
            Bitmap scaled = bmp;
            if (w > MAX_DIM || h > MAX_DIM) {
                float scale = Math.min((float) MAX_DIM / w, (float) MAX_DIM / h);
                scaled = Bitmap.createScaledBitmap(
                        bmp,
                        Math.max(1, Math.round(w * scale)),
                        Math.max(1, Math.round(h * scale)),
                        true);
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            scaled.compress(Bitmap.CompressFormat.JPEG, 84, out);
            if (scaled != bmp) scaled.recycle();
            bmp.recycle();
            return out.toByteArray();
        } catch (Exception ignored) {
            return null;
        }
    }

    public static void bindImageWithFetcher(
            @NonNull ImageView target,
            @Nullable String url,
            @NonNull java.util.function.Function<String, byte[]> fetcher,
            @NonNull ExecutorService worker) {
        if (url == null || url.trim().isEmpty()) {
            target.setVisibility(android.view.View.GONE);
            target.setTag(null);
            return;
        }
        target.setTag(url);
        Bitmap cached = MEMORY_CACHE.get(url);
        if (cached != null && !cached.isRecycled()) {
            target.setImageBitmap(cached);
            target.setVisibility(android.view.View.VISIBLE);
            return;
        }
        worker.execute(() -> {
            byte[] raw = fetcher.apply(url);
            if (raw == null || raw.length == 0) return;
            Bitmap bmp = BitmapFactory.decodeByteArray(raw, 0, raw.length);
            if (bmp == null) return;
            MEMORY_CACHE.put(url, bmp);
            MAIN.post(() -> {
                if (url.equals(target.getTag())) {
                    target.setImageBitmap(bmp);
                    target.setVisibility(android.view.View.VISIBLE);
                }
            });
        });
    }

    static void bindImage(
            @NonNull ImageView target,
            @Nullable String url,
            @NonNull CommunityRepository repo,
            @NonNull ExecutorService worker) {
        bindImageWithFetcher(target, url, repo::loadImageBytes, worker);
    }
}
