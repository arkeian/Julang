package com.example.julang.rework.mascot;

/**
 * Immutable articulated joint & wing-morph state for the reworked Julang hornbill rig.
 * Keeps IDLE 1:1 with master julang-color-v27.svg (farWingVisible=false, FOLDED wing),
 * while FLIGHT and WAVE morph smoothly between matched-topology cubic Bezier feather keyframes.
 */
public final class MascotPose {

    public enum WingMode {
        FOLDED,
        WAVE,
        FLIGHT
    }

    public enum EyeExpression {
        OPEN,
        BLINK,
        HAPPY_ARC,
        CURIOUS,
        REST
    }

    public enum PropMode {
        NONE,
        BINOCULARS,
        PAPER_MAP,
        TEARDROPS
    }

    public final WingMode wingMode;
    /** For FLIGHT: -1.0 (upstroke) .. 0.0 (mid) .. +1.0 (downstroke). For WAVE: 0.0 .. 1.0. */
    public final float wingMorphPhase;
    public final boolean farWingVisible;
    public final float foldedWingDeg;
    public final float bodyOffsetY;
    public final float bodyRotationDeg;
    public final float breathScaleY;
    public final float headOffsetX;
    public final float headOffsetY;
    public final float headRotationDeg;
    public final float jawOpenDeg;
    public final EyeExpression eyeExpression;
    public final float pupilOffsetX;
    public final float pupilOffsetY;
    public final float tailFanDeg;
    public final float feetTuck;
    public final float browAlpha;
    public final PropMode propMode;
    public final float propPhase;
    public final float eyeScale;

    public MascotPose(
            WingMode wingMode,
            float wingMorphPhase,
            boolean farWingVisible,
            float foldedWingDeg,
            float bodyOffsetY,
            float bodyRotationDeg,
            float breathScaleY,
            float headOffsetX,
            float headOffsetY,
            float headRotationDeg,
            float jawOpenDeg,
            EyeExpression eyeExpression,
            float pupilOffsetX,
            float pupilOffsetY,
            float tailFanDeg,
            float feetTuck,
            float browAlpha) {
        this(wingMode, wingMorphPhase, farWingVisible, foldedWingDeg, bodyOffsetY, bodyRotationDeg,
                breathScaleY, headOffsetX, headOffsetY, headRotationDeg, jawOpenDeg, eyeExpression,
                pupilOffsetX, pupilOffsetY, tailFanDeg, feetTuck, browAlpha,
                PropMode.NONE, 0f, 1.0f);
    }

    public MascotPose(
            WingMode wingMode,
            float wingMorphPhase,
            boolean farWingVisible,
            float foldedWingDeg,
            float bodyOffsetY,
            float bodyRotationDeg,
            float breathScaleY,
            float headOffsetX,
            float headOffsetY,
            float headRotationDeg,
            float jawOpenDeg,
            EyeExpression eyeExpression,
            float pupilOffsetX,
            float pupilOffsetY,
            float tailFanDeg,
            float feetTuck,
            float browAlpha,
            PropMode propMode,
            float propPhase,
            float eyeScale) {
        this.wingMode = wingMode == null ? WingMode.FOLDED : wingMode;
        this.wingMorphPhase = clamp(wingMorphPhase, -1f, 1f);
        this.farWingVisible = farWingVisible;
        this.foldedWingDeg = clamp(foldedWingDeg, -14f, 10f);
        this.bodyOffsetY = bodyOffsetY;
        this.bodyRotationDeg = clamp(bodyRotationDeg, -26f, 12f);
        this.breathScaleY = Math.max(0.92f, Math.min(1.08f, breathScaleY));
        this.headOffsetX = headOffsetX;
        this.headOffsetY = headOffsetY;
        this.headRotationDeg = clamp(headRotationDeg, -18f, 18f);
        this.jawOpenDeg = clamp(jawOpenDeg, 0f, 24f);
        this.eyeExpression = eyeExpression == null ? EyeExpression.OPEN : eyeExpression;
        this.pupilOffsetX = clamp(pupilOffsetX, -14f, 14f);
        this.pupilOffsetY = clamp(pupilOffsetY, -12f, 12f);
        this.tailFanDeg = clamp(tailFanDeg, -16f, 16f);
        this.feetTuck = clamp(feetTuck, 0f, 1f);
        this.browAlpha = clamp(browAlpha, 0f, 1f);
        this.propMode = propMode == null ? PropMode.NONE : propMode;
        this.propPhase = clamp(propPhase, -1f, 1f);
        this.eyeScale = Math.max(0.85f, Math.min(1.25f, eyeScale));
    }

    public static MascotPose neutral() {
        return new MascotPose(
                WingMode.FOLDED, 0f, false, 0f,
                0f, 0f, 1.0f,
                0f, 0f, 0f,
                0f, EyeExpression.OPEN, 0f, 0f,
                0f, 0f, 0f);
    }

    public static MascotPose blend(MascotPose from, MascotPose to, float rawAlpha) {
        float t = smoothstep(clamp(rawAlpha, 0f, 1f));
        WingMode targetMode = t >= 0.5f ? to.wingMode : from.wingMode;
        float fromMorph = from.wingMode == targetMode ? from.wingMorphPhase : 0f;
        float toMorph = to.wingMode == targetMode ? to.wingMorphPhase : 0f;
        EyeExpression eye = t >= 0.5f ? to.eyeExpression : from.eyeExpression;
        return new MascotPose(
                targetMode,
                lerp(fromMorph, toMorph, t),
                t >= 0.35f ? to.farWingVisible : from.farWingVisible,
                lerp(from.foldedWingDeg, to.foldedWingDeg, t),
                lerp(from.bodyOffsetY, to.bodyOffsetY, t),
                lerp(from.bodyRotationDeg, to.bodyRotationDeg, t),
                lerp(from.breathScaleY, to.breathScaleY, t),
                lerp(from.headOffsetX, to.headOffsetX, t),
                lerp(from.headOffsetY, to.headOffsetY, t),
                lerp(from.headRotationDeg, to.headRotationDeg, t),
                lerp(from.jawOpenDeg, to.jawOpenDeg, t),
                eye,
                lerp(from.pupilOffsetX, to.pupilOffsetX, t),
                lerp(from.pupilOffsetY, to.pupilOffsetY, t),
                lerp(from.tailFanDeg, to.tailFanDeg, t),
                lerp(from.feetTuck, to.feetTuck, t),
                lerp(from.browAlpha, to.browAlpha, t),
                t >= 0.35f ? to.propMode : from.propMode,
                lerp(from.propPhase, to.propPhase, t),
                lerp(from.eyeScale, to.eyeScale, t));
    }

    private static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }

    private static float smoothstep(float x) {
        return x * x * (3f - 2f * x);
    }

    private static float clamp(float v, float min, float max) {
        return Math.max(min, Math.min(max, v));
    }
}
