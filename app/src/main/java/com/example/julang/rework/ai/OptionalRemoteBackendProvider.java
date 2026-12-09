package com.example.julang.rework.ai;

import com.example.julang.rework.core.contracts.AccountRef;
import com.example.julang.rework.core.contracts.AppResult;
import com.example.julang.rework.core.contracts.PreferencesContract;
import com.example.julang.rework.server.BackendEndpointConfig;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Optional consented remote inference provider routing exclusively through the configured
 * Julang backend endpoint (never holding embedded Gemini/OpenAI keys on device, [AI015], [AI016]).
 */
public final class OptionalRemoteBackendProvider implements AiInferenceProvider {

    public interface RemoteGateway {
        AppResult<AiModels.AiAnswerResult> queryBackend(
                BackendEndpointConfig endpoint,
                String query,
                String activePlaceId,
                DeterministicSourceRetriever.RetrievalOutput retrieval,
                AtomicBoolean canceledFlag);
    }

    private final BackendEndpointConfig endpointConfig;
    private final RemoteGateway gateway;

    public OptionalRemoteBackendProvider(BackendEndpointConfig endpointConfig, RemoteGateway gateway) {
        this.endpointConfig = endpointConfig;
        this.gateway = gateway;
    }

    @Override
    public AiModels.AiProviderMode getMode() {
        return AiModels.AiProviderMode.REMOTE_OPT_IN;
    }

    @Override
    public AppResult<AiModels.AiAnswerResult> generateAnswer(
            String sanitizedQuery,
            String activePlaceId,
            AccountRef requester,
            PreferencesContract.PreferencesSnapshot prefs,
            DeterministicSourceRetriever.RetrievalOutput retrieval,
            AtomicBoolean canceledFlag) {
        if (canceledFlag != null && canceledFlag.get()) {
            return AppResult.canceled();
        }
        if (prefs == null || !prefs.remoteAiConsent) {
            return AppResult.error(
                    "AI jarak jauh nonaktif. Aktifkan persetujuan unggah pertanyaan di Pengaturan AI terlebih dahulu.",
                    "REMOTE_CONSENT_REQUIRED",
                    false);
        }
        if (requester == null || requester.isGuest()) {
            return AppResult.unauthorized(
                    "Masuk ke akun Julang untuk menggunakan bantuan server AI; pencarian lokal tetap dapat dipakai.");
        }
        if (endpointConfig == null || gateway == null) {
            return AppResult.error(
                    "Layanan AI server belum terhubung di lingkungan ini—beralih ke pencarian lokal.",
                    "REMOTE_UNCONFIGURED",
                    false);
        }
        return gateway.queryBackend(endpointConfig, sanitizedQuery, activePlaceId, retrieval, canceledFlag);
    }
}
