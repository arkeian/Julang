package com.example.julang.ui.common;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.drawable.Drawable;

import androidx.appcompat.content.res.AppCompatResources;

/**
 * Pembuat ikon marker kustom (gambar/ikon) secara programatik:
 * pin lokasi rute & badge POI dengan emoji kategori.
 */
public final class MarkerIconFactory {

    private MarkerIconFactory() {
    }

    /** Pin titik rute (asal/lintasan/tujuan) dengan warna khusus. */
    public static Bitmap pin(Context ctx, int warna, String glyph) {
        float d = ctx.getResources().getDisplayMetrics().density;
        int w = Math.round(34 * d);
        int h = Math.round(44 * d);
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        float cx = w / 2f, cy = h * 0.36f, r = w * 0.34f;

        Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        fill.setColor(warna);
        c.drawCircle(cx, cy, r, fill);

        Path ekor = new Path();
        ekor.moveTo(cx - r * 0.62f, cy + r * 0.72f);
        ekor.quadTo(cx, cy + r * 1.05f, cx, h - 2 * d);
        ekor.quadTo(cx, cy + r * 1.05f, cx + r * 0.62f, cy + r * 0.72f);
        c.drawPath(ekor, fill);

        Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(2.5f * d);
        ring.setColor(Color.WHITE);
        c.drawCircle(cx, cy, r - 1.2f * d, ring);

        if (glyph != null && !glyph.isEmpty()) {
            Paint txt = new Paint(Paint.ANTI_ALIAS_FLAG);
            txt.setColor(Color.WHITE);
            txt.setTextAlign(Paint.Align.CENTER);
            txt.setTextSize(r * 0.95f);
            float baseline = cy - (txt.descent() + txt.ascent()) / 2f;
            c.drawText(glyph, cx, baseline, txt);
        }
        return bmp;
    }

    /** Badge bulat POI: ring berwarna kategori + ikon vektor di tengah. */
    public static Bitmap badge(Context ctx, int ring, int iconRes) {
        float d = ctx.getResources().getDisplayMetrics().density;
        int size = Math.round(34 * d);
        Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        float cx = size / 2f, r = size * 0.42f;

        Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
        bg.setColor(Color.WHITE);
        c.drawCircle(cx, cx, r, bg);

        Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(3f * d);
        stroke.setColor(ring);
        c.drawCircle(cx, cx, r - 1.5f * d, stroke);

        Drawable icon = AppCompatResources.getDrawable(ctx, iconRes);
        if (icon != null) {
            icon = icon.mutate();
            icon.setTint(0xFF4A4456);
            int isz = Math.round(17 * d);
            icon.setBounds(Math.round(cx - isz / 2f), Math.round(cx - isz / 2f),
                    Math.round(cx + isz / 2f), Math.round(cx + isz / 2f));
            icon.draw(c);
        }
        return bmp;
    }

    /** Titik lokasi pengguna: lingkaran biru dengan cincin putih. */
    public static Bitmap userDot(Context ctx) {
        float d = ctx.getResources().getDisplayMetrics().density;
        int size = Math.round(30 * d);
        Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        float cx = size / 2f;
        Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
        ring.setColor(Color.WHITE);
        c.drawCircle(cx, cx, size * 0.44f, ring);
        Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
        dot.setColor(0xFF165B57);
        c.drawCircle(cx, cx, size * 0.32f, dot);
        Paint core = new Paint(Paint.ANTI_ALIAS_FLAG);
        core.setColor(Color.WHITE);
        c.drawCircle(cx, cx, size * 0.12f, core);
        return bmp;
    }

    /** Warna pin titik rute berdasarkan urutan (asal, lintasan, tujuan). */
    public static int warnaTitikRute(int index, int total) {
        if (index == 0) {
            return Color.parseColor("#7FC8A9"); // asal - mint
        }
        if (index == total - 1) {
            return Color.parseColor("#EF6F8E"); // tujuan - sakura
        }
        return Color.parseColor("#FFD166"); // lintasan - amber
    }
}

