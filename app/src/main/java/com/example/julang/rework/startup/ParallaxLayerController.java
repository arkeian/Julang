package com.example.julang.rework.startup;

/**
 * Pure-Java parallax layer math keeping the flying Julang hornbill horizontally stationary
 * (`birdXRatio == 0.5f`) while landscape layers scroll seamlessly behind it ([L003], [L004], [L011]).
 */
public final class ParallaxLayerController {

    public static final float FIXED_BIRD_X_RATIO = 0.5f;

    public static final float SPEED_DISTANT_LANDMARK = 18f;
    public static final float SPEED_MIDGROUND_CANOPY = 42f;
    public static final float SPEED_EDGE_TREES = 70f;
    public static final float SPEED_FOREGROUND_BUSHES = 108f;

    public static final class LayerState {
        public final float birdXRatio;
        public final float birdHoverYOffsetDp;
        public final float distantOffsetPx;
        public final float midgroundOffsetPx;
        public final float edgeTreeSwayPx;
        public final float foregroundOffsetPx;

        public LayerState(
                float birdXRatio,
                float birdHoverYOffsetDp,
                float distantOffsetPx,
                float midgroundOffsetPx,
                float edgeTreeSwayPx,
                float foregroundOffsetPx) {
            this.birdXRatio = birdXRatio;
            this.birdHoverYOffsetDp = birdHoverYOffsetDp;
            this.distantOffsetPx = distantOffsetPx;
            this.midgroundOffsetPx = midgroundOffsetPx;
            this.edgeTreeSwayPx = edgeTreeSwayPx;
            this.foregroundOffsetPx = foregroundOffsetPx;
        }
    }

    private float distantPx;
    private float midgroundPx;
    private float foregroundPx;
    private float elapsedSec;

    public synchronized LayerState advance(float deltaSeconds, float tileWidthPx, boolean reducedMotion) {
        float w = Math.max(1f, tileWidthPx);
        if (reducedMotion || deltaSeconds <= 0f) {
            return snapshot();
        }
        float dt = Math.min(0.1f, deltaSeconds);
        elapsedSec += dt;
        distantPx = (distantPx + SPEED_DISTANT_LANDMARK * dt) % w;
        midgroundPx = (midgroundPx + SPEED_MIDGROUND_CANOPY * dt) % w;
        foregroundPx = (foregroundPx + SPEED_FOREGROUND_BUSHES * dt) % w;
        return snapshot();
    }

    public synchronized LayerState snapshot() {
        float hoverDp = (float) Math.sin(elapsedSec * 2.8f) * 6f;
        float treeSway = (float) Math.sin(elapsedSec * 1.4f) * 5f;
        return new LayerState(
                FIXED_BIRD_X_RATIO,
                hoverDp,
                -distantPx,
                -midgroundPx,
                treeSway,
                -foregroundPx);
    }

    public synchronized void reset() {
        distantPx = 0f;
        midgroundPx = 0f;
        foregroundPx = 0f;
        elapsedSec = 0f;
    }
}
