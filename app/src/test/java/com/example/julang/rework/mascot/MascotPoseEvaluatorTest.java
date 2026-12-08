package com.example.julang.rework.mascot;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

public class MascotPoseEvaluatorTest {

    @Test
    public void idlePreservesOriginalV27SilhouetteAndFlightMorphsFluidly() {
        MascotPose idle = MascotPoseEvaluator.evaluate(MascotAnimationState.IDLE, 0L, false);
        assertEquals(MascotPose.WingMode.FOLDED, idle.wingMode);
        assertFalse("IDLE must never show a left-belly far wing flipper", idle.farWingVisible);
        assertEquals(0f, idle.feetTuck, 0.001f);

        MascotPose flyUp = MascotPoseEvaluator.evaluate(MascotAnimationState.FLY, 0L, false);
        MascotPose flyDown = MascotPoseEvaluator.evaluate(MascotAnimationState.FLY, 450L, false);
        assertEquals(MascotPose.WingMode.FLIGHT, flyUp.wingMode);
        assertTrue(flyUp.farWingVisible);
        assertEquals(1.0f, flyUp.feetTuck, 0.001f);
        assertTrue(flyUp.bodyRotationDeg < -10f);
        assertTrue("Flight wing morph must sweep from upstroke (<0) to downstroke (>0)",
                flyUp.wingMorphPhase < -0.5f && flyDown.wingMorphPhase > 0.5f);
    }

    @Test
    public void waveSpeakBlinkRestAndReducedMotionExpressDistinctArticulation() {
        MascotPose wave = MascotPoseEvaluator.evaluate(MascotAnimationState.WAVE, 450L, false);
        assertEquals(MascotPose.WingMode.WAVE, wave.wingMode);
        assertFalse(wave.farWingVisible);
        assertTrue(wave.wingMorphPhase > 0.2f);

        MascotPose speak = MascotPoseEvaluator.evaluate(MascotAnimationState.SPEAK, 180L, false);
        assertTrue("SPEAK must open lower beak", speak.jawOpenDeg > 4f);

        MascotPose blink = MascotPoseEvaluator.evaluate(MascotAnimationState.BLINK, 120L, false);
        assertEquals(MascotPose.EyeExpression.BLINK, blink.eyeExpression);

        MascotPose rest = MascotPoseEvaluator.evaluate(MascotAnimationState.REST, 0L, false);
        assertEquals(MascotPose.EyeExpression.REST, rest.eyeExpression);

        MascotPose staticFly1 = MascotPoseEvaluator.evaluate(MascotAnimationState.FLY, 0L, true);
        MascotPose staticFly2 = MascotPoseEvaluator.evaluate(MascotAnimationState.FLY, 450L, true);
        assertEquals(staticFly1.wingMorphPhase, staticFly2.wingMorphPhase, 0.0001f);
        assertNotEquals(MascotAnimationState.IDLE, MascotAnimationState.FLY);
    }

    @Test
    public void evaluatesOneThousandPosesWellWithinFrameBudget() {
        long startNs = System.nanoTime();
        float sink = 0f;
        MascotAnimationState[] states = MascotAnimationState.values();
        for (int i = 0; i < 1000; i++) {
            MascotPose p = MascotPoseEvaluator.evaluate(states[i % states.length], i * 16L, false);
            sink += p.wingMorphPhase + p.bodyOffsetY;
        }
        long elapsedMs = (System.nanoTime() - startNs) / 1_000_000L;
        assertTrue("Expected sink finite", Float.isFinite(sink));
        assertTrue("1000 procedural pose evaluations exceeded 100ms budget: " + elapsedMs + "ms", elapsedMs < 100L);
    }
}
