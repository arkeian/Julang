package com.example.julang.rework.server;

import com.example.julang.rework.core.contracts.AppResult;
import com.google.gson.JsonElement;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class ApiEnvelopeParserTest {

    @Test
    public void parsesValidSuccessAndStaleEnvelopes() {
        String okJson = "{\"ok\":true,\"contractVersion\":\"v1\",\"data\":{\"hello\":\"world\"},\"error\":null,\"meta\":{\"timestampEpochMs\":1796700000000}}";
        AppResult<String> res = ApiEnvelopeParser.parse(200, okJson,
                d -> ApiEnvelopeParser.getString(d.getAsJsonObject(), "hello"));
        assertEquals(AppResult.State.SUCCESS, res.getState());
        assertEquals("world", res.getData());

        String staleJson = "{\"ok\":true,\"contractVersion\":\"v1\",\"data\":{\"hello\":\"cached\"},\"error\":null,\"meta\":{\"timestampEpochMs\":1796700000000,\"stale\":true}}";
        AppResult<String> staleRes = ApiEnvelopeParser.parse(200, staleJson,
                d -> ApiEnvelopeParser.getString(d.getAsJsonObject(), "hello"));
        assertEquals(AppResult.State.STALE, staleRes.getState());
        assertEquals("cached", staleRes.getData());
    }

    @Test
    public void mapsAuthAndRateLimitErrorsToTypedAppResults() {
        String unauthJson = "{\"ok\":false,\"contractVersion\":\"v1\",\"data\":null,\"error\":{\"code\":\"UNAUTHORIZED\",\"message\":\"Token kedaluwarsa\",\"retryable\":false,\"requestId\":\"req-1\"},\"meta\":{\"timestampEpochMs\":1}}";
        AppResult<JsonElement> unauth = ApiEnvelopeParser.parse(401, unauthJson, d -> d);
        assertEquals(AppResult.State.UNAUTHORIZED, unauth.getState());
        assertEquals("Token kedaluwarsa", unauth.getUserRecoveryMessage());
        assertFalse(unauth.isRetryable());

        String rateJson = "{\"ok\":false,\"contractVersion\":\"v1\",\"data\":null,\"error\":{\"code\":\"RATE_LIMITED\",\"message\":\"Terlalu banyak percobaan\",\"retryable\":true},\"meta\":{\"timestampEpochMs\":1}}";
        AppResult<JsonElement> rate = ApiEnvelopeParser.parse(429, rateJson, d -> d);
        assertEquals(AppResult.State.ERROR, rate.getState());
        assertTrue(rate.isRetryable());
    }

    @Test
    public void rejectsMalformedJsonOrWrongContractVersion() {
        AppResult<String> malformed = ApiEnvelopeParser.parse(500, "<html>502</html>", d -> "x");
        assertEquals(AppResult.State.ERROR, malformed.getState());

        String wrongVer = "{\"ok\":true,\"contractVersion\":\"v99\",\"data\":{},\"meta\":{\"timestampEpochMs\":1}}";
        AppResult<String> badVer = ApiEnvelopeParser.parse(200, wrongVer, d -> "x");
        assertEquals(AppResult.State.ERROR, badVer.getState());
    }
}
