# W07 Integration Request (Shell, Backend Server, Recognition & Settings)

No shared host navigation graph or `backend/src/server.ts` entrypoint was modified by W07 directly.

## 1. Backend Registrar (`backend/src/server.ts`)

```ts
import { aiRegistrar } from "./ai/routes";
import { createCommunityRetrieval } from "./community/retrieval";

// Mount alongside placesRegistrar, communityRegistrar, and assetsRegistrar:
aiRegistrar({
  config,
  authStore,
  retrieval: createCommunityRetrieval(communityStore, authStore),
  placesService,
})
```

Exposed routes under `/api/v1/ai`:
- `GET /api/v1/ai/capabilities`
- `POST /api/v1/ai/query`

## 2. Android Host Wiring (`MainActivity` / Navigation Shell)

1. Mount `ReworkAiFragment.newInstance(optionalPromptSeed)` on the center AI destination (`ReworkTab.AI`).
2. Implement `ReworkAiFragment.AiHost` using the shared W02 `CompanionAiSessionBridge`, W03 `AuthSessionManager`, W01 `JulangPreferencesStore`, W05 `CanonicalPlaceRepository`, and optional W06 `CommunityRepository` sources.
3. Connect the W02 `JulangCompanionView` floating shortcut directly to `CompanionAiSessionBridge.launchSharedAi(...)` so the tab and floating companion always share one `sessionId`.
4. Register `AiSettingsAdapter` into `SettingsAdapterRegistry.AdapterSlot.LOCAL_AI_MODELS`.
5. Wire `ForumDraftSuggestion` confirmation CTA (`openCommunityDraft(draft)`) to prefill `ReworkCommunityFragment` composer without auto-submitting.
