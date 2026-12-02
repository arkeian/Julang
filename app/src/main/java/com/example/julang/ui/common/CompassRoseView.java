package com.example.julang.ui.common;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;

import com.example.julang.R;
import com.example.julang.util.GeoUtils;

/** Kompas kecil yang digambar manual: mawar kompas + jarum utara. */
public class CompassRoseView extends View {

    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tick = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint north = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint south = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF oval = new RectF();
    private float azimuth;
    private boolean headingMode;

    public CompassRoseView(Context context) {
        super(context);
        init();
    }

    public CompassRoseView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public CompassRoseView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(dp(1.2f));
        ring.setColor(getColor(R.color.outline));
        tick.setStyle(Paint.Style.STROKE);
        tick.setStrokeWidth(dp(1f));
        tick.setColor(getColor(R.color.text_muted));
        text.setColor(getColor(R.color.text));
        text.setTextAlign(Paint.Align.CENTER);
        text.setTypeface(android.graphics.Typeface.create("sans-serif-medium",
                android.graphics.Typeface.NORMAL));
        north.setColor(getColor(R.color.tertiary));
        south.setColor(getColor(R.color.primary));
        dot.setColor(getColor(R.color.surface));
    }

    public void setAzimuth(float azimuth) {
        this.azimuth = GeoUtils.normalizeAngle(azimuth);
        invalidate();
    }

    public void setHeadingMode(boolean headingMode) {
        this.headingMode = headingMode;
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
        float cx = w / 2f;
        float cy = h / 2f;
        float radius = Math.min(w, h) * 0.40f;
        oval.set(cx - radius, cy - radius, cx + radius, cy + radius);
        ring.setStrokeWidth(dp(headingMode ? 2f : 1f));
        ring.setColor(getColor(headingMode ? R.color.primary : R.color.outline));
        canvas.drawCircle(cx, cy, radius, ring);

        float textSize = radius * 0.33f;
        text.setTextSize(textSize);
        tick.setStrokeWidth(dp(1f));

        canvas.save();
        canvas.rotate(-azimuth, cx, cy);
        boolean small = radius < dp(36);
        String[] labels = small
                ? new String[]{"U", "T", "S", "B"}
                : new String[]{"U", "TL", "T", "TG", "S", "BD", "B", "BL"};
        int step = small ? 90 : 45;
        for (int i = 0; i < labels.length; i++) {
            float angle = i * step;
            canvas.save();
            canvas.rotate(angle, cx, cy);
            float start = radius - dp(small ? 3 : 5);
            float end = radius + dp(small ? 2 : 4);
            tick.setColor(getColor(i == 0 ? R.color.tertiary : R.color.text_muted));
            canvas.drawLine(cx, cy - start, cx, cy - end, tick);
            if (!small || i == 0) {
                text.setColor(getColor(i == 0 ? R.color.tertiary : R.color.text));
                canvas.drawText(labels[i], cx, cy - radius + textSize + dp(1.5f), text);
            }
            canvas.restore();
        }
        if (!small) {
            for (int a = 0; a < 360; a += 15) {
                if (a % 45 == 0) {
                    continue;
                }
                canvas.save();
                canvas.rotate(a, cx, cy);
                canvas.drawLine(cx, cy - radius + dp(2), cx, cy - radius - dp(1), tick);
                canvas.restore();
            }
        }

        // Jarum: utara terakota, selatan teal.
        float needle = radius * 0.52f;
        android.graphics.Path pNorth = new android.graphics.Path();
        pNorth.moveTo(cx, cy - needle);
        pNorth.lineTo(cx - radius * 0.19f, cy);
        pNorth.lineTo(cx + radius * 0.19f, cy);
        pNorth.close();
        canvas.drawPath(pNorth, north);

        android.graphics.Path pSouth = new android.graphics.Path();
        pSouth.moveTo(cx, cy + needle * 0.72f);
        pSouth.lineTo(cx - radius * 0.16f, cy);
        pSouth.lineTo(cx + radius * 0.16f, cy);
        pSouth.close();
        canvas.drawPath(pSouth, south);

        canvas.drawCircle(cx, cy, radius * 0.09f, dot);
        canvas.restore();
    }

    private int getColor(int res) {
        return getContext().getColor(res);
    }

    private float dp(float value) {
        return value * getResources().getDisplayMetrics().density;
    }
}
