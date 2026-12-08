package com.example.julang.rework.server;

import com.example.julang.rework.auth.AuthSession;
import com.example.julang.rework.auth.TokenPair;
import com.example.julang.rework.core.contracts.AccountRef;
import com.example.julang.rework.core.contracts.AppResult;

import java.util.List;

/**
 * Typed client interface for Julang v1 authentication and user profile endpoints.
 */
public interface JulangAuthApiClient {

    final class AuthPayload {
        public final AccountRef accountRef;
        public final AuthSession.UserProfile profile;
        public final TokenPair tokens;

        public AuthPayload(AccountRef accountRef, AuthSession.UserProfile profile, TokenPair tokens) {
            this.accountRef = accountRef;
            this.profile = profile;
            this.tokens = tokens;
        }
    }

    final class ProfilePatch {
        public final String displayName;
        public final String bio;
        public final String avatarUrl;
        public final List<String> interests;
        public final String language;
        public final AuthSession.ProfileVisibility profileVisibility;
        public final Boolean remoteAiConsent;

        public ProfilePatch(
                String displayName,
                String bio,
                String avatarUrl,
                List<String> interests,
                String language,
                AuthSession.ProfileVisibility profileVisibility,
                Boolean remoteAiConsent) {
            this.displayName = displayName;
            this.bio = bio;
            this.avatarUrl = avatarUrl;
            this.interests = interests;
            this.language = language;
            this.profileVisibility = profileVisibility;
            this.remoteAiConsent = remoteAiConsent;
        }
    }

    AppResult<AuthPayload> register(
            String username,
            String email,
            String password,
            String displayName,
            boolean acceptedTerms,
            boolean remoteAiConsent);

    AppResult<AuthPayload> login(String email, String password);

    AppResult<AuthPayload> googleSignIn(
            String idToken,
            String nonce,
            boolean acceptedTerms,
            boolean remoteAiConsent);

    AppResult<AuthPayload> refresh(String refreshToken);

    AppResult<Boolean> logout(String accessToken, String refreshToken);

    AppResult<String> requestRecovery(String email);

    AppResult<Boolean> confirmRecovery(String recoveryToken, String newPassword);

    AppResult<AuthSession.UserProfile> getSelf(String accessToken);

    AppResult<AuthSession.UserProfile> updateProfile(String accessToken, ProfilePatch patch);

    AppResult<Boolean> deleteSelf(String accessToken, String password, String confirmDeletePhrase);
}
