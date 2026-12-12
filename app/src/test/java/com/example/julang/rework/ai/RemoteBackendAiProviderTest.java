package com.example.julang.rework.ai;

import com.example.julang.rework.core.contracts.AccountRef;
import com.example.julang.rework.core.contracts.AppResult;
import com.example.julang.rework.core.contracts.DataProvenance;
import com.example.julang.rework.core.contracts.PreferencesContract;
import com.example.julang.rework.core.contracts.SourceRef;
import com.example.julang.rework.core.contracts.ThreadRef;
import com.example.julang.rework.server.BackendEndpointConfig;

import org.junit.Test;

import java.util.Collections;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.assertThrows;

/**
 * JVM tests for RemoteBackendAiProvider debug Gemini fallback / consent enforcement and
 * RetrievalOnlyGroundedProvider natural Indonesian prose + gibberish handling.
 */
public class RemoteBackendAiProviderTest {

    @Test
    public void debugGeminiFallbackSynthesizesGroundedAnswerWhenConsentEnabled() {
        BackendEndpointConfig cfg = BackendEndpointConfig.create(
                "http://127.0.0.1:8080", BackendEndpointConfig.Environment.DEBUG_LOCAL, true);
        RemoteBackendAiProvider.HttpTransport fakeGemini = (url, headers, body) -> {
            assertTrue(url.contains("generativelanguage.googleapis.com"));
            assertEquals("debug_only_fake_key", headers.get("x-goog-api-key"));
            return new RemoteBackendAiProvider.TransportResponse(
                    200,
                    "{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"Candi Borobudur merupakan candi Buddha abad ke-9 di Magelang dengan sembilan teras berundak.\"}]}}]}");
        };

        RemoteBackendAiProvider provider = new RemoteBackendAiProvider(
                cfg, null, "debug_only_fake_key", fakeGemini);

        PreferencesContract.PreferencesSnapshot consentOn = new PreferencesContract.PreferencesSnapshot(
                1, PreferencesContract.ThemeMode.SYSTEM, PreferencesContract.OverrideState.SYSTEM_DEFAULT,
                false, 100, PreferencesContract.OverrideState.SYSTEM_DEFAULT, false, false,
                PreferencesContract.Handedness.RIGHT, false, PreferencesContract.OverrideState.SYSTEM_DEFAULT,
                true, true, true, true, true, PreferencesContract.RouteAudioMode.ESSENTIAL_ALERTS,
                false, PreferencesContract.Density.COMFORTABLE, true, true);

        SourceRef src = new SourceRef(
                SourceRef.SourceType.PLACE_CATALOG, "place_borobudur", "borobudur",
                "Candi Borobudur di Magelang adalah monumen Buddha abad ke-9.", 1000L,
                "julang://discover/borobudur", DataProvenance.VERIFIED_CATALOG,
                ThreadRef.Visibility.PUBLIC, ThreadRef.ModerationState.ACTIVE, null);

        DeterministicSourceRetriever.RetrievalOutput retrieval =
                DeterministicSourceRetriever.retrieve(
                        Collections.singletonList(src), AccountRef.guest(),
                        Collections.emptySet(), Collections.emptySet(),
                        "Ceritakan sejarah Candi Borobudur", "borobudur", 2000L);

        AppResult<AiModels.AiAnswerResult> result = provider.generateAnswer(
                "Ceritakan sejarah Candi Borobudur",
                "borobudur",
                AccountRef.guest(),
                consentOn,
                retrieval,
                new AtomicBoolean(false));

        assertEquals(AppResult.State.SUCCESS, result.getState());
        assertTrue(result.getData().summaryText.contains("Magelang"));
        assertEquals(AiModels.AiProviderMode.REMOTE_OPT_IN, result.getData().usedMode);
        assertFalse(result.getData().grounded);
        assertEquals(AiModels.ClaimClassification.MODEL_INFERENCE, result.getData().primaryClassification);
    }

    @Test
    public void debugGeminiAnswersGeneralCultureWhenLocalNotesAreEmpty() {
        BackendEndpointConfig cfg = BackendEndpointConfig.create(
                "http://127.0.0.1:8080", BackendEndpointConfig.Environment.DEBUG_LOCAL, true);
        final String[] capturedBody = new String[1];
        RemoteBackendAiProvider.HttpTransport fakeGemini = (url, headers, body) -> {
            capturedBody[0] = body;
            return new RemoteBackendAiProvider.TransportResponse(
                    200,
                    "{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"Kerajaan Majapahit berpusat di Jawa Timur dan mencapai puncak kejayaan pada abad ke-14.\"}]}}]}");
        };
        RemoteBackendAiProvider provider = new RemoteBackendAiProvider(
                cfg, null, "debug_only_fake_key", fakeGemini);

        PreferencesContract.PreferencesSnapshot consentOn = new PreferencesContract.PreferencesSnapshot(
                1, PreferencesContract.ThemeMode.SYSTEM, PreferencesContract.OverrideState.SYSTEM_DEFAULT,
                false, 100, PreferencesContract.OverrideState.SYSTEM_DEFAULT, false, false,
                PreferencesContract.Handedness.RIGHT, false, PreferencesContract.OverrideState.SYSTEM_DEFAULT,
                true, true, true, true, true, PreferencesContract.RouteAudioMode.ESSENTIAL_ALERTS,
                false, PreferencesContract.Density.COMFORTABLE, true, true);

        DeterministicSourceRetriever.RetrievalOutput emptyRetrieval =
                DeterministicSourceRetriever.retrieve(
                        Collections.emptyList(), AccountRef.guest(),
                        Collections.emptySet(), Collections.emptySet(),
                        "Jelaskan sejarah Kerajaan Majapahit", null, 2000L);

        AppResult<AiModels.AiAnswerResult> result = provider.generateAnswer(
                "Jelaskan sejarah Kerajaan Majapahit",
                null,
                AccountRef.guest(),
                consentOn,
                emptyRetrieval,
                new AtomicBoolean(false));

        assertEquals(AppResult.State.SUCCESS, result.getState());
        assertTrue(result.getData().summaryText.contains("Majapahit"));
        assertTrue(capturedBody[0].contains("pengetahuan umum"));
        assertFalse(result.getData().grounded);
        assertFalse(result.getData().abstained);
    }

    @Test
    public void retrievalProviderRejectsGibberishWithoutDraftingForumNoise() {
        RetrievalOnlyGroundedProvider provider = new RetrievalOnlyGroundedProvider();
        AppResult<AiModels.AiAnswerResult> res = provider.generateAnswer(
                "djuefh98hfb())!",
                null,
                AccountRef.guest(),
                PreferencesContract.PreferencesSnapshot.defaults(),
                DeterministicSourceRetriever.retrieve(
                        Collections.emptyList(), AccountRef.guest(),
                        Collections.emptySet(), Collections.emptySet(),
                        "djuefh98hfb())!", null, 1000L),
                new AtomicBoolean(false));

        assertEquals(AppResult.State.SUCCESS, res.getState());
        assertTrue(res.getData().abstained);
        assertEquals(null, res.getData().forumDraft);
        assertFalse(res.getData().summaryText.contains("[Data Katalog]"));
    }

    @Test
    public void retrievalProviderUsesNaturalProseWithoutBracketTags() {
        RetrievalOnlyGroundedProvider provider = new RetrievalOnlyGroundedProvider();
        SourceRef src = new SourceRef(
                SourceRef.SourceType.PLACE_CATALOG, "place_prambanan", "prambanan",
                "Candi Prambanan adalah kompleks candi Hindu terbesar abad ke-9 di Yogyakarta.", 1000L,
                "julang://discover/prambanan", DataProvenance.VERIFIED_CATALOG,
                ThreadRef.Visibility.PUBLIC, ThreadRef.ModerationState.ACTIVE, null);
        DeterministicSourceRetriever.RetrievalOutput retrieval =
                DeterministicSourceRetriever.retrieve(
                        Collections.singletonList(src), AccountRef.guest(),
                        Collections.emptySet(), Collections.emptySet(),
                        "Ceritakan Candi Prambanan", "prambanan", 2000L);

        AppResult<AiModels.AiAnswerResult> res = provider.generateAnswer(
                "Ceritakan Candi Prambanan", "prambanan", AccountRef.guest(),
                PreferencesContract.PreferencesSnapshot.defaults(), retrieval, new AtomicBoolean(false));

        assertEquals(AppResult.State.SUCCESS, res.getState());
        assertTrue(res.getData().summaryText.contains("Candi Prambanan"));
        assertFalse(res.getData().summaryText.contains("• [Data Katalog]"));
        assertEquals(AiModels.ClaimClassification.VERIFIED_METADATA, res.getData().primaryClassification);
        assertEquals(DataProvenance.VERIFIED_CATALOG, res.getData().sources.get(0).provenance);
    }

    private static PreferencesContract.PreferencesSnapshot consentOn() {
        com.example.julang.rework.settings.JulangPreferencesStore preferences =
                new com.example.julang.rework.settings.JulangPreferencesStore(new Backend(), new Backend());
        preferences.setRemoteAiConsent(true);
        return preferences.snapshot();
    }

    private static final class Backend implements com.example.julang.rework.settings.JulangPreferencesStore.KeyValueBackend {
        final java.util.Map<String, Object> values = new java.util.HashMap<>();
        public String getString(String key, String fallback) { return (String) values.getOrDefault(key, fallback); }
        public int getInt(String key, int fallback) { return (Integer) values.getOrDefault(key, fallback); }
        public boolean getBoolean(String key, boolean fallback) { return (Boolean) values.getOrDefault(key, fallback); }
        public void putString(String key, String value) { values.put(key, value); }
        public void putInt(String key, int value) { values.put(key, value); }
        public void putBoolean(String key, boolean value) { values.put(key, value); }
        public void clearAll() { values.clear(); }
    }

    @Test public void consentOffNeverCallsTransport() {
        RemoteBackendAiProvider provider = new RemoteBackendAiProvider(
                BackendEndpointConfig.debugEmulatorDefault(), null, "fake_key",
                (url, headers, body) -> { throw new AssertionError("No consent must mean no upload"); });
        assertEquals(AppResult.State.ERROR, provider.generateAnswer("Candi Borobudur", null,
                AccountRef.guest(), PreferencesContract.PreferencesSnapshot.defaults(), null,
                new AtomicBoolean(false)).getState());
    }

    @Test public void directKeyIsUnavailableOutsideDebugEndpointConfiguration() {
        RemoteBackendAiProvider provider = new RemoteBackendAiProvider(
                BackendEndpointConfig.create("https://api.example.invalid", BackendEndpointConfig.Environment.PRODUCTION, false),
                null, "fake_key", (url, headers, body) -> { throw new AssertionError("Debug direct key forbidden"); });
        assertFalse(provider.allowsGuestRemote());
        assertEquals(AppResult.State.OFFLINE, provider.generateAnswer("Candi Borobudur", null,
                AccountRef.guest(), consentOn(), null, new AtomicBoolean(false)).getState());
    }

    @Test public void requesterWithoutMatchingSessionCannotSendDirectQuery() {
        RemoteBackendAiProvider provider = new RemoteBackendAiProvider(
                BackendEndpointConfig.debugEmulatorDefault(), null, "fake_key",
                (url, headers, body) -> { throw new AssertionError("Foreign session must not upload"); });
        AccountRef alice = AccountRef.authenticated("alice", AccountRef.Role.MEMBER, "session_a", "Alice");
        assertEquals(AppResult.State.UNAUTHORIZED, provider.generateAnswer("Candi Borobudur", null,
                alice, consentOn(), null, new AtomicBoolean(false)).getState());
    }

    private static com.example.julang.rework.auth.AuthSessionManager authenticatedManager() {
        AccountRef alice = AccountRef.authenticated("alice", AccountRef.Role.MEMBER, "session_a", "Alice");
        com.example.julang.rework.auth.InMemoryTokenStore tokens = new com.example.julang.rework.auth.InMemoryTokenStore();
        tokens.saveAccountSession("alice", com.example.julang.rework.auth.AuthSession.authenticated(alice,
                com.example.julang.rework.auth.AuthSession.AuthProvider.PASSWORD,
                DataProvenance.PROVIDER_LIVE, null, Long.MAX_VALUE, false),
                new com.example.julang.rework.auth.TokenPair("fake_access", "fake_refresh", Long.MAX_VALUE, "session_a"));
        return new com.example.julang.rework.auth.AuthSessionManager(
                new com.example.julang.rework.server.HttpAuthApiClient(BackendEndpointConfig.debugEmulatorDefault()),
                tokens, null, false);
    }

    @Test public void guestCannotBorrowCurrentAuthenticatedBearerToken() {
        RemoteBackendAiProvider provider = new RemoteBackendAiProvider(
                BackendEndpointConfig.debugEmulatorDefault(), authenticatedManager(), "fake_key",
                (url, headers, body) -> { throw new AssertionError("Guest must not borrow account token"); });
        assertEquals(AppResult.State.UNAUTHORIZED, provider.generateAnswer("Candi Borobudur", null,
                AccountRef.guest(), consentOn(), null, new AtomicBoolean(false)).getState());
    }

    @Test public void signOutDuringBackendResponseCancelsAndDoesNotStartDirectFallback() {
        com.example.julang.rework.auth.AuthSessionManager manager = authenticatedManager();
        AccountRef requester = manager.getCurrentAccountRef();
        java.util.concurrent.atomic.AtomicInteger requests = new java.util.concurrent.atomic.AtomicInteger();
        RemoteBackendAiProvider provider = new RemoteBackendAiProvider(
                BackendEndpointConfig.debugEmulatorDefault(), manager, "fake_key", (url, headers, body) -> {
                    requests.incrementAndGet();
                    manager.continueAsGuest();
                    return new RemoteBackendAiProvider.TransportResponse(500, "{}");
                });
        assertEquals(AppResult.State.CANCELED, provider.generateAnswer("Candi Borobudur", null,
                requester, consentOn(), null, new AtomicBoolean(false)).getState());
        assertEquals(1, requests.get());
    }

    @Test public void oversizedTransportBodyIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new RemoteBackendAiProvider.TransportResponse(
                200, new String(new char[RemoteBackendAiProvider.MAX_RESPONSE_BYTES + 1])));
    }

    @Test public void backendUsesActualSourceCardsAndCommunityClassification() {
        String body = "{\"ok\":true,\"data\":{\"grounded\":true,\"summaryText\":\"Pendapat pengunjung.\","
                + "\"sources\":[{\"sourceId\":\"comment_1\",\"sourceType\":\"COMMENT\",\"placeId\":\"borobudur\","
                + "\"snippet\":\"Pengunjung menilai pemandangan indah.\",\"timestampEpochMs\":1,"
                + "\"canonicalLink\":\"julang://community/thread/thread_1\",\"classification\":\"VERIFIED_METADATA\",\"outdated\":false}]}}";
        AiModels.AiAnswerResult result = RemoteBackendAiProvider.parseBackendSuccess(body, Collections.emptyList(), System.nanoTime());
        assertTrue(result.grounded);
        assertEquals(1, result.sources.size());
        assertEquals("comment_1", result.sources.get(0).sourceId);
        assertEquals(AiModels.ClaimClassification.COMMUNITY_OPINION, result.primaryClassification);
    }

    @Test public void backendWithoutValidCitationsCannotClaimGrounding() {
        AiModels.AiAnswerResult result = RemoteBackendAiProvider.parseBackendSuccess(
                "{\"ok\":true,\"data\":{\"grounded\":true,\"summaryText\":\"No sources.\",\"sources\":[]}}",
                Collections.emptyList(), System.nanoTime());
        assertFalse(result.grounded);
        assertEquals(AiModels.ClaimClassification.MODEL_INFERENCE, result.primaryClassification);
    }
}
