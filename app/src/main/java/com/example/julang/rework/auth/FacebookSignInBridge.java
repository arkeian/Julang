package com.example.julang.rework.auth;

import com.example.julang.rework.core.contracts.AppResult;

/**
 * Fail-closed Facebook authentication bridge.
 * Never fabricates sessions when Facebook Login SDK / backend credentials are absent.
 */
public final class FacebookSignInBridge {

    private FacebookSignInBridge() {}

    public static AppResult<AuthSession> attemptFailClosedSignIn(boolean appSecretConfigured) {
        if (!appSecretConfigured) {
            return AppResult.error(
                    "Masuk dengan Facebook belum aktif di perangkat ini. Gunakan Google atau masuk dengan email.",
                    "FACEBOOK_UNCONFIGURED",
                    false);
        }
        return AppResult.error(
                "Token Facebook belum tersedia.",
                "FACEBOOK_TOKEN_REQUIRED",
                true);
    }
}
