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
    }
}
