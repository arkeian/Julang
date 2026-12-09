package com.example.julang.rework.auth;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;

import com.example.julang.rework.core.contracts.AppResult;

import org.junit.Test;

/**
 * Verifies FacebookSignInBridge fails closed when SDK / app secret is not configured.
 */
public class FacebookSignInBridgeTest {

    @Test
    public void attemptFailClosedSignInNeverFabricatesSession() {
        AppResult<AuthSession> unconfigured = FacebookSignInBridge.attemptFailClosedSignIn(false);
        assertEquals(AppResult.State.ERROR, unconfigured.getState());
        assertEquals("FACEBOOK_UNCONFIGURED", unconfigured.getDebugDetail());
        assertNull(unconfigured.getData());
        assertFalse(unconfigured.isRetryable());

        AppResult<AuthSession> noToken = FacebookSignInBridge.attemptFailClosedSignIn(true);
        assertEquals(AppResult.State.ERROR, noToken.getState());
        assertEquals("FACEBOOK_TOKEN_REQUIRED", noToken.getDebugDetail());
        assertNull(noToken.getData());
    }
}
