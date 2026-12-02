package com.example.julang.ui.common;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;

import com.example.julang.util.GeoUtils;

/**
 * Panah perspektif di atas kamera: menunjukkan arah destinasi relatif terhadap kompas HP.
 */
public class DirectionArrowView extends View {

    private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint left = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint right = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float relativeAngle;
    private boolean hasDestination;
    private String name = "";

    public DirectionArrowView(Context context) {
        super(context);
        init();
    }

    public DirectionArrowView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public DirectionArrowView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        glow.setColor(0x5536D6C7);
        left.setColor(0xFF7DD6CC);
        right.setColor(0xFF2B9E94);
        edge.setColor(0x99FFFFFF);
        edge.setStyle(Paint.Style.STROKE);
        edge.setStrokeWidth(dp(1.2f));
        label.setColor(Color.WHITE);
        label.setTextAlign(Paint.Align.CENTER);
        label.setTypeface(android.graphics.Typeface.create("sans-serif-medium",
                android.graphics.Typeface.NORMAL));
        setLayerType(LAYER_TYPE_SOFTWARE, null);
    }

    public void setDirection(float bearing, float azimuth, String destinationName) {
        relativeAngle = GeoUtils.angleDelta(azimuth, bearing);
        name = destinationName == null ? "" : destinationName;
        hasDestination = true;
        invalidate();
    }

    public void clearDirection() {
        hasDestination = false;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (!hasDestination) {
            return;
        }
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }
        float cx = w / 2f;
        float cy = h * 0.48f;
        float size = Math.min(w, h) * 0.22f;

        canvas.save();
        canvas.rotate(relativeAngle, cx, cy);

        Path glowPath = new Path();
        glowPath.moveTo(cx, cy - size);
        glowPath.lineTo(cx - size * 0.48f, cy + size * 0.32f);
        glowPath.lineTo(cx, cy + size * 0.05f);
        glowPath.lineTo(cx + size * 0.48f, cy + size * 0.32f);
        glowPath.close();
        glow.setMaskFilter(new android.graphics.BlurMaskFilter(dp(13),
                android.graphics.BlurMaskFilter.Blur.NORMAL));
        canvas.drawPath(glowPath, glow);

        Path leftPath = new Path();
        leftPath.moveTo(cx, cy - size);
        leftPath.lineTo(cx, cy + size * 0.05f);
        leftPath.lineTo(cx - size * 0.42f, cy + size * 0.28f);
        leftPath.close();
        canvas.drawPath(leftPath, left);

        Path rightPath = new Path();
        rightPath.moveTo(cx, cy - size);
        rightPath.lineTo(cx + size * 0.42f, cy + size * 0.28f);
        rightPath.lineTo(cx, cy + size * 0.05f);
        rightPath.close();
        canvas.drawPath(rightPath, right);

        Path edgePath = new Path();
        edgePath.moveTo(cx, cy - size);
        edgePath.lineTo(cx - size * 0.42f, cy + size * 0.28f);
        edgePath.lineTo(cx, cy + size * 0.05f);
        edgePath.lineTo(cx + size * 0.42f, cy + size * 0.28f);
        edgePath.close();
        canvas.drawPath(edgePath, edge);

        canvas.restore();

        label.setTextSize(dp(11));
        label.setColor(0xE6FFFFFF);
        canvas.drawText(name, cx, cy + size * 0.82f, label);
        label.setColor(0xFFE8C17A);
        label.setTextSize(dp(10));
        String hint = Math.abs(relativeAngle) < 10
                ? "Lurus ke depan" : (relativeAngle > 0 ? "Sedikit ke kanan" : "Sedikit ke kiri");
        canvas.drawText(hint, cx, cy + size * 0.82f + dp(15), label);
    }

    private float dp(float value) {
        return value * getResources().getDisplayMetrics().density;
    }
}
