---
name: julang-backend-contracts
description: Maintain versioned backend contracts and offline/provider migration seams.
---

# julang-backend-contracts

Use only for the relevant task. Approved master requirements, actual source and package ownership override this skill.

- Inspect current backend and W00 contract version. Define typed errors, auth scope, IDs, pagination, idempotency and safe data mapping.
- Use isolated fixture DB, unique port and test accounts. Validate server-side ownership, cross-account reads/writes and deletion.
- Run contract tests on actual clients and API; record migration dry run/rollback. No production data or private server deployment.
- Submit shared router/schema changes to coordinator; avoid duplicate provider storage or conflicting edits.
