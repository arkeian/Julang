package com.example.julang.rework.startup;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.provider.Settings;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.LinearInterpolator;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.PathParser;

import com.example.julang.rework.core.contracts.PreferencesContract;
import com.example.julang.rework.mascot.JulangMascotView;
import com.example.julang.rework.mascot.MascotAnimationState;
import com.example.julang.rework.mascot.MascotPose;
import com.example.julang.rework.mascot.MascotPoseEvaluator;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * Full-bleed #009353 Nusantara parallax startup scene rendering exact sculpted landscape layers
 * (`startup_scene_v1.json`) + horizontally stationary right-facing flapping Julang hornbill.
 * Zero per-frame allocations in onDraw().
 */
public class JulangStartupSceneView extends View {

    private static final String SCENE_ASSET_PATH = "rework/startup/startup_scene_v1.json";

    private static final class CompiledShape {
        final Path path;
        final int color;

        CompiledShape(Path path, int color) {
            this.path = path;
            this.color = color;
        }
    }

    private final ParallaxLayerController parallax = new ParallaxLayerController();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint skyPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sunPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path sunShaftPath = new Path();
    private final Matrix sceneMatrix = new Matrix();

    private final List<CompiledShape> distantShapes = new ArrayList<>();
    private final List<CompiledShape> midgroundShapes = new ArrayList<>();
    private final List<CompiledShape> edgeTreeShapes = new ArrayList<>();
    private final List<CompiledShape> foregroundShapes = new ArrayList<>();

    private final JulangMascotView mascotRenderer;
    private StartupSceneModel sceneModel;
    private ValueAnimator animator;
    private long lastTickNs;
    private boolean reducedMotion;
    private boolean windowVisible = true;
    private ParallaxLayerController.LayerState currentLayers;
    private MascotPose currentFlyPose;

    public JulangStartupSceneView(@NonNull Context context) {
        this(context, null);
    }

    public JulangStartupSceneView(@NonNull Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public JulangStartupSceneView(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        paint.setStyle(Paint.Style.FILL);
        sunPaint.setStyle(Paint.Style.FILL);
        mascotRenderer = new JulangMascotView(context);
        loadScene(context);
        refreshFrameState(0f);
    }

    private void loadScene(Context context) {
        try (InputStream is = context.getAssets().open(SCENE_ASSET_PATH)) {
            sceneModel = StartupSceneModel.fromStream(is);
            compileList(sceneModel.distant, distantShapes);
            compileList(sceneModel.midground, midgroundShapes);
            compileList(sceneModel.edgeTrees, edgeTreeShapes);
            compileList(sceneModel.foreground, foregroundShapes);
            sunShaftPath.moveTo(360f, 0f);
            sunShaftPath.lineTo(720f, 0f);
            sunShaftPath.lineTo(520f, 860f);
            sunShaftPath.lineTo(120f, 860f);
            sunShaftPath.close();
        } catch (Exception ignored) {
            sceneModel = null;
        }
    }

    private static void compileList(List<StartupSceneModel.LayerPath> src, List<CompiledShape> dst) {
        dst.clear();
        for (StartupSceneModel.LayerPath lp : src) {
            Path p = PathParser.createPathFromPathData(lp.pathData);
            if (p != null) {
                dst.add(new CompiledShape(p, lp.fillArgb));
            }
        }
    }

    public ParallaxLayerController getParallaxController() {
        return parallax;
    }

    public void applyPreferences(PreferencesContract.PreferencesSnapshot snapshot) {
        boolean sysOff = systemAnimatorScale() <= 0f;
        this.reducedMotion = sysOff || (snapshot != null && snapshot.reducedMotion);
        refreshFrameState(0f);
        updateAnimator();
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w > 0 && h > 0 && sceneModel != null) {
            skyPaint.setShader(new LinearGradient(
                    0f, 0f, 0f, h,
                    new int[]{sceneModel.skyTopArgb, sceneModel.skyMidArgb, sceneModel.skyHorizonArgb},
                    new float[]{0f, 0.52f, 1f},
                    Shader.TileMode.CLAMP));
            sunPaint.setShader(new LinearGradient(
                    w * 0.8f, 0f, w * 0.2f, h * 0.68f,
                    0x387EE2AE, 0x007EE2AE,
                    Shader.TileMode.CLAMP));
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        windowVisible = getWindowVisibility() == VISIBLE;
        updateAnimator();
    }

    @Override
    protected void onDetachedFromWindow() {
        stopAnimator();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onVisibilityChanged(@NonNull View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        updateAnimator();
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        windowVisible = visibility == VISIBLE;
        updateAnimator();
    }

    private void updateAnimator() {
        if (!reducedMotion && windowVisible && isAttachedToWindow() && isShown()) {
            startAnimator();
        } else {
            stopAnimator();
        }
    }

    private void refreshFrameState(float dtSeconds) {
        currentLayers = parallax.advance(
                dtSeconds,
                sceneModel != null ? sceneModel.viewBoxWidth : 720f,
                reducedMotion);
        currentFlyPose = MascotPoseEvaluator.evaluate(
                MascotAnimationState.FLY,
                System.currentTimeMillis(),
                reducedMotion);
    }

    private void startAnimator() {
        if (animator != null) {
            return;
        }
        lastTickNs = System.nanoTime();
        animator = ValueAnimator.ofFloat(0f, 1f);
        animator.setDuration(1000L);
        animator.setRepeatCount(ValueAnimator.INFINITE);
        animator.setInterpolator(new LinearInterpolator());
        animator.addUpdateListener(a -> {
            long nowNs = System.nanoTime();
            float dt = (nowNs - lastTickNs) / 1_000_000_000f;
            lastTickNs = nowNs;
            refreshFrameState(dt);
            invalidate();
        });
        animator.start();
    }

    private void stopAnimator() {
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }
        if (sceneModel == null) {
            paint.setColor(0xFF009353);
            canvas.drawRect(0f, 0f, w, h, paint);
            return;
        }

        canvas.drawRect(0f, 0f, w, h, skyPaint);

        float scaleX = w / sceneModel.viewBoxWidth;
        float scaleY = h / sceneModel.viewBoxHeight;
        float coverScale = Math.max(scaleX, scaleY);
        float scaledW = sceneModel.viewBoxWidth * coverScale;
        float scaledH = sceneModel.viewBoxHeight * coverScale;
        float dxCenter = (w - scaledW) * 0.5f;
        float dyAnchor = (w > h)
                ? Math.max(h - scaledH, Math.min(0f, h - 1080f * coverScale))
                : (h - scaledH);
        sceneMatrix.reset();
        sceneMatrix.setScale(coverScale, coverScale);
        sceneMatrix.postTranslate(dxCenter, dyAnchor);

        int sScene = canvas.save();
        canvas.concat(sceneMatrix);
        canvas.drawPath(sunShaftPath, sunPaint);

        ParallaxLayerController.LayerState layers = currentLayers;
        if (layers == null) {
            canvas.restoreToCount(sScene);
            return;
        }
        drawTiledGroup(canvas, distantShapes, layers.distantOffsetPx, sceneModel.viewBoxWidth);
        drawTiledGroup(canvas, midgroundShapes, layers.midgroundOffsetPx, sceneModel.viewBoxWidth);

        int sTrees = canvas.save();
        canvas.translate(layers.edgeTreeSwayPx, 0f);
        drawGroup(canvas, edgeTreeShapes);
        canvas.restoreToCount(sTrees);
        canvas.restoreToCount(sScene);

        // Stationary horizontally centered right-facing Julang bird ([L003])
        float birdSize = Math.min(w * 0.44f, h * 0.30f);
        float birdLeft = w * layers.birdXRatio - birdSize * 0.5f;
        float hoverPx = layers.birdHoverYOffsetDp * getResources().getDisplayMetrics().density;
        float birdTop = h * 0.25f + hoverPx;
        if (currentFlyPose != null) {
            int sBird = canvas.save();
            canvas.translate(birdLeft, birdTop);
            mascotRenderer.drawRigToCanvas(canvas, currentFlyPose, birdSize, birdSize, true, false);
            canvas.restoreToCount(sBird);
        }

        // Foreground flora rendered in front of sky & bottom scrim
        int sFg = canvas.save();
        canvas.concat(sceneMatrix);
        drawTiledGroup(canvas, foregroundShapes, layers.foregroundOffsetPx, sceneModel.viewBoxWidth);
        canvas.restoreToCount(sFg);
    }

    private void drawTiledGroup(Canvas canvas, List<CompiledShape> shapes, float offsetPx, float tileW) {
        int s1 = canvas.save();
        canvas.translate(offsetPx, 0f);
        drawGroup(canvas, shapes);
        canvas.restoreToCount(s1);

        int s2 = canvas.save();
        canvas.translate(offsetPx + tileW, 0f);
        drawGroup(canvas, shapes);
        canvas.restoreToCount(s2);
    }

    private void drawGroup(Canvas canvas, List<CompiledShape> shapes) {
        for (int i = 0; i < shapes.size(); i++) {
            CompiledShape shape = shapes.get(i);
            paint.setColor(shape.color);
            canvas.drawPath(shape.path, paint);
        }
    }

    private float systemAnimatorScale() {
        try {
            return Settings.Global.getFloat(
                    getContext().getContentResolver(),
                    Settings.Global.ANIMATOR_DURATION_SCALE, 1.0f);
        } catch (Exception ignored) {
            return 1.0f;
        }
    }
}
