---
name: Julang — Nusantara Canopy Craft Design System
version: "2.0"
brand_anchor: "#009353"
colors:
  brandAnchor: "#009353"
  light:
    canvas: "#F7F5EE"
    surface: "#FFFFFF"
    surfaceElevated: "#F0EDE2"
    ink: "#13241D"
    inkMuted: "#43574E"
    outline: "#C7D0C9"
    primary: "#007A45"
    primaryLip: "#005A32"
    onPrimary: "#FFFFFF"
    primaryContainer: "#D4F3E3"
    onPrimaryContainer: "#073B23"
    accentSaffron: "#9A5B00"
    accentTerracotta: "#B8452A"
    focusRing: "#0F4C81"
  dark:
    canvas: "#0F1714"
    surface: "#17231E"
    surfaceElevated: "#1F2F28"
    ink: "#EDF4F0"
    inkMuted: "#B7C7BE"
    outline: "#344C41"
    primary: "#4CE09B"
    primaryLip: "#22A86B"
    onPrimary: "#042917"
    primaryContainer: "#0F462C"
    onPrimaryContainer: "#C8F5DE"
typography:
  displayFont: "Quicksand Bold"
  bodyFont: "Quicksand Medium"
  h1: "26sp / 700 / lineHeight 32sp"
  h2: "20sp / 700 / lineHeight 26sp"
  title: "17sp / 700 / lineHeight 23sp"
  body: "15sp / 500 / lineHeight 22sp"
  caption: "12.5sp / 600 / lineHeight 18sp"
spacing:
  xs: "4dp"
  sm: "8dp"
  md: "14dp"
  lg: "20dp"
  xl: "28dp"
radii:
  pill: "999dp"
  chip: "24dp"
  card: "20dp"
  button: "16dp"
  thumb: "16dp"
elevation:
  tactileLipDp: "3dp"
  strokeDp: "2dp"
motion:
  pressScale: 0.97
  pressDurationMs: 110
  enterDurationMs: 220
  easing: "cubic-bezier(0.22, 1, 0.36, 1)"
---

# DESIGN.md — Julang Nusantara Canopy Craft

## 1. Overview & Creative Philosophy

Julang is a consumer-grade Indonesian cultural discovery, navigation, community, and learning-through-travel companion inspired by **Duolingo** (primary gold standard for tactile delight and character craft), **Finch** (warm emotional companion bond), **Headspace** (calm cream/forest breathing room and storybook hierarchy), and **Google Maps** (effortless bottom-first one-handed map interactions).

Julang rejects the "functional student prototype" aesthetic (raw programmatic `LinearLayout` stacks of full-width bordered buttons, diagnostic strings, and flat geometric boxes). Every screen must belong to the warm, lush emerald Nusantara visual world introduced by the Julang hornbill startup sequence (`#009353`) and express clear hierarchy, whitespace, tactile affordance, and natural Bahasa Indonesia copy.

## 2. Colors & Theme Polarity

- **Brand Anchor (`#009353`)**: Used across hero scenes, companion badges, and Nusantara landscape motifs. Never slap raw `#009353` behind uncontrasted body text.
- **Warm Natural Canvas (`#F7F5EE` Light / `#0F1714` Dark)**: Gives every screen calm, storybook warmth rather than cold sterile white.
- **Accessible Primary Emerald (`#007A45` Light / `#4CE09B` Dark)**: Meets WCAG AA (`>= 4.5:1`) for action buttons and active category pills, anchored with a darker `primaryLip` (`#005A32`) beneath tactile surfaces.
- **Warm Accents (`#9A5B00` Saffron / `#B8452A` Terracotta)**: Reserved sparingly for star ratings, highlight beacons, temples, and sun motifs — never competing with the single primary CTA per viewport.
- **High Contrast Support**: Distinct Light HC and Dark HC variants (`JulangThemeResolver`) thicken strokes and lock maximum ink legibility.

## 3. Typography & Optical Hierarchy

- **Font Family**: `Quicksand Bold` (`quicksand_bold`) for headings, badges, button labels, and numeric counters; `Quicksand Medium` (`quicksand_medium`) for readable narrative paragraphs and metadata.
- **Scale & Spacing Discipline**: Strictly separate Display Title (`24-26sp`) -> Section Heading (`18-20sp`) -> Card Title (`17sp`) -> Body (`15sp`) -> Caption (`12.5sp`). Never give every row on a screen identical size or bold weight.
- **Sentence Case & Scannability**: Use natural sentence case in warm Bahasa Indonesia. Clamp list descriptions cleanly (`maxLines = 2..3`) with generous internal padding (`16dp`).

## 4. Layout, Grid & Information Architecture

- **XML Layouts + `RecyclerView` Standard**: Feature screens use declarative Android XML layouts under `app/src/main/res/layout/rw_*` paired with `RecyclerView` adapters (`ListAdapter`/`DiffUtil` or clean `RecyclerView.Adapter`) for scrolling feeds and directories — eliminating `removeAllViews()` rebuild jitter and programmatic UI spaghetti.
- **Whitespace First**: Give heroes, search bars, and cards `20dp` outer horizontal margins and clear `12-16dp` vertical breathing room.
- **Progressive Disclosure**: Keep primary surfaces focused on the user's immediate goal. Move source provenance notices, legal attribution details, raw error metadata, and utility actions (`Antrean tertunda`, `Akun diblokir`, `Peninjauan`) into clean contextual bottom dialogs/modals or top-right overflow menus.
- **Bottom-First One-Handed Reachability**: Place primary action buttons, search inputs, and viewpoint steppers within comfortable lower-thumb zones with `>= 48dp` (`56dp` when larger touch targets enabled) touch targets and full `WindowInsetsCompat` (`systemBars | ime`) clearance.

## 5. Elevation, Tactile Depth & Motion

- **Duolingo Tactile Lip (`3dp` bottom lip + `1.5-2dp` outline)**: Primary buttons (`JulangTactileButton`), tactile cards (`rw_discover_card_bg.xml`, `rw_community_card_bg.xml`), and media thumbnails use crisp physical layering (subtle solid outline + weighted bottom lip) instead of muddy grey Gaussian drop shadows.
- **Press & Transition Feel**: Interactive cards apply subtle spring/ease-out scale (`0.98` down -> `1.0` release over `110ms` unless `reducedMotion` is enabled). Never bounce whole views loops repetitively or detach active focus during typing/scrolling.

## 6. Shapes & Organic Geometry

- **Radii Hierarchy**: `999dp` pill status badges -> `24dp` search bars & filter chips -> `20dp` place/community/pack cards -> `16dp` hero buttons & category thumbnails. Sharp 90-degree interactive boxes are prohibited.
- **Organic Silhouette Vectors**: Illustrations (`build_scene.py`, `render_landmark_views.py`, `JulangMascotView`) compose layered contours, curving vegetation, concentric warm halos, and stepped Indonesian architectural profiles (Candi Prambanan, Pura Meru, Candi Borobudur). Zero raw 2-rectangle/1-circle placeholders.

## 7. Components, Mascot Integration & Copy Style

- **Mascot Emotional Involvement**: The live articulated `JulangMascotView` (hornbill character faithful to `julang-color-v27.svg`) participates purposefully during startup flight, empty/guest welcome states, photo analysis feedback (`CURIOUS` -> `THINK` -> `CELEBRATE`), and 3D guide prompts — always respecting `reducedMotion` and `disableDecorativeMotion`.
- **Natural Bahasa Indonesia Microcopy (`Humanizer`)**:
  - Speak directly to the explorer (*"Temukan cerita di balik fotomu"*, *"Belum ada diskusi di sini"*).
  - Never expose internal implementation words (*"ML Kit"*, *"sintetis"*, *"salinan offline"*, *"antrean sinkronisasi"*, *"database"*, *"fixture"*) on consumer cards.

## 8. Do's and Don'ts (Explicit Guardrails)

- **DO**: Frame every place/thread/pack as a clean direct-tap tactile card (`RecyclerView` view holder) with visual hierarchy (thumbnail/avatar + category pill + bold title + concise excerpt + chevron/vote badge).
- **DO**: Replace Android `Spinner` dropdowns with tactile star icon buttons (`rw_design_ic_review_star`) and replace full-width utility button stacks with top-right menu chips and horizontal filter pills.
- **DON'T**: Render `EditText` + 6 stacked full-width buttons vertically on a blank canvas (`ReworkRecognitionFragment` v1 anti-pattern).
- **DON'T**: Add redundant `"Jelajahi <Name>"` or `"Laporkan"` full-width buttons inside every list card when clicking the card opens Detail and secondary actions belong in compact chips/menus.
- **DON'T**: Ship any mock/placeholder rectangle art or developer disclaimers inside ordinary user flows.
