package com.example.julang.rework.mascot;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.AssetManager;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.provider.Settings;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.LinearInterpolator;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.PathParser;

import com.example.julang.rework.core.contracts.MascotEvent;
import com.example.julang.rework.core.contracts.PreferencesContract;

import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

/**
 * Zero-per-frame-allocation Canvas renderer for the reworked Julang hornbill rig (`julang_rig_v1.json`).
 * Preserves IDLE 1:1 with julang-color-v27.svg, morphs matched-topology cubic Bezier wing tiers
 * in FLIGHT/WAVE, renders crisp rounded-cap eyelids, and supports mirrored right-facing flight.
 */
public class JulangMascotView extends View {

    private static final String RIG_ASSET_PATH = "rework/mascot/julang_rig_v1.json";

    private static final int COLOR_NEAR_PRIMARY = 0xFF344F6B;
    private static final int COLOR_NEAR_SECONDARY = 0xFF466D88;
    private static final int COLOR_NEAR_COVER = 0xFF628EA7;
    private static final int COLOR_FAR_PRIMARY = 0xFF2B4159;
    private static final int COLOR_FAR_SECONDARY = 0xFF395B74;
    private static final int COLOR_FAR_COVER = 0xFF517A92;

    private final MascotStateMachine stateMachine = new MascotStateMachine();
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Matrix rootMatrix = new Matrix();

    private final Map<String, Path> compiledPaths = new HashMap<>();
    private final Map<String, Integer> pathColors = new HashMap<>();
    private final Map<String, String> pathClips = new HashMap<>();
    private final Map<String, Path> compiledClips = new HashMap<>();

    // Pre-allocated morphing Paths (0 per-frame allocation)
    private final Path morphNearPrimary = new Path();
    private final Path morphNearSecondary = new Path();
    private final Path morphNearCover = new Path();
    private final Path morphFarPrimary = new Path();
    private final Path morphFarSecondary = new Path();
    private final Path morphFarCover = new Path();
    private final float[] tempPts = new float[MascotRigModel.EXPECTED_MORPH_VERTEX_COUNT * 2];

    private MascotRigModel rigModel;
    private MascotStateMachine.RenderFrame lastFrame;
    private ValueAnimator frameTicker;
    private boolean lowPowerMode;
    private boolean windowVisible = true;
    private boolean facingRight;
    private boolean bustCropMode;

    public JulangMascotView(@NonNull Context context) {
        this(context, null);
    }

    public JulangMascotView(@NonNull Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public JulangMascotView(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        fillPaint.setStyle(Paint.Style.FILL);
        linePaint.setStyle(Paint.Style.STROKE);
        linePaint.setStrokeCap(Paint.Cap.ROUND);
        loadRigFromAssets(context.getAssets());
        applyPreferences(PreferencesContract.PreferencesSnapshot.defaults());
    }

    private void loadRigFromAssets(AssetManager assets) {
        try (InputStream is = assets.open(RIG_ASSET_PATH)) {
            rigModel = MascotRigModel.fromStream(is);
            for (Map.Entry<String, String> e : rigModel.getClipPaths().entrySet()) {
                Path p = PathParser.createPathFromPathData(e.getValue());
                if (p != null) {
                    compiledClips.put(e.getKey(), p);
                }
            }
            compilePartGroup(rigModel.getParts());
            compilePartGroup(rigModel.getReconstructedParts());
        } catch (Exception ignored) {
            rigModel = null;
        }
    }

    private void compilePartGroup(Map<String, MascotRigModel.Part> group) {
        for (MascotRigModel.Part part : group.values()) {
            Path p = PathParser.createPathFromPathData(part.pathData);
            if (p != null) {
                compiledPaths.put(part.id, p);
                pathColors.put(part.id, part.fillArgb);
                if (part.clipId != null) {
                    pathClips.put(part.id, part.clipId);
                }
            }
        }
    }

    public MascotStateMachine getStateMachine() {
        return stateMachine;
    }

    public void setFacingRight(boolean facingRight) {
        this.facingRight = facingRight;
        invalidate();
    }

    public void setBustCropMode(boolean bustCropMode) {
        this.bustCropMode = bustCropMode;
        invalidate();
    }

    public void applyPreferences(PreferencesContract.PreferencesSnapshot snapshot) {
        stateMachine.applyPreferences(snapshot, systemAnimatorScale());
        lastFrame = stateMachine.step(System.currentTimeMillis());
        updateTickerState();
        invalidate();
    }

    public void dispatchMascotEvent(@NonNull MascotEvent event) {
        long now = System.currentTimeMillis();
        stateMachine.enqueueEvent(event, now);
        lastFrame = stateMachine.step(now);
        if (lastFrame.pendingAccessibleCue != null) {
            announceForAccessibility(lastFrame.pendingAccessibleCue);
        }
        updateTickerState();
        invalidate();
    }

    public void setBaselineLoopState(@NonNull MascotAnimationState loopState) {
        long now = System.currentTimeMillis();
        stateMachine.setBaselineLoopState(loopState, now);
        lastFrame = stateMachine.step(now);
        updateTickerState();
        invalidate();
    }

    public void setActiveNavigation(boolean activeNavigation) {
        stateMachine.setActiveNavigation(activeNavigation);
        lastFrame = stateMachine.step(System.currentTimeMillis());
        updateTickerState();
        invalidate();
    }

    public void setLowPowerMode(boolean lowPower) {
        this.lowPowerMode = lowPower;
        stateMachine.setLifecycleState(isAttachedToWindow(), windowVisible && isShown(), lowPower);
        updateTickerState();
        invalidate();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        windowVisible = getWindowVisibility() == VISIBLE;
        stateMachine.setLifecycleState(true, windowVisible && isShown(), lowPowerMode);
        updateTickerState();
    }

    @Override
    protected void onDetachedFromWindow() {
        stateMachine.setLifecycleState(false, false, lowPowerMode);
        stopTicker();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onVisibilityChanged(@NonNull View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        boolean visible = windowVisible && visibility == VISIBLE && isShown();
        stateMachine.setLifecycleState(isAttachedToWindow(), visible, lowPowerMode);
        updateTickerState();
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        windowVisible = visibility == VISIBLE;
        boolean visible = windowVisible && isShown();
        stateMachine.setLifecycleState(isAttachedToWindow(), visible, lowPowerMode);
        updateTickerState();
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }

    private void updateTickerState() {
        lastFrame = stateMachine.step(System.currentTimeMillis());
        if (lastFrame.activeLoopRunning && isAttachedToWindow() && windowVisible && isShown()) {
            startTicker();
        } else {
            stopTicker();
        }
    }

    private void startTicker() {
        if (frameTicker != null) {
            if (!frameTicker.isStarted()) {
                frameTicker.start();
            }
            return;
        }
        frameTicker = ValueAnimator.ofFloat(0f, 1f);
        frameTicker.setDuration(1000L);
        frameTicker.setRepeatCount(ValueAnimator.INFINITE);
        frameTicker.setInterpolator(new LinearInterpolator());
        frameTicker.addUpdateListener(anim -> {
            lastFrame = stateMachine.step(System.currentTimeMillis());
            if (lastFrame.pendingAccessibleCue != null) {
                announceForAccessibility(lastFrame.pendingAccessibleCue);
            }
            if (!lastFrame.activeLoopRunning) {
                stopTicker();
            }
            invalidate();
        });
        frameTicker.start();
    }

    private void stopTicker() {
        if (frameTicker != null) {
            frameTicker.cancel();
            frameTicker = null;
        }
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        if (rigModel == null || getWidth() <= 0 || getHeight() <= 0) {
            return;
        }
        MascotPose pose = lastFrame != null ? lastFrame.pose : MascotPose.neutral();
        drawRigToCanvas(canvas, pose, getWidth(), getHeight(), facingRight, bustCropMode);
    }

    public void drawRigToCanvas(
            @NonNull Canvas canvas,
            @NonNull MascotPose pose,
            float targetWidth,
            float targetHeight,
            boolean mirrorRight,
            boolean bustCrop) {
        if (rigModel == null) {
            return;
        }
        float vbW = rigModel.getViewBoxWidth();
        float vbH = rigModel.getViewBoxHeight();
        float zoom = bustCrop ? 1.12f : 0.92f;
        float scale = Math.min(targetWidth / vbW, targetHeight / vbH) * zoom;
        float tx = (targetWidth - vbW * scale) * 0.5f - rigModel.getViewBoxMinX() * scale;
        float ty = bustCrop
                ? (targetHeight * 0.06f) - rigModel.getViewBoxMinY() * scale
                : (targetHeight - vbH * scale) * 0.5f - rigModel.getViewBoxMinY() * scale;

        rootMatrix.reset();
        rootMatrix.setScale(scale, scale);
        rootMatrix.postTranslate(tx, ty);

        int rootSave = canvas.save();
        canvas.concat(rootMatrix);

        if (mirrorRight) {
            canvas.translate(1340f, 0f);
            canvas.scale(-1f, 1f);
        } else if (pose.wingMode == MascotPose.WingMode.FLIGHT) {
            canvas.translate(120f, 0f);
        }

        // Torso-centered pivot keeps flight pitch centered with zero beak clipping
        float bodyPivotX = 670f;
        float bodyPivotY = 740f;
        float sx = (float) (1.0 / Math.sqrt(Math.max(0.92f, pose.breathScaleY)));
        canvas.translate(0f, pose.bodyOffsetY);
        canvas.rotate(pose.bodyRotationDeg, bodyPivotX, bodyPivotY);
        canvas.scale(sx, pose.breathScaleY, bodyPivotX, bodyPivotY);

        // 1. Far wing ONLY visible in flight/celebrate/landing (never a chest flipper in IDLE!)
        if (pose.farWingVisible) {
            drawMorphWing(canvas, true, pose.wingMorphPhase);
        }

        // 2. Tail
        int sTail = canvas.save();
        canvas.rotate(pose.tailFanDeg, 892f, 860f);
        drawPart(canvas, "tail_feather_2");
        drawPart(canvas, "tail_feather_2_shaft");
        drawPart(canvas, "tail_feather_3");
        drawPart(canvas, "tail_feather_3_shaft");
        drawPart(canvas, "tail_feather_4");
        drawPart(canvas, "tail_feather_4_shaft");
        canvas.restoreToCount(sTail);

        // 3. Feet
        float tuckX = 18f * pose.feetTuck;
        float tuckY = -48f * pose.feetTuck;
        float tuckRot = 28f * pose.feetTuck;
        int sFootL = canvas.save();
        canvas.translate(tuckX, tuckY);
        canvas.rotate(tuckRot, 562f, 1082f);
        drawPart(canvas, "foot_back_left");
        drawPart(canvas, "foot_back_left_shade");
        canvas.restoreToCount(sFootL);

        int sFootR = canvas.save();
        canvas.translate(tuckX, tuckY);
        canvas.rotate(tuckRot, 768f, 1098f);
        drawPart(canvas, "foot_front_right");
        drawPart(canvas, "foot_front_right_shade");
        canvas.restoreToCount(sFootR);

        // 4. Torso & belly ruffs
        drawPart(canvas, "body");
        drawPart(canvas, "neck_reconstructed_base");
        drawPart(canvas, "belly_ruff_1");
        drawPart(canvas, "belly_ruff_2");
        drawPart(canvas, "belly_ruff_3");

        // 5. Head, throat, beak, casque, crisp rounded eyelids
        int sHead = canvas.save();
        canvas.translate(pose.headOffsetX, pose.headOffsetY);
        canvas.rotate(pose.headRotationDeg, 575f, 520f);
        drawPart(canvas, "head_neck");
        drawPart(canvas, "neck_light_field");
        drawPart(canvas, "throat");
        drawPart(canvas, "throat_side_plane");

        if (pose.jawOpenDeg > 2f) {
            drawPart(canvas, "mouth_cavity");
            drawPart(canvas, "mouth_tongue");
        }

        int sJaw = canvas.save();
        canvas.rotate(-pose.jawOpenDeg, 472f, 424f);
        drawPart(canvas, "bill_lower");
        canvas.restoreToCount(sJaw);

        drawPart(canvas, "bill_upper");
        drawPart(canvas, "bill_base_band");
        drawPart(canvas, "bill_rust_marking");
        drawPart(canvas, "casque");
        drawPart(canvas, "casque_side_shade");
        drawPart(canvas, "eye_tip");

        drawPart(canvas, "eye_white");
        Path eyeClip = compiledClips.get("clip_eye_white");
        int sEye = canvas.save();
        if (eyeClip != null) {
            canvas.clipPath(eyeClip);
        }
        switch (pose.eyeExpression) {
            case BLINK:
            case REST:
                drawPartUnclipped(canvas, "eye_lid_mask");
                strokePartUnclipped(canvas, "eye_closed_lash", 0xFF243448, 11f);
                break;
            case HAPPY_ARC:
                drawPartUnclipped(canvas, "eye_lid_mask");
                strokePartUnclipped(canvas, "eye_happy_arc", 0xFF243448, 11f);
                break;
            case CURIOUS:
                int sCurP = canvas.save();
                canvas.translate(pose.pupilOffsetX, pose.pupilOffsetY);
                drawPart(canvas, "pupil");
                drawPart(canvas, "catchlight");
                canvas.restoreToCount(sCurP);
                drawPartUnclipped(canvas, "eye_curious_lid");
                break;
            case OPEN:
            default:
                int sP = canvas.save();
                canvas.translate(pose.pupilOffsetX, pose.pupilOffsetY);
                drawPart(canvas, "pupil");
                drawPart(canvas, "catchlight");
                canvas.restoreToCount(sP);
                break;
        }
        canvas.restoreToCount(sEye);

        if (pose.browAlpha > 0.05f && pose.headRotationDeg >= 8f) {
            strokePartUnclipped(canvas, "brow_curious", 0xFFB87E2A, 9f);
        }
        canvas.restoreToCount(sHead);

        // 6. Near wing: exact v27 folded wing in FOLDED, or morphing feathered tiers in FLIGHT / WAVE
        if (pose.wingMode == MascotPose.WingMode.FOLDED) {
            int sWing = canvas.save();
            canvas.rotate(pose.foldedWingDeg, 748f, 705f);
            drawPart(canvas, "wing_folded");
            drawPart(canvas, "wing_secondary_field");
            drawPart(canvas, "wing_shoulder_field");
            canvas.restoreToCount(sWing);
        } else {
            drawMorphWing(canvas, false,
                    pose.wingMode == MascotPose.WingMode.WAVE ? Math.max(0f, pose.wingMorphPhase) : pose.wingMorphPhase,
                    pose.wingMode);
        }

        canvas.restoreToCount(rootSave);
    }

    private void drawMorphWing(Canvas canvas, boolean farWing, float phase) {
        drawMorphWing(canvas, farWing, phase, MascotPose.WingMode.FLIGHT);
    }

    private void drawMorphWing(Canvas canvas, boolean farWing, float phase, MascotPose.WingMode mode) {
        Map<String, MascotRigModel.WingTierKeyframe> map = rigModel.getMorphWings();
        MascotRigModel.WingTierKeyframe a;
        MascotRigModel.WingTierKeyframe b;
        float t;
        if (mode == MascotPose.WingMode.WAVE && !farWing) {
            a = map.get("wave_a");
            b = map.get("wave_b");
            t = Math.max(0f, Math.min(1f, phase));
        } else if (phase <= 0f) {
            a = map.get(farWing ? "far_up" : "near_up");
            b = map.get(farWing ? "far_mid" : "near_mid");
            t = Math.max(0f, Math.min(1f, phase + 1f));
        } else {
            a = map.get(farWing ? "far_mid" : "near_mid");
            b = map.get(farWing ? "far_down" : "near_down");
            t = Math.max(0f, Math.min(1f, phase));
        }
        if (a == null || b == null) {
            return;
        }
        Path pPrim = farWing ? morphFarPrimary : morphNearPrimary;
        Path pSec = farWing ? morphFarSecondary : morphNearSecondary;
        Path pCov = farWing ? morphFarCover : morphNearCover;

        buildInterpolatedCubicPath(a.primaryFlat, b.primaryFlat, t, pPrim);
        buildInterpolatedCubicPath(a.secondaryFlat, b.secondaryFlat, t, pSec);
        buildInterpolatedCubicPath(a.coverFlat, b.coverFlat, t, pCov);

        fillPaint.setAlpha(255);
        fillPaint.setColor(farWing ? COLOR_FAR_PRIMARY : COLOR_NEAR_PRIMARY);
        canvas.drawPath(pPrim, fillPaint);
        fillPaint.setColor(farWing ? COLOR_FAR_SECONDARY : COLOR_NEAR_SECONDARY);
        canvas.drawPath(pSec, fillPaint);
        fillPaint.setColor(farWing ? COLOR_FAR_COVER : COLOR_NEAR_COVER);
        canvas.drawPath(pCov, fillPaint);
    }

    private void buildInterpolatedCubicPath(float[] a, float[] b, float t, Path out) {
        for (int i = 0; i < tempPts.length; i++) {
            tempPts[i] = a[i] + (b[i] - a[i]) * t;
        }
        out.rewind();
        out.moveTo(tempPts[0], tempPts[1]);
        for (int seg = 0; seg < 6; seg++) {
            int idx = (1 + seg * 3) * 2;
            out.cubicTo(
                    tempPts[idx], tempPts[idx + 1],
                    tempPts[idx + 2], tempPts[idx + 3],
                    tempPts[idx + 4], tempPts[idx + 5]);
        }
        out.close();
    }

    private void drawPart(Canvas canvas, String id) {
        Path p = compiledPaths.get(id);
        Integer color = pathColors.get(id);
        if (p == null || color == null) {
            return;
        }
        String clipId = pathClips.get(id);
        Path clip = clipId != null ? compiledClips.get(clipId) : null;
        if (clip != null) {
            int s = canvas.save();
            canvas.clipPath(clip);
            fillPaint.setColor(color);
            fillPaint.setAlpha(255);
            canvas.drawPath(p, fillPaint);
            canvas.restoreToCount(s);
        } else {
            fillPaint.setColor(color);
            fillPaint.setAlpha(255);
            canvas.drawPath(p, fillPaint);
        }
    }

    private void drawPartUnclipped(Canvas canvas, String id) {
        Path p = compiledPaths.get(id);
        Integer color = pathColors.get(id);
        if (p == null || color == null) {
            return;
        }
        fillPaint.setColor(color);
        fillPaint.setAlpha(255);
        canvas.drawPath(p, fillPaint);
    }

    private void strokePartUnclipped(Canvas canvas, String id, int color, float strokeWidth) {
        Path p = compiledPaths.get(id);
        if (p == null) {
            return;
        }
        linePaint.setColor(color);
        linePaint.setStrokeWidth(strokeWidth);
        canvas.drawPath(p, linePaint);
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
