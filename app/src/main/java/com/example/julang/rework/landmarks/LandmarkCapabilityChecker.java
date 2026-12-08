package com.example.julang.rework.landmarks;

/**
 * Pure-Java hardware/memory tier evaluator ensuring low-end Android devices degrade gracefully
 * rather than throwing OutOfMemoryError on landmark textures ([3D018], [3D019], [PER010]).
 */
public final class LandmarkCapabilityChecker {

    public enum Tier {
        STANDARD_960P(1, true),
        COMPACT_HALF_RES(2, true),
        FALLBACK_2D(4, false);

        public final int inSampleSize;
        public final boolean supports3dStage;

        Tier(int inSampleSize, boolean supports3dStage) {
            this.inSampleSize = inSampleSize;
            this.supports3dStage = supports3dStage;
        }
    }

    private LandmarkCapabilityChecker() {}

    public static Tier evaluate(long maxHeapBytes, boolean isLowRamDevice, boolean scenePackPresent) {
        if (!scenePackPresent) {
            return Tier.FALLBACK_2D;
        }
        long mb = maxHeapBytes / (1024L * 1024L);
        if (mb > 0L && mb < 64L) {
            return Tier.FALLBACK_2D;
        }
        if (isLowRamDevice || (mb > 0L && mb < 128L)) {
            return Tier.COMPACT_HALF_RES;
        }
        return Tier.STANDARD_960P;
    }
}
