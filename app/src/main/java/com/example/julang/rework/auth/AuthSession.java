package com.example.julang.rework.auth;

import com.example.julang.rework.core.contracts.AccountRef;
import com.example.julang.rework.core.contracts.DataProvenance;

import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * UI-safe authenticated or guest session metadata with provenance guard ([U010], [A014]).
 */
public final class AuthSession {

    public enum AuthProvider {
        GUEST,
        PASSWORD,
        GOOGLE,
        FIXTURE_DEBUG
    }

    public enum ProfileVisibility {
        PUBLIC,
        AUTHENTICATED,
        PRIVATE
    }

    public static final class UserProfile {
        public final String userId;
        public final String username;
        public final String email;
        public final String displayName;
        public final String bio;
        public final String avatarUrl;
        public final List<String> interests;
        public final String language;
        public final ProfileVisibility profileVisibility;
        public final boolean remoteAiConsent;

        public UserProfile(
                String userId,
                String username,
                String email,
                String displayName,
                String bio,
                String avatarUrl,
                List<String> interests,
                String language,
                ProfileVisibility profileVisibility,
                boolean remoteAiConsent) {
            this.userId = userId;
            this.username = username;
            this.email = email;
            this.displayName = displayName;
            this.bio = bio == null ? "" : bio;
            this.avatarUrl = avatarUrl;
            this.interests = interests == null
                    ? Collections.emptyList()
                    : Collections.unmodifiableList(interests);
            this.language = language == null ? "id" : language;
            this.profileVisibility = profileVisibility == null
                    ? ProfileVisibility.PUBLIC : profileVisibility;
            this.remoteAiConsent = remoteAiConsent;
        }
    }

    private final AccountRef accountRef;
    private final AuthProvider provider;
    private final DataProvenance provenance;
    private final UserProfile profile;
    private final long expiresAtEpochMs;

    private AuthSession(
            AccountRef accountRef,
            AuthProvider provider,
            DataProvenance provenance,
            UserProfile profile,
            long expiresAtEpochMs) {
        this.accountRef = Objects.requireNonNull(accountRef, "accountRef");
        this.provider = Objects.requireNonNull(provider, "provider");
        this.provenance = Objects.requireNonNull(provenance, "provenance");
        this.profile = profile;
        this.expiresAtEpochMs = expiresAtEpochMs;
    }

    public static AuthSession guest() {
        return new AuthSession(
                AccountRef.guest(),
                AuthProvider.GUEST,
                DataProvenance.VERIFIED_CATALOG,
                null,
                Long.MAX_VALUE);
    }

    public static AuthSession authenticated(
            AccountRef accountRef,
            AuthProvider provider,
            DataProvenance provenance,
            UserProfile profile,
            long expiresAtEpochMs,
            boolean isReleaseBuild) {
        if (accountRef.isGuest()) {
            throw new IllegalArgumentException("Authenticated session cannot wrap guest AccountRef");
        }
        DataProvenance.ReleaseSafetyGuard.assertAllowed(provenance, isReleaseBuild);
        if (isReleaseBuild && provider == AuthProvider.FIXTURE_DEBUG) {
            throw new SecurityException("FIXTURE_DEBUG auth provider is forbidden in release builds");
        }
        return new AuthSession(accountRef, provider, provenance, profile, expiresAtEpochMs);
    }

    public AccountRef getAccountRef() {
        return accountRef;
    }

    public AuthProvider getProvider() {
        return provider;
    }

    public DataProvenance getProvenance() {
        return provenance;
    }

    public UserProfile getProfile() {
        return profile;
    }

    public long getExpiresAtEpochMs() {
        return expiresAtEpochMs;
    }

    public boolean isGuest() {
        return accountRef.isGuest();
    }
}
