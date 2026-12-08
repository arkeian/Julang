package com.example.julang.rework.server;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

public class LogRedactorTest {

    @Test
    public void redactsBearerJwtAndJsonSecrets() {
        String raw = "Authorization: Bearer eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiJ1XzEifQ.sig123 {\"refreshToken\":\"rt_secret_99\",\"password\":\"P@ss123\"}";
        String safe = LogRedactor.redact(raw);
        assertFalse(safe.contains("eyJ"));
        assertFalse(safe.contains("rt_secret_99"));
        assertFalse(safe.contains("P@ss123"));
        assertEquals("[REDACTED]", LogRedactor.redactKeyValue("access_token", "raw-token"));
        assertEquals("~-7.75,~110.49", LogRedactor.redactCoordinate(-7.752012, 110.491544));
    }
}
