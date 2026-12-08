# Shared change request — W02 Mascot, Startup Scene & Floating Companion Wiring

- **Package and requirement IDs**: W02 (`[C015]`, `[L001]`, `[L008]`, `[L013]`, `[L019]`)
- **Exact shared paths and proposed patch**:
  1. `gradle/libs.versions.toml` & `app/build.gradle.kts`: Add `androidx.core:core-splashscreen:1.0.1` (optional system splash theme compatibility for Android 12+ `[L001]`).
  2. `app/src/main/java/com/example/julang/SplashActivity.java` & `MainActivity.java`:
     - Replace `handler.postDelayed(this::lanjut, 1300)` artificial delay in `SplashActivity` with immediate hosting/transition to `StartupLoadingFragment` driven by real `StartupCoordinator` tasks (`[L008]`).
     - Overlay `JulangCompanionView` in the rework navigation shell above the bottom nav / map search zone (hidden cleanly when `ReworkTab.AI` or `NavigationSessionController` active navigation or keyboard/dialogs are visible `[L017]`–`[L018]`).
     - Connect `CompanionAiSessionBridge` to `MainActivity`'s tab switcher (`ReworkTab.AI`) so tapping the floating companion opens the exact same W07 AI conversation state as the center tab (`[L019]`).
     - Forward semantic `MascotEvent` cues from W03 onboarding, W05 place discovery, W06 discussion posting/reviews, and W07 AI streaming to the shared `MascotStateMachine` (`[C015]`).
- **Why existing contract/seam cannot support it**: `app/build.gradle.kts`, `SplashActivity.java`, and `MainActivity.java` are shared files outside W02's `owned` paths in `contracts/packages.json`.
- **Compatibility / consumers affected**: Existing legacy `SplashActivity` and `MainActivity` continue compiling and running unchanged until coordinator/W09 wires these routes.
- **Security, accessibility, build and performance effects**: Zero external runtime assets downloaded; zero background location/telemetry; zero per-frame allocations inside Canvas `onDraw`; reduced motion & offscreen stops `ValueAnimator` immediately.
- **Test / migration / rollback**: `StartupLoadingFragment` and `JulangCompanionView` are additive and isolated under `rework/{mascot,startup}`; rollback unregisters the overlay and reverts `SplashActivity`.
- **Coordinator decision and resulting commit**: Pending coordinator verification & W09 whole-shell wiring.
- **Affected reviews to invalidate**: None until applied on integration branch.
