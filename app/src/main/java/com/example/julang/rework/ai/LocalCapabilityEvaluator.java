package com.example.julang.rework.ai;

import java.util.List;

/**
 * Pure-Java device capability gate for optional quantized local AI models ([AI010], [AI012], [AI013]).
 * Automatically selects deterministic retrieval-only mode on 32-bit-only, low-RAM, or missing-pack devices.
 */
public final class LocalCapabilityEvaluator {

    private static final long THREE_GB_BYTES = 3L * 1024L * 1024L * 1024L;
    private static final long SIX_GB_BYTES = 6L * 1024L * 1024L * 1024L;
    private static final long STANDARD_HEAP_BYTES = 256L * 1024L * 1024L;

    private LocalCapabilityEvaluator() {}

    public static AiModels.CapabilityTier evaluate(
            long totalDeviceRamBytes,
            long maxHeapBytes,
            boolean isLowRamDevice,
            List<String> supportedAbis) {
        boolean arm64 = false;
        if (supportedAbis != null) {
            for (String abi : supportedAbis) {
                if ("arm64-v8a".equals(abi)) {
                    arm64 = true;
                    break;
                }
            }
        }
        if (isLowRamDevice || !arm64 || totalDeviceRamBytes < THREE_GB_BYTES) {
            return AiModels.CapabilityTier.RETRIEVAL_ONLY;
        }
        if (totalDeviceRamBytes >= SIX_GB_BYTES && maxHeapBytes >= STANDARD_HEAP_BYTES) {
            return AiModels.CapabilityTier.STANDARD_INT4_GPU;
        }
        return AiModels.CapabilityTier.SMALL_INT4_CPU;
    }
}
