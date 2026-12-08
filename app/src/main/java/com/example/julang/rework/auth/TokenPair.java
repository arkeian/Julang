package com.example.julang.rework.auth;

import com.example.julang.rework.core.contracts.ContractIds;

/**
 * Raw session tokens kept strictly out of AccountRef and UI state ([U009]).
 */
public final class TokenPair {

    private final String accessToken;
    private final String refreshToken;
    private final long expiresAtEpochMs;
    private final String sessionContextId;

    public TokenPair(String accessToken, String refreshToken, long expiresAtEpochMs, String sessionContextId) {
        this.accessToken = ContractIds.requireNonBlank("accessToken", accessToken);
        this.refreshToken = ContractIds.requireNonBlank("refreshToken", refreshToken);
        this.expiresAtEpochMs = expiresAtEpochMs;
        this.sessionContextId = ContractIds.requireValidId("sessionContextId", sessionContextId);
    }

    public String getAccessToken() {
        return accessToken;
    }

    public String getRefreshToken() {
        return refreshToken;
    }

    public long getExpiresAtEpochMs() {
        return expiresAtEpochMs;
    }

    public String getSessionContextId() {
        return sessionContextId;
    }

    public boolean isExpiredAt(long nowEpochMs) {
        return nowEpochMs >= expiresAtEpochMs;
    }
}
