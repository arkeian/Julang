package com.example.julang.rework.ai;

import com.example.julang.rework.core.contracts.AccountRef;
import com.example.julang.rework.core.contracts.AppResult;
import com.example.julang.rework.core.contracts.PreferencesContract;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Replaceable inference backend contract unifying deterministic local retrieval,
 * future quantized local runtime packs, and optional consented backend inference ([AI014]).
 */
public interface AiInferenceProvider {

    AiModels.AiProviderMode getMode();

    AppResult<AiModels.AiAnswerResult> generateAnswer(
            String sanitizedQuery,
            String activePlaceId,
            AccountRef requester,
            PreferencesContract.PreferencesSnapshot prefs,
            DeterministicSourceRetriever.RetrievalOutput retrieval,
            AtomicBoolean canceledFlag);
}
