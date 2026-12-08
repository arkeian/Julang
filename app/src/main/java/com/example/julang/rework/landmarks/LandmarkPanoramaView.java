package com.example.julang.rework.landmarks;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.Collections;
import java.util.List;

/**
 * Zero-per-frame-allocation Canvas stage for prerendered landmark viewpoints with pan/zoom
 * and interactive saffron hotspot beacons ([3D011], [3D014], [PER009]).
 */
public class LandmarkPanoramaView extends View {

    public interface HotspotListener {
        void onHotspotSelected(@NonNull LandmarkSceneModel.Hotspot hotspot);
    }

    private final Paint bitmapPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint pinFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pinRingPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pinInnerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Matrix drawMatrix = new Matrix();
    private final RectF drawnBounds = new RectF();

    private Bitmap currentBitmap;
    private List<LandmarkSceneModel.Hotspot> hotspots = Collections.emptyList();
    private String selectedHotspotId;
    private HotspotListener hotspotListener;

    private float zoomFactor = 1.0f;
    private float panX;
    private float panY;
    private float downX;
    private float downY;
    private float lastTouchX;
    private float lastTouchY;
    private boolean movedDuringTouch;
    private int accentColor = 0xFF9A5B00;
    private int primaryColor = 0xFF007A45;

    public LandmarkPanoramaView(@NonNull Context context) {
        this(context, null);
    }

    public LandmarkPanoramaView(@NonNull Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public LandmarkPanoramaView(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        pinFillPaint.setStyle(Paint.Style.FILL);
        pinRingPaint.setStyle(Paint.Style.STROKE);
        pinRingPaint.setStrokeWidth(dp(2.5f));
        pinRingPaint.setColor(0xFFFFFFFF);
        pinInnerPaint.setStyle(Paint.Style.FILL);
        pinInnerPaint.setColor(0xFFFFFFFF);
        setClickable(true);
        setFocusable(true);
    }

    public void setThemeColors(int primaryColor, int accentColor) {
        this.primaryColor = primaryColor;
        this.accentColor = accentColor;
        invalidate();
    }

    public void setHotspotListener(@Nullable HotspotListener listener) {
        this.hotspotListener = listener;
    }

    public void setViewpointData(
            @Nullable Bitmap bitmap,
            @Nullable List<LandmarkSceneModel.Hotspot> nextHotspots,
            @Nullable String activeHotspotId) {
        this.currentBitmap = bitmap;
        this.hotspots = nextHotspots == null ? Collections.emptyList() : nextHotspots;
        this.selectedHotspotId = activeHotspotId;
        this.panX = 0f;
        this.panY = 0f;
        invalidate();
    }

    public void setSelectedHotspotId(@Nullable String id) {
        this.selectedHotspotId = id;
        invalidate();
    }

    public boolean toggleZoom() {
        zoomFactor = zoomFactor > 1.2f ? 1.0f : 1.65f;
        if (zoomFactor <= 1.01f) {
            panX = 0f;
            panY = 0f;
        }
        invalidate();
        return zoomFactor > 1.2f;
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        float vw = getWidth();
        float vh = getHeight();
        if (vw <= 0f || vh <= 0f || currentBitmap == null || currentBitmap.isRecycled()) {
            return;
        }
        float bw = currentBitmap.getWidth();
        float bh = currentBitmap.getHeight();
        float baseScale = Math.max(vw / bw, vh / bh) * zoomFactor;
        float drawnW = bw * baseScale;
        float drawnH = bh * baseScale;
        float maxPanX = Math.max(0f, (drawnW - vw) * 0.5f);
        float maxPanY = Math.max(0f, (drawnH - vh) * 0.5f);
        float clampedX = Math.max(-maxPanX, Math.min(maxPanX, panX));
        float clampedY = Math.max(-maxPanY, Math.min(maxPanY, panY));
        panX = clampedX;
        panY = clampedY;

        float left = (vw - drawnW) * 0.5f + clampedX;
        float top = (vh - drawnH) * 0.5f + clampedY;
        drawnBounds.set(left, top, left + drawnW, top + drawnH);

        drawMatrix.reset();
        drawMatrix.setScale(baseScale, baseScale);
        drawMatrix.postTranslate(left, top);
        canvas.drawBitmap(currentBitmap, drawMatrix, bitmapPaint);

        float radius = dp(11f);
        float selectedRadius = dp(14f);
        for (int i = 0; i < hotspots.size(); i++) {
            LandmarkSceneModel.Hotspot h = hotspots.get(i);
            float cx = drawnBounds.left + drawnBounds.width() * h.xRatio;
            float cy = drawnBounds.top + drawnBounds.height() * h.yRatio;
            boolean active = h.id != null && h.id.equals(selectedHotspotId);
            float r = active ? selectedRadius : radius;
            pinFillPaint.setColor(active ? primaryColor : accentColor);
            canvas.drawCircle(cx, cy, r, pinFillPaint);
            canvas.drawCircle(cx, cy, r, pinRingPaint);
            canvas.drawCircle(cx, cy, dp(3.5f), pinInnerPaint);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            downX = event.getX();
            downY = event.getY();
            lastTouchX = downX;
            lastTouchY = downY;
            movedDuringTouch = false;
            return true;
        } else if (action == MotionEvent.ACTION_MOVE) {
            float dx = event.getX() - lastTouchX;
            float dy = event.getY() - lastTouchY;
            lastTouchX = event.getX();
            lastTouchY = event.getY();
            if (Math.hypot(event.getX() - downX, event.getY() - downY) > dp(8f)) {
                movedDuringTouch = true;
                panX += dx;
                panY += dy;
                invalidate();
            }
            return true;
        } else if (action == MotionEvent.ACTION_UP) {
            if (!movedDuringTouch) {
                handleTap(event.getX(), event.getY());
                performClick();
            }
            return true;
        }
        return super.onTouchEvent(event);
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }

    private void handleTap(float tx, float ty) {
        if (hotspots.isEmpty() || drawnBounds.width() <= 0f) return;
        float bestDist = dp(32f);
        LandmarkSceneModel.Hotspot matched = null;
        for (LandmarkSceneModel.Hotspot h : hotspots) {
            float cx = drawnBounds.left + drawnBounds.width() * h.xRatio;
            float cy = drawnBounds.top + drawnBounds.height() * h.yRatio;
            float d = (float) Math.hypot(tx - cx, ty - cy);
            if (d <= bestDist) {
                bestDist = d;
                matched = h;
            }
        }
        if (matched != null) {
            selectedHotspotId = matched.id;
            invalidate();
            if (hotspotListener != null) {
                hotspotListener.onHotspotSelected(matched);
            }
        }
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }
}
