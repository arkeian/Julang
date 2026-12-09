# W07 Local Inference Runtime & Model Research

- **Scope:** `[AI010]`, `[AI011]`, `[AI012]`, `[AI013]`
- **Date:** 2026-12-09

## 1. Runtime & Model Evaluation Matrix

| Option | Footprint / ABI | License | Pros | Limits & Julang Decision |
| :--- | :--- | :--- | :--- | :--- |
| **Deterministic Grounded Retrieval (`RetrievalOnlyGroundedProvider`)** | ~0 MiB extra binary, pure Java/SQLite, all ABIs + low-RAM | Julang owned | Sub-millisecond, zero hallucination, 100% offline, works on every API 24 device. | No freeform paraphrasing; uses direct grounded excerpts + abstention. **Default baseline (`[AI013]`).** |
| **llama.cpp (`Q4_K_M` ~1.0 GiB GGUF via JNI)** | `arm64-v8a` >= 4 GiB RAM | MIT + Model License (`Qwen 2.5 1.5B`: Apache-2.0) | Strong community Android bindings, mmap weight loading, offline generation. | Requires NDK build + multi-hundred-MB download via W08 pack manager; latency/thermal untested on hardware (`[AI011]`). |
| **MediaPipe LLM Inference (`Gemma 2B INT4` ~1.45 GiB)** | `arm64-v8a` >= 6 GiB RAM | Apache-2.0 SDK + Gemma Terms of Use | Hardware delegate acceleration on modern Snapdragon/Tensor SoCs. | High RAM requirement; excludes budget phones; model redistribution terms require owner review. |

## 2. Concrete Implementation & Honest Hardware Gap

1. `LocalCapabilityEvaluator` gates runtime eligibility (`RETRIEVAL_ONLY`, `SMALL_INT4_CPU`, `STANDARD_INT4_GPU`) based on real device RAM, heap ceiling, low-RAM flag, and `arm64-v8a` support (`[AI012]`).
2. `LocalModelPackCatalog` loads versioned metadata from `app/src/main/assets/rework/ai/model_packs_v1.json` directly into W08 `AssetPackManifest` / `AssetRef` (`SceneType.MODEL_PACK`), reusing the verified W08 download pipeline without duplicating downloader code.
3. No C++/NDK `.so` engine or gigabyte `.gguf` binary is shipped in the base APK (`[PER002]`). Consequently, **`AI011` live on-device token-per-second / thermal / battery benchmarks remain `BLOCKED`** pending physical Android hardware + optional runtime pack hosting.
