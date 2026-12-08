package com.example.julang.rework.auth;

import java.util.List;

/**
 * Isolated per-account credential and session metadata store ([U008], [U009], [SEC010]).
 */
public interface SecureTokenStore {

    void saveAccountSession(String userId, AuthSession session, TokenPair tokens);

    TokenPair loadTokens(String userId);

    AuthSession loadSessionMetadata(String userId);

    String getActiveUserId();

    void setActiveUserId(String userId);

    List<String> listStoredUserIds();

    void deleteAccountSession(String userId);

    void clearAll();
}
