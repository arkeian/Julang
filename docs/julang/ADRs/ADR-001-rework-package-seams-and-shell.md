# ADR-001: Rework Package Seams, Native Stack & Incremental Shell

- **Status**: Accepted (W00)
- **Requirements**: `[M015]`, `[M016]`, `[A001]`–`[A003]`, `[B024]`, `[P002]`–`[P007]`, `[D014]`

## Context
Baseline Julang uses Java 11, XML Views, Material 3 (`1.14.0`), `AppCompatActivity`, and 5 `Fragment` tabs under `com.example.julang`. Parallel rework packages (W01–W08) have strict disjoint ownership in `contracts/packages.json` and must compile independently without modifying `MainActivity.java` or `AndroidManifest.xml` concurrently.

## Decision
1. **Stack**: Stay strictly on **Java 11 + XML Views + Material 3** (`minSdk 24`, `compileSdk/targetSdk 37`). No Kotlin, Compose, Flutter, React, or WebView conversion.
2. **Application ID**: Preserve `com.example.julang` during W00–W08; defer permanent Play `applicationId` selection to owner decision before W09 release (`[B024]`).
3. **Package Seams**:
   - `com.example.julang.rework.core.contracts` and `.fixtures` hold frozen W00 contracts and synthetic fixtures.
   - `com.example.julang.rework.shell` provides `ReworkTab` (`MAP`, `DISCOVER`, `AI`, `COMMUNITY`, `SETTINGS`), `ReworkDeepLink`, and `FeatureRegistry` (registration points for fragment factories, settings adapters, and theme/pref resolvers, with explicit development-only placeholder descriptions when a feature is not yet mounted).
   - Feature packages implement screens under `com.example.julang.rework.<feature>` and submit `INTEGRATION_REQUEST.md` for coordinator/W09 wiring into `MainActivity` and `AndroidManifest.xml`.
4. **Module Structure**: Keep a single `:app` Android module with clear Java package seams rather than multi-module Gradle splitting, avoiding Gradle configuration overhead and concurrent `settings.gradle.kts` edits (`[A003]`, `W00.md`).

## Rejected Alternatives
- **Immediate rewrite of `MainActivity.java` in W00**: Rejected because W01–W07 screens do not yet exist and premature replacement would break baseline app functionality (`[P002]`, `W00.md`).
- **Ten separate Gradle subprojects**: Rejected as speculative abstraction (`[A003]`, `[Q002]`).

## Reopen Conditions
- Owner selects final public `applicationId` or approves multi-module split for Play Dynamic Feature / Asset Delivery in W08/W09.
