---
name: julang-icon-design
description: Create and validate original Julang SVG and Android vector icons.
---

# julang-icon-design

Use only for the relevant task. Approved master requirements, actual source and package ownership override this skill.

- Read the design tokens and I-series requirements; use Lucide/Tabler only as lawfully referenced examples. Create originals on consistent viewBox, optical center, cap/join and stroke/fill grid.
- Make map square/pin, binoculars, discussion, gear and sparkle AI variants before other controls. No emoji. Test active/disabled/focus variants and accessible labels.
- Save editable SVG and generated VectorDrawable separately; run `python julang-rework/tools/svg_check.py <new-svg-dir>`. Render contact sheets using verified local Inkscape or another SVG renderer; inspect actual glyphs at 24dp and actual button sizes.
- Compare light/dark/high contrast screenshots. Record rights and source commands. Fail if conversion loses paths or shapes, touch targets or screen-reader semantics. Basic SVG validation is not visual QA.
