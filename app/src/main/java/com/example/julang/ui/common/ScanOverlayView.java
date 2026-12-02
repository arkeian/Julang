package com.example.julang.ui.common;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.LinearInterpolator;

import androidx.annotation.Nullable;

/** Bingkai pemindai kamera + garis scan saat AI bekerja. */
public class ScanOverlayView extends View {

    private final Paint bracket = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
    private ValueAnimator animator;
    private float scanProgress;
    private boolean scanning;

    public ScanOverlayView(Context context) {
        super(context);
        init();
    }

    public ScanOverlayView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public ScanOverlayView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        bracket.setColor(0xCCFFFFFF);
        bracket.setStyle(Paint.Style.STROKE);
        bracket.setStrokeWidth(dp(2.2f));
        bracket.setStrokeCap(Paint.Cap.ROUND);
        line.setColor(0xFFE8C17A);
        line.setStrokeWidth(dp(2f));
        dot.setColor(0x99FFFFFF);
    }

    public void setScanning(boolean scanning) {
        this.scanning = scanning;
        if (scanning) {
            startScan();
        } else {
            stopScan();
        }
        invalidate();
    }

    private void startScan() {
        if (animator != null) {
            return;
        }
        animator = ValueAnimator.ofFloat(0f, 1f);
        animator.setDuration(1700);
        animator.setRepeatMode(ValueAnimator.RESTART);
        animator.setRepeatCount(ValueAnimator.INFINITE);
        animator.setInterpolator(new LinearInterpolator());
        animator.addUpdateListener(a -> {
            scanProgress = (float) a.getAnimatedValue();
            invalidate();
        });
        animator.start();
    }

    private void stopScan() {
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        stopScan();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }
        float boxW = Math.min(w * 0.72f, dp(280));
        float boxH = boxW * 0.72f;
        float left = (w - boxW) / 2f;
        float top = (h - boxH) / 2f;
        float right = left + boxW;
        float bottom = top + boxH;
        float len = Math.min(boxW, boxH) * 0.14f;

        Path p = new Path();
        p.moveTo(left, top + len);
        p.lineTo(left, top);
        p.lineTo(left + len, top);
        p.moveTo(right - len, top);
        p.lineTo(right, top);
        p.lineTo(right, top + len);
        p.moveTo(right, bottom - len);
        p.lineTo(right, bottom);
        p.lineTo(right - len, bottom);
        p.moveTo(left + len, bottom);
        p.lineTo(left, bottom);
        p.lineTo(left, bottom - len);
        canvas.drawPath(p, bracket);

        canvas.drawCircle(w / 2f, h / 2f, dp(3), dot);

        if (scanning) {
            float y = top + boxH * scanProgress;
            canvas.drawLine(left + dp(8), y, right - dp(8), y, line);
        }
    }

    private float dp(float value) {
        return value * getResources().getDisplayMetrics().density;
    }
}
