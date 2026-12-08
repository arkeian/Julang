package com.example.julang.rework.auth;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Pure-JVM SecureTokenStore for deterministic unit testing without Android Keystore.
 */
public final class InMemoryTokenStore implements SecureTokenStore {

    private final Map<String, TokenPair> tokensByUser = new LinkedHashMap<>();
    private final Map<String, AuthSession> sessionsByUser = new LinkedHashMap<>();
    private String activeUserId;

    @Override
    public synchronized void saveAccountSession(String userId, AuthSession session, TokenPair tokens) {
        sessionsByUser.put(userId, session);
        tokensByUser.put(userId, tokens);
        activeUserId = userId;
    }

    @Override
    public synchronized TokenPair loadTokens(String userId) {
        return tokensByUser.get(userId);
    }

    @Override
    public synchronized AuthSession loadSessionMetadata(String userId) {
        return sessionsByUser.get(userId);
    }

    @Override
    public synchronized String getActiveUserId() {
        return activeUserId;
    }

    @Override
    public synchronized void setActiveUserId(String userId) {
        if (userId != null && !sessionsByUser.containsKey(userId)) {
            throw new IllegalArgumentException("Unknown stored userId: " + userId);
        }
        this.activeUserId = userId;
    }

    @Override
    public synchronized List<String> listStoredUserIds() {
        return new ArrayList<>(sessionsByUser.keySet());
    }

    @Override
    public synchronized void deleteAccountSession(String userId) {
        tokensByUser.remove(userId);
        sessionsByUser.remove(userId);
        if (userId != null && userId.equals(activeUserId)) {
            activeUserId = sessionsByUser.isEmpty() ? null : sessionsByUser.keySet().iterator().next();
        }
    }

    @Override
    public synchronized void clearAll() {
        tokensByUser.clear();
        sessionsByUser.clear();
        activeUserId = null;
    }
}
