package com.example.julang.rework.auth;

/**
 * Separates mandatory Terms/Privacy/UGC consent from optional Remote AI consent ([U016]).
 */
public final class ConsentPolicyState {

    public final boolean acceptedTermsAndPrivacy;
    public final boolean acceptedUgcGuidelines;
    public final boolean optionalRemoteAiConsent;
    public final long capturedAtEpochMs;

    public ConsentPolicyState(
            boolean acceptedTermsAndPrivacy,
            boolean acceptedUgcGuidelines,
            boolean optionalRemoteAiConsent,
            long capturedAtEpochMs) {
        this.acceptedTermsAndPrivacy = acceptedTermsAndPrivacy;
        this.acceptedUgcGuidelines = acceptedUgcGuidelines;
        this.optionalRemoteAiConsent = optionalRemoteAiConsent;
        this.capturedAtEpochMs = capturedAtEpochMs;
    }

    public boolean canCreateAccount() {
        return acceptedTermsAndPrivacy && acceptedUgcGuidelines;
    }
}
