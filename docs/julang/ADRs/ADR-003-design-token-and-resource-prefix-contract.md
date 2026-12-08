# ADR-003: Design Token Contract, Resource Prefixes & Contrast Policy

- **Status**: Accepted (W00, consumed by W01–W08)
- **Requirements**: `[D004]`–`[D007]`, `[AX005]`–`[AX008]`, `contracts/PROTOCOL.md`

## Context
Baseline resources (`colors.xml`, `themes.xml`) define unprefixed names (`bg`, `surface`, `primary`) and use `#165B57` instead of the owner-mandated `#009353` brand anchor (`[D005]`). Parallel packages risk resource name collisions or mixing light surfaces into dark themes (`[D007]`).

## Decision
1. **Resource Prefix Convention**:
   - All shared design system resources in W01 use `rw_design_*`.
   - All feature resources use `rw_<feature>_*` (`rw_settings_`, `rw_mascot_`, `rw_startup_`, `rw_auth_`, `rw_map_`, `rw_weather_`, `rw_places_`, `rw_discover_`, `rw_reviews_`, `rw_community_`, `rw_ai_`, `rw_landmarks_`, `rw_downloads_`).
   - Legacy unprefixed resources stay untouched for baseline `MainActivity` until W09 integration removes/migrates them.
2. **Brand Anchor vs Action Contrast**:
   - `#009353` is locked as the environmental/brand anchor (`DesignTokenContract.BRAND_ANCHOR_HEX = 0xFF009353`). Because `#009353` with pure white `#FFFFFF` yields ~3.92:1 contrast (below WCAG AA 4.5:1 for normal text), normal-text primary action buttons in Light theme MUST use a contrast-safe deepened green (e.g. `#007A45` -> 5.37:1), and Dark / High-Contrast variants use dedicated semantic tokens verified via `DesignTokenContract.ContrastMath`.
3. **Theme Variants**: Support `LIGHT`, `DARK`, `HIGH_CONTRAST_LIGHT`, and `HIGH_CONTRAST_DARK`.

## Rejected Alternatives
- **Using `#009353` directly behind white small body text**: Rejected because it fails WCAG AA 4.5:1 (`[D005]`, `[AX008]`).

## Reopen Conditions
- W01 visual QA on real devices requires adjusting specific surface/action contrast stops while preserving `>= 4.5:1` normal / `>= 3.0:1` large text.
