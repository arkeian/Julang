---
name: julang-regression-review
description: Independently review changed behavior, scope, test quality and risk.
---

# julang-regression-review

Use only for the relevant task. Approved master requirements, actual source and package ownership override this skill.

- Compare sealed diff against recorded base and feature parity matrix. Verify changed/removed behavior, tests and evidence.
- Look for overengineering and code slop while preserving validation, lifecycle, accessibility, fallbacks and tests.
- Run relevant tests where permitted, report actual failures/blocked evidence and severity; review exact commit only.
- Re-review any subsequent changes; never accept a mere successful command exit as semantic completion.
