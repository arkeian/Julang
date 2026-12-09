package com.example.julang.rework.mascot;

import com.example.julang.rework.mascot.MascotPose.EyeExpression;
import com.example.julang.rework.mascot.MascotPose.WingMode;

/**
 * Pure-Java procedural kinematic evaluator producing natural breathing, non-repetitive blinks,
 * morphing feathered flight wingbeats, friendly waves, and accessible static reduced-motion poses.
 */
public final class MascotPoseEvaluator {

    private MascotPoseEvaluator() {
    }

    public static MascotPose evaluate(MascotAnimationState state, long elapsedMs, boolean reducedMotion) {
        if (reducedMotion) {
            return staticPoseFor(state);
        }
        long dur = Math.max(200L, state.defaultDurationMs());
        float u = state.isLooping()
                ? ((elapsedMs % dur) / (float) dur)
                : Math.min(1.0f, Math.max(0.0f, elapsedMs / (float) dur));
        float tau = (float) (2.0 * Math.PI * u);

        switch (state) {
            case BLINK:
                return new MascotPose(
                        WingMode.FOLDED, 0f, false, -1f,
                        2f, 0f, 0.992f,
                        0f, 2f, 1.2f,
                        0f, EyeExpression.BLINK, 0f, 0f,
                        0.5f, 0f, 0f);

            case FLY:
                float morph = (float) (-Math.cos(tau)); // smooth -1 upstroke -> +1 downstroke
                float lift = (float) Math.cos(tau);
                float lag = (float) Math.sin(tau - 0.7);
                boolean midBlink = (elapsedMs % 4200L) > 3980L;
                return new MascotPose(
                        WingMode.FLIGHT, morph, true, 0f,
                        -4f + 16f * lift,
                        -16.5f + 2.0f * lag,
                        1.0f - 0.018f * lift,
                        -7f, 2f + 3f * lift, 5.0f + 1.5f * lag,
                        2.0f + Math.max(0f, 2.5f * (float) Math.sin(tau)),
                        midBlink ? EyeExpression.BLINK : EyeExpression.OPEN,
                        -8f, -2f,
                        8.5f * lag, 1.0f, 0f);

            case WAVE:
                float waveEnv = envelope(u, 0.14f, 0.84f);
                float waveOsc = 0.5f + 0.5f * (float) Math.sin(tau * 2.0);
                return new MascotPose(
                        WingMode.WAVE, waveEnv * (0.35f + 0.65f * waveOsc), false, 0f,
                        -4f * waveEnv, -2f * waveEnv, 1.0f + 0.012f * waveEnv,
                        -4f * waveEnv, -2f * waveEnv, -4f * waveEnv + 2f * (float) Math.sin(tau) * waveEnv,
                        5f * waveEnv,
                        u > 0.25f && u < 0.72f ? EyeExpression.HAPPY_ARC : EyeExpression.OPEN,
                        -5f, 0f,
                        5f * (float) Math.sin(tau - 0.4) * waveEnv, 0f, 0f);

            case WELCOME:
                float wEnv = envelope(u, 0.16f, 0.82f);
                return new MascotPose(
                        WingMode.WAVE, 0.72f * wEnv, false, 0f,
                        -10f * wEnv, -3f * wEnv, 1.0f + 0.02f * wEnv,
                        -6f * wEnv, -4f * wEnv, -5f * wEnv,
                        13f * wEnv,
                        wEnv > 0.35f ? EyeExpression.HAPPY_ARC : EyeExpression.OPEN,
                        -4f, -2f,
                        7f * wEnv, 0f, 0f);

            case CELEBRATE:
                // Anticipation crouch (u < 0.18) -> soaring joyful wings + happy eye arc -> settle
                if (u < 0.18f) {
                    float a = u / 0.18f;
                    return new MascotPose(
                            WingMode.FOLDED, 0f, false, 6f * a,
                            14f * a, 4f * a, 1.0f - 0.04f * a,
                            0f, 6f * a, 5f * a,
                            0f, EyeExpression.OPEN, 0f, 0f,
                            -5f * a, 0f, 0f);
                }
                float leap = (float) Math.sin(Math.PI * ((u - 0.18f) / 0.82f));
                return new MascotPose(
                        WingMode.FLIGHT, -0.88f * leap, leap > 0.2f, 0f,
                        -26f * leap, -6f * leap, 1.0f + 0.04f * leap,
                        -8f * leap, -10f * leap, -10f * leap,
                        20f * leap,
                        leap > 0.25f ? EyeExpression.HAPPY_ARC : EyeExpression.OPEN,
                        -4f, -4f,
                        13f * leap, 0.25f * leap, 0f);

            case LAND:
                float impact = (float) Math.sin(Math.PI * Math.min(1f, u * 1.25f));
                return new MascotPose(
                        WingMode.FLIGHT, -0.25f * (1f - u), u < 0.78f, 0f,
                        20f * impact, 5f * impact, 1.0f - 0.035f * impact,
                        -6f * impact, 4f * impact, 3f * impact,
                        7f * impact, EyeExpression.OPEN, -4f, 4f * impact,
                        -12f * impact, 0.15f * (1f - u), 0f);

            case SPEAK:
                float syllable = (float) Math.abs(Math.sin(tau * 3.0));
                float arm = 0.22f + 0.35f * (float) Math.abs(Math.sin(tau));
                return new MascotPose(
                        WingMode.WAVE, arm, false, 0f,
                        -4f * syllable, -2f, 1.01f,
                        -8f, -2f, -4f + 1.5f * (float) Math.sin(tau),
                        4f + 15f * syllable, EyeExpression.OPEN, -6f, 0f,
                        4f * (float) Math.sin(tau), 0f, 0f);

            case THINK:
            case CURIOUS:
                float tilt = 0.75f + 0.25f * (float) Math.sin(tau);
                return new MascotPose(
                        WingMode.FOLDED, 0f, false, -5f * tilt,
                        0f, 3f * tilt, 1.0f,
                        8f * tilt, -4f * tilt, 10f * tilt,
                        0f, EyeExpression.CURIOUS, 11f * tilt, -10f * tilt,
                        -3f * tilt, 0f, 0.9f * tilt);

            case REASSURE:
            case ERROR:
                float eEnv = envelope(u, 0.15f, 0.80f);
                return new MascotPose(
                        WingMode.FOLDED, 0f, false, 4f * eEnv,
                        6f * eEnv, 5f * eEnv, 1.0f - 0.02f * eEnv,
                        8f * eEnv, 6f * eEnv, 12f * eEnv,
                        4f * eEnv, EyeExpression.CURIOUS, 6f * eEnv, 6f * eEnv,
                        -9f * eEnv, 0f, 0.8f * eEnv);

            case AMAZED:
                float amazeEnv = envelope(u, 0.14f, 0.84f);
                float amazeHop = (float) Math.sin(Math.PI * Math.min(1f, u * 1.3f));
                return new MascotPose(
                        WingMode.WAVE, 0.65f * amazeEnv, false, 0f,
                        -18f * amazeHop, -4f * amazeEnv, 1.0f + 0.03f * amazeHop,
                        -6f * amazeEnv, -8f * amazeEnv, -8f * amazeEnv,
                        14f * amazeEnv, EyeExpression.OPEN, -2f, -3f,
                        10f * amazeEnv, 0.12f * amazeHop, 0f,
                        MascotPose.PropMode.NONE, 0f, 1.0f + 0.22f * amazeEnv);

            case SCOUTING_BINOCULARS:
                float scan = (float) Math.sin(tau);
                float bob = (float) Math.sin(tau * 2.0);
                return new MascotPose(
                        WingMode.FOLDED, 0f, false, -6f,
                        -3f + 2.5f * bob, -3f + 2f * scan, 1.0f + 0.01f * bob,
                        -8f + 4f * scan, -3f, -4f + 5f * scan,
                        0f, EyeExpression.OPEN, -6f + 4f * scan, -1f,
                        4f * scan, 0f, 0f,
                        MascotPose.PropMode.BINOCULARS, scan, 1.0f);

            case PLAYFUL_AFK:
                float sway = (float) Math.sin(tau);
                float flutter = (float) Math.abs(Math.sin(tau * 2.0));
                boolean playfulBlink = u > 0.78f && u < 0.85f;
                return new MascotPose(
                        WingMode.WAVE, 0.22f + 0.36f * flutter, false, 0f,
                        -4f * flutter, 3.5f * sway, 1.0f + 0.015f * flutter,
                        4f * sway, -3f * flutter, 9f * sway,
                        3f * flutter, playfulBlink ? EyeExpression.BLINK : EyeExpression.CURIOUS,
                        7f * sway, -4f * flutter,
                        7f * sway, 0f, 0.35f,
                        MascotPose.PropMode.NONE, 0f, 1.0f);

            case LOST_MAP:
                float searchSway = (float) Math.sin(tau);
                float mapTilt = (float) Math.sin(tau * 0.5);
                return new MascotPose(
                        WingMode.FOLDED, 0f, false, -4f,
                        3f + 2f * searchSway, 3f * mapTilt, 0.995f,
                        6f, 3f, 12f + 3f * searchSway,
                        2f, EyeExpression.CURIOUS, 6f * searchSway, 7f,
                        -4f + 2f * searchSway, 0f, 0.95f,
                        MascotPose.PropMode.PAPER_MAP, searchSway, 1.0f);

            case CRYING:
                float sob = (float) Math.abs(Math.sin(tau * 2.0));
                return new MascotPose(
                        WingMode.FOLDED, 0f, false, 7f,
                        10f + 4f * sob, 5f, 0.97f + 0.015f * sob,
                        5f, 10f + 3f * sob, 13f + 2f * sob,
                        5f + 4f * sob, EyeExpression.CURIOUS, -2f, 8f,
                        -10f, 0f, 0.95f,
                        MascotPose.PropMode.TEARDROPS, u, 1.0f);

            case REST:
            case OFFLINE:
                float restBreath = (float) Math.sin(tau);
                return new MascotPose(
                        WingMode.FOLDED, 0f, false, 2f,
                        12f + 2f * restBreath, 2f, 0.985f + 0.01f * restBreath,
                        6f, 14f + 1.5f * restBreath, 9f,
                        0f, EyeExpression.REST, 0f, 6f,
                        -5f, 0f, 0f);

            case IDLE:
            default:
                float breath = (float) Math.sin(tau);
                float lookWave = (float) Math.sin(tau * 0.5);
                boolean idleBlink = u > 0.87f && u < 0.94f;
                return new MascotPose(
                        WingMode.FOLDED, 0f, false, -2.2f * breath,
                        2.0f * breath, 0.5f * lookWave, 1.0f + 0.012f * breath,
                        1.5f * lookWave, 2.0f * breath, 1.8f * lookWave,
                        0f, idleBlink ? EyeExpression.BLINK : EyeExpression.OPEN,
                        3.0f * lookWave, 0f,
                        1.8f * (float) Math.sin(tau - 0.6), 0f, 0f);
        }
    }

    public static MascotPose staticPoseFor(MascotAnimationState state) {
        if (state == null) {
            return MascotPose.neutral();
        }
        switch (state) {
            case FLY:
                return new MascotPose(
                        WingMode.FLIGHT, -0.35f, true, 0f,
                        -6f, -15f, 1.0f, -7f, 2f, 5f,
                        2f, EyeExpression.OPEN, -8f, -2f,
                        6f, 1.0f, 0f);
            case WAVE:
            case WELCOME:
                return new MascotPose(
                        WingMode.WAVE, 0.78f, false, 0f,
                        -4f, -2f, 1.0f, -4f, -2f, -4f,
                        8f, EyeExpression.HAPPY_ARC, -4f, 0f,
                        4f, 0f, 0f);
            case CELEBRATE:
                return new MascotPose(
                        WingMode.FLIGHT, -0.82f, true, 0f,
                        -16f, -5f, 1.02f, -6f, -6f, -8f,
                        16f, EyeExpression.HAPPY_ARC, -4f, -2f,
                        10f, 0.15f, 0f);
            case THINK:
            case CURIOUS:
                return new MascotPose(
                        WingMode.FOLDED, 0f, false, -4f,
                        0f, 2f, 1.0f, 8f, -4f, 9f,
                        0f, EyeExpression.CURIOUS, 10f, -8f,
                        -2f, 0f, 0.85f);
            case ERROR:
            case REASSURE:
                return new MascotPose(
                        WingMode.FOLDED, 0f, false, 3f,
                        5f, 4f, 0.99f, 6f, 4f, 10f,
                        4f, EyeExpression.CURIOUS, 6f, 4f,
                        -7f, 0f, 0.75f);
            case AMAZED:
                return new MascotPose(
                        WingMode.WAVE, 0.6f, false, 0f,
                        -10f, -3f, 1.02f, -5f, -5f, -6f,
                        12f, EyeExpression.OPEN, -2f, -2f,
                        8f, 0f, 0f, MascotPose.PropMode.NONE, 0f, 1.2f);
            case SCOUTING_BINOCULARS:
                return new MascotPose(
                        WingMode.FOLDED, 0f, false, -6f,
                        -2f, -2f, 1.0f, -6f, -2f, -2f,
                        0f, EyeExpression.OPEN, -4f, 0f,
                        2f, 0f, 0f, MascotPose.PropMode.BINOCULARS, 0f, 1.0f);
            case PLAYFUL_AFK:
                return new MascotPose(
                        WingMode.WAVE, 0.35f, false, 0f,
                        -2f, 2f, 1.0f, 3f, -2f, 7f,
                        2f, EyeExpression.CURIOUS, 5f, -3f,
                        5f, 0f, 0.3f, MascotPose.PropMode.NONE, 0f, 1.0f);
            case LOST_MAP:
                return new MascotPose(
                        WingMode.FOLDED, 0f, false, -4f,
                        3f, 2f, 1.0f, 6f, 3f, 12f,
                        2f, EyeExpression.CURIOUS, 4f, 7f,
                        -4f, 0f, 0.95f, MascotPose.PropMode.PAPER_MAP, 0f, 1.0f);
            case CRYING:
                return new MascotPose(
                        WingMode.FOLDED, 0f, false, 7f,
                        10f, 5f, 0.98f, 5f, 10f, 13f,
                        6f, EyeExpression.CURIOUS, -2f, 8f,
                        -10f, 0f, 0.95f, MascotPose.PropMode.TEARDROPS, 0.45f, 1.0f);
            case REST:
            case OFFLINE:
                return new MascotPose(
                        WingMode.FOLDED, 0f, false, 2f,
                        10f, 2f, 0.99f, 5f, 12f, 8f,
                        0f, EyeExpression.REST, 0f, 5f,
                        -4f, 0f, 0f);
            case SPEAK:
                return new MascotPose(
                        WingMode.WAVE, 0.25f, false, 0f,
                        0f, -1f, 1.0f, -6f, -1f, -4f,
                        14f, EyeExpression.OPEN, -4f, 0f,
                        2f, 0f, 0f);
            case BLINK:
                return new MascotPose(
                        WingMode.FOLDED, 0f, false, 0f,
                        0f, 0f, 1.0f, 0f, 0f, 0f,
                        0f, EyeExpression.BLINK, 0f, 0f,
                        0f, 0f, 0f);
            case LAND:
            case IDLE:
            default:
                return MascotPose.neutral();
        }
    }

    private static float envelope(float u, float fadeInEnd, float fadeOutStart) {
        if (u <= fadeInEnd) {
            float x = u / fadeInEnd;
            return x * x * (3f - 2f * x);
        }
        if (u >= fadeOutStart) {
            float x = Math.max(0f, (1f - u) / Math.max(0.01f, 1f - fadeOutStart));
            return x * x * (3f - 2f * x);
        }
        return 1f;
    }
}
