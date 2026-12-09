---
name: Julang — Restrained Nusantara Craft Design System
version: "3.0"
brand_anchor: "#009353"
colors:
  brandAnchor: "#009353"
  light:
    canvas: "#F8F9FB"
    surface: "#FFFFFF"
    surfaceElevated: "#F0F2F6"
    ink: "#161B22"
    inkMuted: "#525D6E"
    outline: "#D8DEE9"
    primary: "#0B7D4B"
    primaryLip: "#085C37"
    onPrimary: "#FFFFFF"
    primaryContainer: "#E5F4EC"
    onPrimaryContainer: "#074228"
    accentAmber: "#9A5B00"
    accentCoral: "#C02A34"
    accentIndigo: "#245EA6"
    focusRing: "#1E56A0"
  dark:
    canvas: "#111318"
    surface: "#191C23"
    surfaceElevated: "#232833"
    ink: "#ECEFF4"
    inkMuted: "#9BA5B7"
    outline: "#2D3340"
    primary: "#34B879"
    primaryLip: "#228B5B"
    onPrimary: "#061E13"
    primaryContainer: "#1A3128"
    onPrimaryContainer: "#AEE8CA"
    accentAmber: "#E5A93C"
    accentCoral: "#F27983"
    accentIndigo: "#79B0EB"
    focusRing: "#79B0EB"
typography:
  displayFont: "Quicksand Bold (headers and splash only)"
  bodyFont: "System Sans (Roboto / Inter sans-serif)"
  h1: "24sp / Quicksand Bold / lineSpacingMultiplier 1.25"
  h2: "18sp / sans-serif-medium / lineSpacingMultiplier 1.3"
  title: "16sp / sans-serif-medium / lineSpacingMultiplier 1.3"
  body: "15sp / sans-serif / lineSpacingMultiplier 1.35"
  caption: "12.5sp / sans-serif-medium / lineSpacingMultiplier 1.3"
spacing:
  xs: "4dp"
  sm: "8dp"
  md: "12dp"
  lg: "16dp"
  xl: "24dp"
  xxl: "32dp"
radii:
  chip: "8dp"
  button: "12dp"
  input: "12dp"
  card: "16dp"
  pill: "999dp (tiny circular icon buttons & badges only)"
elevation:
  tactileLipDp: "2dp"
  strokeDp: "1dp (2dp High Contrast)"
motion:
  pressScale: 0.97
  pressDurationMs: 120
  enterDurationMs: 220
  easing: "cubic-bezier(0.23, 1, 0.32, 1)"
---

# DESIGN.md — Julang Restrained Nusantara Craft (v3.0)

## 1. Visual Restraint & Brand Harmony

Julang uses a **neutral blue-slate grayscale foundation (~90% of screen area)** so cultural landmark photography and the warm amber/coral/indigo Julang hornbill stand out naturally without green color fatigue:
- **Brand Anchor (`#009353`)** lives in the W02 hornbill canopy loading screen and app icon.
- **Primary Emerald Accent (`#0B7D4B` Light / desaturated `#34B879` Dark)** is restricted to **≤10% of any viewport**: the single primary CTA per screen and the active selection indicator.
- **Multi-Hue Plumage Accents**: Amber (`#9A5B00` / `#E5A93C`) for ratings and Candi tags, Coral (`#C02A34` / `#F27983`) for errors, favorites, and alerts, and Slate-Indigo (`#245EA6` / `#79B0EB`) for routes, weather, and info triggers.
- **Eye-Safe Dark Mode**: Uses cool neutral slate tonal layers (`#111318` → `#191C23` → `#232833`) rather than green-tinted black or neon mint borders.

## 2. Geometry, 8pt Grid & Typography

- **Concentric Radii**: `R_inner = R_outer - padding`. Cards use `16dp` corners, inner buttons/inputs/thumbnails use `12dp` (`clipToOutline = true` enforced on all images), and compact chips use `8dp`.
- **Gap Discipline**: Every adjacent pill, tab, or button has at least an `8dp` gap. Bottom navigation highlights **only the active tab** with a subtle pill container.
- **Minimalist Iconography**: Universal actions (`←` back, `⋮` overflow, `✕` close, `?` help, bookmark, send, `+` compose) render as clean `48×48dp` icon buttons (`24dp` 1.8dp-stroke vectors) instead of bordered text pills.
- **Typography**: `Quicksand Bold` is reserved for display titles; body copy, forms, settings, and map telemetry use crisp `sans-serif` / `sans-serif-medium` with dynamic `lineSpacingMultiplier = 1.3` (zero fixed `lineHeight` that clips at 200% font scale).

## 3. Progressive Disclosure & Consumer Voice

- Never expose sprint identifiers, backend URLs, model names, coordinate-rounding formulas, or compliance walls in primary screens.
- Move privacy explanations, license attributions, and community rules behind a compact **`?` / `ⓘ`** icon button.
- Replace stock Android `Toast` popups with themed Material 3 `Snackbar` feedback (`JulangFeedback`).
