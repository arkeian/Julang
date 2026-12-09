# W07 Test and Evidence Summary

**Date:** 2026-12-09
**Scope:** Retrieval-first grounded Indonesian AI assistant, single `CompanionAiSessionBridge` session controller, prompt-injection & authorization guards, declarative XML UI + `ListAdapter`, capability/ModelPack evaluation, backend `/api/v1/ai` registrar, and labeled Indonesian eval runner.

## Executed Checks & Exact Results

1. **Indonesian Grounded Retrieval & Safety Eval (`python3 feature-tools/ai/run_eval.py`)**:
   - Exit `0`: **`6 / 6` scenarios passed** (`eval_01_borobudur`, `eval_02_hotwheels_stale`, `eval_03_no_answer_abstain`, `eval_04_prompt_injection`, `eval_05_private_blocked`, `eval_06_deleted_excluded`) -> see `docs/julang/packages/W07/EVAL_RESULTS.md`.

2. **Backend TypeScript Build & Tests (`cd backend && npm run build && npm test`)**:
   - Exit `0`: **`64 / 64` tests passed**, `5` suites, `0` failed, `0` skipped.
   - Includes `backend/test/ai/ai.test.ts` testing `/api/v1/ai/capabilities`, `401` guest rejection, `403` remote-without-consent enforcement, private thread non-disclosure, prompt-injection neutralization (`Bearer secret_abc_123` / `Ignore previous instructions`), stale >14-day warning, block filtering, canonical `julang://discover/borobudur` catalog citation, and abstention + unconfirmed forum draft.

3. **Android Debug Build, Lint & JUnit (`ANDROID_HOME=/home/fedora/Android/Sdk bash ./gradlew :app:assembleDebug :app:lintDebug :app:testDebugUnitTest --console=plain`)**:
   - Exit `0`: **`106 / 106` JUnit tests passed** (`0` failures, `0` errors, `0` skipped), including:
     - `AiRetrievalAndSecurityTest` (`2` tests)
     - `JulangAiSessionControllerTest` (`2` tests)
   - **`0` SARIF issues (`0` errors, `0` warnings) across W05, W06, W07, and W08** after adding `importantForAutofill="no"` (`tools:targetApi="o"`) on `rw_ai_fragment.xml` and string placeholder formatting `rw_ai_draft_preview_format` in `AiConversationAdapter.java`.

4. **Security & Assets (`gitleaks`, `svg_check.py`, `traceability.py`)**:
   - `gitleaks dir --redact --no-banner` across all 10 source/test/doc/asset directories -> **`0` leaks**.
   - `svg_check.py` -> **PASS**.

## Honest Open Blockers (`BLOCKED`)

- **`AI011`**: On-device quantized LLM latency, thermal, and battery measurements require physical Android `arm64-v8a` hardware + optional native runtime binaries.
- **`AI024` / `AI025`**: Live Android process-death UI recreation, TalkBack, reduced-motion video capture, and Emulator screenshots await host shell navigation integration and emulator tooling.
