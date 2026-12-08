---
name: julang-visual-qa
description: Evaluate actual native screenshots and motion against Duolingo-level craftsmanship.
---

# julang-visual-qa

Use only for the relevant task. Approved master requirements, actual source and package ownership override this skill.

- Capture actual emulator/physical screen via ADB or authorized UI automation, not generated mockup. Use test data, redact private information.
- Check light/dark/high contrast, screen width, density, font scale, keyboard/insets, focus, reach, empty/error/loading states. Measure spacing, alignment and optical balance.
- Compare to approved tokens and original Duolingo-inspired design rubric; record defects with screenshot path and reproduction. Fix in owned scope and recapture.
- Review animations with real playback and interruption; distinguish visual QA from automated build success.
