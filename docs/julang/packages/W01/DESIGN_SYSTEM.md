# Julang Design System — Nusantara Canopy Craft (W01)

Requirements: `[D001]`–`[D024]`, `[I001]`–`[I018]`, `[AX005]`–`[AX008]`

## 1. Visual Concept Exploration (`[D003]`)

Before selecting the design direction, three distinct native directions were evaluated against Duolingo's product-design philosophy (character-led warmth, unmistakable hierarchy, tactile affordances, restraint, accessible contrast, and zero generic card slop):

1. **Direction A — Editorial Heritage Atlas**: Serif/high-contrast museum typography, muted sepia paper, flat hairline borders. *Rejected*: feels passive and encyclopedic rather than welcoming/exploratory on small mobile screens under outdoor sunlight.
2. **Direction B — Neon Cyber-Explorer**: Dark-first gradient cards, glassmorphism overlays, saturated cyan/emerald glows. *Rejected*: poor outdoor daylight legibility, high glare, violates `[D011]` anti-slop ban on gradient/card piles, and clashes with `#009353` natural forest warmth.
3. **Direction C — Nusantara Canopy Craft (Selected)**: Warm limestone-parchment daylight canvas (`#F7F5EE`), deep rainforest canopy dark mode (`#0F1714`), `#009353` environmental/mascot anchor paired with contrast-safe tactile greens (`#007A45` light / `#4CE09B` dark), 3dp bottom-lipped tactile action buttons (`JulangTactileButton`), crisp 1dp–2dp outlines (never stacked shadows + borders), Quicksand rounded warmth, and unified outlined/filled vector iconography.

## 2. Transferable Principles from Benchmark Study (`[D002]`, `[R015]`)
- **Duolingo** (official design case studies & product engineering): tactile depth on primary actions, forgiving plain-language error/empty states (`JulangStateView`), clear single primary CTA per view, and restrained expressive motion that yields immediately to reduced-motion settings.
- **Organic Maps / OsmAnd** (open-source Android mapping): bottom-first thumb reachability, unambiguous high-contrast map controls, grouped settings with explicit system-default vs user-override transparency, and zero-clutter navigation states.
- **AntennaPod / Thunderbird Android** (open-source native XML/M3 settings): predictable categorized preference lists, instant search filtering, accessible headings (`accessibilityHeading`), and real hardware/permission diagnostics.

## 3. Semantic Color Tokens & Contrast Verification (`[D005]`–`[D007]`)

| Semantic Token | Light | Dark | HC Light | HC Dark | Contrast Rule |
|---|---|---|---|---|---|
| `brand_anchor` | `#009353` | `#009353` | `#009353` | `#009353` | Environmental/hero anchor only; not for small white text |
| `canvas` | `#F7F5EE` | `#0F1714` | `#FFFFFF` | `#080D0B` | Primary screen background |
| `surface` | `#FFFFFF` | `#17231E` | `#FFFFFF` | `#101915` | Card/sheet background; zero light-in-dark leaks |
| `ink` | `#13241D` | `#EDF4F0` | `#0D1512` | `#FFFFFF` | `>= 14.5:1` on canvas |
| `ink_muted` | `#43574E` | `#A8BDB3` | `#1E2E27` | `#DCE8E2` | `>= 7.0:1` on canvas |
| `primary` | `#007A45` | `#4CE09B` | `#005C33` | `#6BF2B3` | Interactive fill (`5.37:1` light, `11.1:1` dark, `7.9:1`+ HC) |
| `primary_lip` | `#005A32` | `#22A86B` | `#003D22` | `#33C784` | 3dp tactile bottom edge |
| `on_primary` | `#FFFFFF` | `#002916` | `#FFFFFF` | `#080D0B` | Action text/icon ink |
| `outline` | `#C7D0C9` | `#2F453C` | `#1A2B24` | `#9CC4B1` | 1dp normal / 2dp high-contrast |
| `warning` / `on` | `#8F5300` / `#FFFFFF` | `#F7B955` / `#2B1800` | `#734200` / `#FFFFFF` | `#FFD180` / `#080D0B` | `>= 5.8:1` |
| `error` / `on` | `#B42318` / `#FFFFFF` | `#FF9E94` / `#3D0502` | `#8C160D` / `#FFFFFF` | `#FFB4AC` / `#080D0B` | `>= 5.9:1` |

## 4. Icon System (`assets/design/icons/`)
- 31 original 24x24 SVGs (`2dp` padding, `1.8` stroke, round cap/join) in `assets/design/icons/src/`, compiled losslessly to `app/src/main/res/drawable/rw_design_ic_*.xml`.
- All 5 primary tabs (`Peta`, `Jelajah`, `AI`, `Diskusi`, `Pengaturan`) have distinct outlined (inactive) and filled (active) variants + accessible TalkBack labels.
- Visual contact sheets (`previews/icons_{light,dark,hc_light,hc_dark}.png`) inspected directly at 48dp and 24dp; zero emoji controls.

## 5. Integration Guide for W02–W08
- Consume `JulangTokens.forVariant(...)` via `JulangThemeResolver.resolve(context, preferencesSnapshot)` and XML attributes `?attr/rw_design_*`.
- Use `JulangTactileButton`, `JulangStateView`, and `JulangBottomNavShellView` rather than duplicating custom buttons or error views.
- Bind `AccessibilityEffectApplier` in feature fragments to respect text scaling (100%–200%), handedness (`RIGHT`/`LEFT`), reduced motion, and >= 48dp / 56dp touch targets.
