package com.example.julang.rework.core.contracts;

import java.util.Objects;

/**
 * UI-safe account reference. Never carries raw bearer tokens or credentials.
 */
public final class AccountRef {

    public enum Role {
        GUEST,
        MEMBER,
        MODERATOR,
        ADMIN
    }

    private final String userId;
    private final Role role;
    private final String sessionContextId;
    private final String displayName;

    private AccountRef(String userId, Role role, String sessionContextId, String displayName) {
        this.userId = ContractIds.requireValidId("userId", userId);
        this.role = Objects.requireNonNull(role, "role");
        if (sessionContextId != null && !sessionContextId.trim().isEmpty()) {
            String trimmed = sessionContextId.trim();
            if (trimmed.startsWith("eyJ") || trimmed.contains(".")) {
                throw new IllegalArgumentException("Raw token must never be stored in AccountRef");
            }
            this.sessionContextId = ContractIds.requireValidId("sessionContextId", trimmed);
        } else {
            this.sessionContextId = null;
        }
        this.displayName = ContractIds.requireNonBlank("displayName", displayName);
    }

    public static AccountRef guest() {
        return new AccountRef("guest_local", Role.GUEST, null, "Tamu");
    }

    public static AccountRef authenticated(String userId, Role role, String sessionContextId, String displayName) {
        if (role == Role.GUEST) {
            throw new IllegalArgumentException("Use AccountRef.guest() for guest accounts");
        }
        ContractIds.requireValidId("sessionContextId", sessionContextId);
        return new AccountRef(userId, role, sessionContextId, displayName);
    }

    public String getUserId() { return userId; }
    public Role getRole() { return role; }
    public boolean isGuest() { return role == Role.GUEST; }
    public String getSessionContextId() { return sessionContextId; }
    public String getDisplayName() { return displayName; }

    public boolean canWriteRemote() {
        return !isGuest() && sessionContextId != null;
    }

    public boolean canAccessAccount(String targetUserId) {
        if (targetUserId == null || !ContractIds.isValidId(targetUserId)) {
            return false;
        }
        if (isGuest()) {
            return false;
        }
        return userId.equals(targetUserId) || role == Role.MODERATOR || role == Role.ADMIN;
    }
}
