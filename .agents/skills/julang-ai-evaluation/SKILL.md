---
name: julang-ai-evaluation
description: Evaluate grounded Indonesian retrieval and optional local inference safely.
---

# julang-ai-evaluation

Use only for the relevant task. Approved master requirements, actual source and package ownership override this skill.

- Create synthetic labeled query/answer/source fixtures including stale information, no answer, prompt injection, deleted/private sources and account isolation.
- Evaluate deterministic retrieval and citation links before generation; calculate recall/precision and groundedness from labels.
- Benchmark actual model on representative device: latency/RAM/thermal, language quality/license, missing model and fallback.
- Never disclose private sources or perform autonomous write actions. Record real results and limitations, not invented accuracy scores.
