---
name: julang-security-gates
description: Map security requirements to local executable checks and independent review.
---

# julang-security-gates

Use only for the relevant task. Approved master requirements, actual source and package ownership override this skill.

- Read SEC/REL and actual threat boundaries. Verify current NIST SSDF, MASVS/MASTG, ASVS/API, CERT Java and GenAI controls.
- Run real Gitleaks, lint, dependency analysis and selected local APK/API scanners against authorized local targets only. Record versions, command, finding, triage and retest.
- Test authz across accounts, token/config failure, media/archive validation, backups/log redaction, injection and AI source filtering.
- Never suppress evidence or infer certification. Critical/high-risk findings require remediation or formal applicable exception; report blocked tests explicitly.
