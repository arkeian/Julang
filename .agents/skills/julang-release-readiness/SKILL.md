---
name: julang-release-readiness
description: Verify release candidate, policy, asset rights and approval packet.
---

# julang-release-readiness

Use only for the relevant task. Approved master requirements, actual source and package ownership override this skill.

- Read REL/END and release gates. Run strict local tool checks and actual cross-feature/manual/device tests; verify current Play rules and rights.
- Inspect release artifact for debug auth, fake fixture data, secrets and unsafe network exceptions; gather SBOM/attribution and reproducibility.
- Link every mandatory requirement to evidence; critical defects block, missing external credentials/hardware remain blocked.
- Prepare owner approval packet and rollback plan; no production signing/upload/publication without approval.
