package com.example.julang.rework.core.contracts;

/**
 * Origin and trustworthiness classification for all domain records.
 */
public enum DataProvenance {
    VERIFIED_CATALOG,
    COMMUNITY_UGC,
    PROVIDER_LIVE,
    PROVIDER_CACHED,
    MODEL_INFERENCE,
    FIXTURE;

    public boolean isFixture() {
        return this == FIXTURE;
    }

    /**
     * Guards against synthetic fixture records entering production/release builds.
     */
    public static final class ReleaseSafetyGuard {
        private ReleaseSafetyGuard() {
        }

        public static void assertAllowed(DataProvenance provenance, boolean isReleaseBuild) {
            if (provenance == null) {
                throw new IllegalArgumentException("provenance must not be null");
            }
            if (isReleaseBuild && provenance.isFixture()) {
                throw new SecurityException("FIXTURE data is forbidden in release builds");
            }
        }
    }
}
