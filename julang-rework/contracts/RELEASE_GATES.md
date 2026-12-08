# Final evidence gates

These are hard gates unless marked provisional. No numerical average can offset a critical defect. W09 maintains actual requirement-to-test traceability and validates all owner-approved requirements. A passing `verify.py` is a smoke/tool gate only.

| Gate | Evidence needed |
|---|---|
| Build | actual debug and release candidate build, lint, unit and backend suite, version lock/SBOM |
| Function | all mandatory critical journeys, offline/reconnect, permissions, process death, migration, cross-feature deep links |
| Identity | real configured Google sign-in (owner approval needed), lifecycle, token validation, account isolation/deletion; no fake release auth |
| Security | NIST SSDF mapping; MASVS/MASTG, backend ASVS/API, CERT, GenAI control-to-test evidence; no critical or unresolved high-risk issues unless explicitly permitted for high-risk exceptions; no leaks |
| Accessibility | 48dp minimum targets, contrast ≥4.5:1 normal/3:1 large, text scaling up to 200% supported, TalkBack/Switch Access, one-hand, no essential color-only/motion-only controls |
| Design | actual screenshot set (light/dark/high contrast, multiple widths, font scale, keyboard), independent Duolingo craft rubric and optical alignment review |
| Mascot | real rig/source, opening parallax and state-driven companion preview, interruption/reduced-motion/device measurements |
| 3D/download | rendered scene/viewpoint prototype, provenance, integrity, cancel/resume, missing/corrupt/offline/low-memory fallback |
| AI | Indonesian evaluation, retrieval/citation correctness, no-answer, authorization/prompt injection tests, local model benchmark and deterministic fallback |
| Performance | measured baseline and target budgets on representative devices; jank/startup/memory/battery/thermal; provisional core branch coverage target 80% with justified exclusions |
| Rights/policy | current Play policies, privacy/UGC/deletion, source asset rights, attribution, notices, provider terms; owner confirmation |
| Deployment | approved separate signing/publication gate; secure config, rollback, migration and future-server plan; no public deploy by automation |

Missing external credentials, hardware or human feedback = BLOCKED, not PASS. Keep draft release candidate local until owner authorizes. Record current versions and test dates.
