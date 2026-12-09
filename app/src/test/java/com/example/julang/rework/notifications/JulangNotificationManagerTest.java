package com.example.julang.rework.notifications;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

/**
 * JVM structural test for Julang notification channel identifiers.
 */
public class JulangNotificationManagerTest {

    @Test
    public void channelIdsMatchContract() {
        assertEquals("julang_weather_alerts", JulangNotificationManager.CHANNEL_WEATHER);
        assertEquals("julang_community_replies", JulangNotificationManager.CHANNEL_COMMUNITY);
        assertEquals("julang_general", JulangNotificationManager.CHANNEL_GENERAL);
    }
}
