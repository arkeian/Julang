package com.example.julang.rework.auth;

import com.example.julang.rework.core.contracts.AppResult;
import com.example.julang.rework.core.contracts.ContractIds;
import com.example.julang.rework.core.contracts.DataProvenance;

/**
 * Credential Manager / Google Sign-In bridge seam ([U002], [U005], DEC-05).
 * Fails closed until the project owner configures OAuth Client IDs and app signing fingerprints.
 */
public final class GoogleSignInBridge {

    public static final class GoogleSignInRequest {
        public final String serverClientId;
        public final String nonce;
        public final boolean filterByAuthorizedAccounts;

        public GoogleSignInRequest(
                String serverClientId,
                String nonce,
                boolean filterByAuthorizedAccounts) {
            this.serverClientId = serverClientId == null ? "" : serverClientId.trim();
            this.nonce = nonce == null ? "" : nonce.trim();
            this.filterByAuthorizedAccounts = filterByAuthorizedAccounts;
        }
    }

    public static final class GoogleSignInResult {
        public final String idToken;
        public final String nonce;

        public GoogleSignInResult(String idToken, String nonce) {
            this.idToken = ContractIds.requireNonBlank("idToken", idToken);
            this.nonce = nonce;
        }
    }

    public interface GoogleSignInClient {
        boolean isConfigured();

        AppResult<GoogleSignInResult> requestIdToken(GoogleSignInRequest request);
    }

    /**
     * Default fail-closed client when Google OAuth Client ID is not provisioned (DEC-05).
     */
    public static final class UnconfiguredGoogleSignInClient implements GoogleSignInClient {
        @Override
        public boolean isConfigured() {
            return false;
        }

        @Override
        public AppResult<GoogleSignInResult> requestIdToken(GoogleSignInRequest request) {
            return AppResult.error(
                    "Masuk dengan Google belum dikonfigurasi pada build ini. Gunakan akun email atau lanjutkan sebagai tamu.",
                    "google_oauth_unconfigured_dec05",
                    false);
        }
    }

    private final GoogleSignInClient client;
    private final boolean releaseBuild;

    public GoogleSignInBridge(GoogleSignInClient client, boolean releaseBuild) {
        this.client = client == null ? new UnconfiguredGoogleSignInClient() : client;
        this.releaseBuild = releaseBuild;
    }

    public boolean isConfigured() {
        return client.isConfigured();
    }

    public AppResult<GoogleSignInResult> requestSignIn(
            GoogleSignInRequest request,
            DataProvenance provenance) {
        DataProvenance.ReleaseSafetyGuard.assertAllowed(provenance, releaseBuild);
        if (!client.isConfigured()) {
            return AppResult.error(
                    "Masuk dengan Google belum aktif. Konfigurasi ID Klien OAuth oleh pemilik proyek diperlukan.",
                    "google_oauth_unconfigured_dec05",
                    false);
        }
        if (request == null || request.serverClientId.isEmpty()) {
            return AppResult.error(
                    "Konfigurasi OAuth Client ID belum tersedia.",
                    "missing_server_client_id",
                    false);
        }
        return client.requestIdToken(request);
    }
}
