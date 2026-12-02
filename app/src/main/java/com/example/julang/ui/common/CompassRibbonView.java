package com.example.julang.ui.common;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;

import com.example.julang.util.GeoUtils;

/** Pita kompas horizontal untuk HUD kamera/AR. */
public class CompassRibbonView extends View {

    private final Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint accent = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private float azimuth;

    public CompassRibbonView(Context context) {
        super(context);
        init();
    }

    public CompassRibbonView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public CompassRibbonView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        bg.setColor(0xB30B1412);
        line.setColor(0xCCFFFFFF);
        line.setStrokeWidth(dp(1));
        text.setColor(0xE6FFFFFF);
        text.setTextAlign(Paint.Align.CENTER);
        text.setTextSize(dp(11));
        text.setTypeface(android.graphics.Typeface.create("sans-serif-medium",
                android.graphics.Typeface.NORMAL));
        accent.setColor(0xFFE8C17A);
        accent.setStyle(Paint.Style.FILL);
    }

    public void setAzimuth(float azimuth) {
        this.azimuth = GeoUtils.normalizeAngle(azimuth);
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }
        rect.set(dp(8), dp(4), w - dp(8), h - dp(8));
        canvas.drawRoundRect(rect, dp(16), dp(16), bg);

        float cx = w / 2f;
        float baseY = h * 0.64f;
        float pxPerDegree = w / 130f;
        String[] labels = {"U", "TL", "T", "TG", "S", "BD", "B", "BL"};
        text.setTextSize(dp(10));

        for (int deg = -180; deg <= 180; deg += 15) {
            float absolute = GeoUtils.normalizeAngle(azimuth + deg);
            float x = cx + deg * pxPerDegree;
            if (x < dp(16) || x > w - dp(16)) {
                continue;
            }
            boolean major = Math.round(absolute) % 45 == 0;
            float len = major ? dp(13) : dp(7);
            line.setAlpha(major ? 210 : 110);
            canvas.drawLine(x, baseY - len, x, baseY, line);
            if (major) {
                int index = Math.round(absolute / 45f) % 8;
                if (index == 0) {
                    text.setColor(0xFFE8C17A);
                } else {
                    text.setColor(0xE6FFFFFF);
                }
                canvas.drawText(labels[index], x, baseY - len - dp(5), text);
            }
        }

        // Indikator tengah.
        android.graphics.Path p = new android.graphics.Path();
        p.moveTo(cx, baseY + dp(3));
        p.lineTo(cx - dp(7), baseY + dp(12));
        p.lineTo(cx + dp(7), baseY + dp(12));
        p.close();
        canvas.drawPath(p, accent);
    }

    private float dp(float value) {
        return value * getResources().getDisplayMetrics().density;
    }
}
