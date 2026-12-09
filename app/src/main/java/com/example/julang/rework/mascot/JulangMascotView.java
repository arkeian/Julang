package com.example.julang.rework.mascot;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.AssetManager;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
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
    private final Path propPath = new Path();
    private final Path propPath2 = new Path();
    private final RectF propRect = new RectF();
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

    public void triggerExpressiveState(@NonNull MascotAnimationState state) {
        long now = System.currentTimeMillis();
        stateMachine.triggerExpressiveState(state, now);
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
        float zoom = bustCrop ? 1.32f : 0.92f;
        float scale = Math.min(targetWidth / vbW, targetHeight / vbH) * zoom;
        float bustOffsetX = bustCrop ? (mirrorRight ? -targetWidth * 0.08f : targetWidth * 0.08f) : 0f;
        float tx = (targetWidth - vbW * scale) * 0.5f - rigModel.getViewBoxMinX() * scale + bustOffsetX;
        float ty = bustCrop
                ? (targetHeight * 0.14f) - rigModel.getViewBoxMinY() * scale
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

        int sEyeZoom = canvas.save();
        if (Math.abs(pose.eyeScale - 1.0f) > 0.01f) {
            canvas.scale(pose.eyeScale, pose.eyeScale, 580f, 353f);
        }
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
                if (pose.eyeScale > 1.08f) {
                    fillPaint.setColor(0xFFFFFFFF);
                    fillPaint.setAlpha(220);
                    canvas.drawCircle(595f, 378f, 9f, fillPaint);
                }
                canvas.restoreToCount(sP);
                break;
        }
        canvas.restoreToCount(sEye);
        canvas.restoreToCount(sEyeZoom);

        if (pose.propMode == MascotPose.PropMode.TEARDROPS) {
            drawCryingTeardrops(canvas, pose.propPhase);
        } else if (pose.propMode == MascotPose.PropMode.BINOCULARS) {
            drawBinocularsProp(canvas, pose.propPhase);
        }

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

        if (pose.propMode == MascotPose.PropMode.PAPER_MAP) {
            drawPaperMapProp(canvas, pose.propPhase);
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

    private void drawBinocularsProp(Canvas canvas, float scanPhase) {
        int save = canvas.save();
        canvas.rotate(scanPhase * 4.5f, 545f, 360f);
        // Dark slate body extending forward from eye area
        fillPaint.setColor(0xFF233242);
        fillPaint.setAlpha(255);
        propRect.set(418f, 326f, 565f, 392f);
        canvas.drawRoundRect(propRect, 24f, 24f, fillPaint);

        // Highlight bridge & upper barrel ridge
        fillPaint.setColor(0xFF3E5873);
        propRect.set(428f, 332f, 550f, 358f);
        canvas.drawRoundRect(propRect, 14f, 14f, fillPaint);

        // Gold lens collar
        fillPaint.setColor(0xFFE5A93C);
        propRect.set(404f, 322f, 444f, 396f);
        canvas.drawRoundRect(propRect, 18f, 18f, fillPaint);

        // Luminous sky-teal objective lens
        fillPaint.setColor(0xFF6DD4EC);
        canvas.drawCircle(420f, 359f, 22f, fillPaint);
        fillPaint.setColor(0xFFFFFFFF);
        fillPaint.setAlpha(185);
        canvas.drawCircle(414f, 350f, 7f, fillPaint);
        canvas.restoreToCount(save);
    }

    private void drawPaperMapProp(Canvas canvas, float tiltPhase) {
        int save = canvas.save();
        canvas.rotate(-12f + 4f * tiltPhase, 420f, 640f);
        // Folded parchment three-panel silhouette
        propPath.reset();
        propPath.moveTo(310f, 578f);
        propPath.lineTo(395f, 558f);
        propPath.lineTo(468f, 586f);
        propPath.lineTo(548f, 566f);
        propPath.lineTo(532f, 718f);
        propPath.lineTo(454f, 738f);
        propPath.lineTo(382f, 708f);
        propPath.lineTo(298f, 728f);
        propPath.close();

        fillPaint.setColor(0xFFFAF4E2);
        fillPaint.setAlpha(255);
        canvas.drawPath(propPath, fillPaint);

        linePaint.setColor(0xFFD6CBB0);
        linePaint.setStrokeWidth(7f);
        canvas.drawPath(propPath, linePaint);
        canvas.drawLine(395f, 558f, 382f, 708f, linePaint);
        canvas.drawLine(468f, 586f, 454f, 738f, linePaint);

        // Emerald trail & crimson destination X
        propPath2.reset();
        propPath2.moveTo(334f, 672f);
        propPath2.quadTo(396f, 622f, 434f, 658f);
        propPath2.quadTo(476f, 686f, 502f, 626f);
        linePaint.setColor(0xFF009353);
        linePaint.setStrokeWidth(9f);
        canvas.drawPath(propPath2, linePaint);

        linePaint.setColor(0xFFC02A34);
        linePaint.setStrokeWidth(9f);
        canvas.drawLine(490f, 612f, 514f, 636f, linePaint);
        canvas.drawLine(514f, 612f, 490f, 636f, linePaint);
        canvas.restoreToCount(save);
    }

    private void drawCryingTeardrops(Canvas canvas, float cycle) {
        float drop1 = (cycle % 1.0f);
        float drop2 = ((cycle + 0.45f) % 1.0f);

        // Pooled tear rim on lower lid
        fillPaint.setColor(0xFF67C3F3);
        fillPaint.setAlpha(220);
        propRect.set(538f, 404f, 622f, 432f);
        canvas.drawRoundRect(propRect, 14f, 14f, fillPaint);

        // Falling teardrop 1
        drawSingleDrop(canvas, 554f, 430f + drop1 * 125f, 1f - drop1 * 0.45f);
        // Falling teardrop 2
        drawSingleDrop(canvas, 608f, 426f + drop2 * 115f, 1f - drop2 * 0.45f);
    }

    private void drawSingleDrop(Canvas canvas, float cx, float topY, float alphaFrac) {
        propPath.reset();
        propPath.moveTo(cx, topY - 14f);
        propPath.quadTo(cx + 16f, topY + 8f, cx, topY + 22f);
        propPath.quadTo(cx - 16f, topY + 8f, cx, topY - 14f);
        propPath.close();

        fillPaint.setColor(0xFF56B7F0);
        fillPaint.setAlpha(Math.max(40, Math.round(235f * alphaFrac)));
        canvas.drawPath(propPath, fillPaint);

        fillPaint.setColor(0xFFFFFFFF);
        fillPaint.setAlpha(Math.max(30, Math.round(180f * alphaFrac)));
        canvas.drawCircle(cx - 3f, topY + 6f, 4f, fillPaint);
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
