# Shared change request — W01 Integration into Shell & Manifest
- **Package and requirement IDs**: W01 (`[D014]`, `[D016]`, `[AX003]`, `[AX027]`)
- **Exact shared paths and proposed patch**:
  1. `app/src/main/java/com/example/julang/MainActivity.java`: Register `SettingsFragment` (under `ReworkTab.SETTINGS`, `"Pengaturan"`) and `JulangComponentShowcaseFragment` / `JulangBottomNavShellView` via W00's `FeatureRegistry`, and apply `AccessibilityEffectApplier.applyAppThemeMode(...)` on launch when switching from legacy 5 tabs (`Tentang`) to the target 5 tabs (`Peta`, `Jelajah`, `AI`, `Diskusi`, `Pengaturan`).
  2. `app/src/main/res/layout/activity_main.xml` & `app/src/main/res/menu/bottom_nav.xml`: Replace legacy `BottomNavigationView` menu with `JulangBottomNavShellView` (or wire `rw_design_ic_nav_*` icons) once W04/W05/W06/W07 feature fragments are ready in W09.
  3. `app/src/main/java/com/example/julang/JulangApplication.java`: Expose singleton `JulangPreferencesStore.create(this, "guest_local")` bound to `FeatureRegistry.setPreferencesStore(...)` so W02–W08 observe shared preferences live.
- **Why existing contract/seam cannot support it**: `MainActivity.java`, `JulangApplication.java`, and `activity_main.xml` are shared shell files outside W01's owned paths in `contracts/packages.json`.
- **Compatibility / consumers affected**: Preserves legacy `MainActivity` (`AboutFragment`, `WeatherFragment`) until W09 replaces the shell cleanly without breaking W02–W08 parallel branches.
- **Security, accessibility, build and performance effects**: Uses `RwDesign_Theme` and `AccessibilityEffectApplier`; zero new permissions or dependencies added.
- **Test / migration / rollback**: Existing `AppPrefs` keys (`last_place`, `location_asked`) remain untouched; `JulangPreferencesStore` uses separate `rw_settings_device` / `rw_settings_account_*` files. Rollback reverts the `FeatureRegistry` / `JulangBottomNavShellView` wiring commit.
- **Coordinator decision and resulting commit**: Pending W09 whole-shell wiring (after W02–W08 feature integration).
- **Affected reviews to invalidate**: None until applied on integration branch.
