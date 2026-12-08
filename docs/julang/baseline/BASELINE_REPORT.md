# Julang Baseline Build & Test Report (`[B010]`)

- **Date**: 2026-12-08
- **Git Baseline**: `main` (`e61fdd0`) / `julang/rework-integration` (`81dcff4`, prior to any app code modifications)
- **Environment**:
  - OS: Fedora Linux (`7.3.4-200.fc44.x86_64`)
  - JDK: OpenJDK Temurin `25.0.3+9-LTS` (`JAVA_HOME=/home/fedora/.sdkman/candidates/java/current`)
  - Gradle / AGP: Gradle `9.5.0` / AGP `9.3.3` / `compileSdk=37`, `targetSdk=37`, `minSdk=24`
  - `ANDROID_HOME=/home/fedora/Android/Sdk`
- **Command**:
  ```bash
  ANDROID_HOME=/home/fedora/Android/Sdk bash ./gradlew :app:assembleDebug :app:lintDebug :app:testDebugUnitTest --console=plain
  ```
- **Exit Code**: `0` (`BUILD SUCCESSFUL in 2m 12s`, 52 actionable tasks executed)
- **Private Log**: `.git/julang-orchestrator/baseline-gradle.log`
- **Artifacts & Results**:
  - `:app:assembleDebug`: **PASS** (`app/build/outputs/apk/debug/app-debug.apk`, 106,213,854 bytes)
  - `:app:testDebugUnitTest`: **PASS** (5/5 tests passed, 0 skipped, 0 failed):
    - `com.example.julang.data.WeatherCodesTest`: 2 tests, 0 failures, 0 errors, 0 skipped
    - `com.example.julang.util.GeoUtilsTest`: 3 tests, 0 failures, 0 errors, 0 skipped
  - `:app:lintDebug`: **PASS** (0 fatal lint errors; SARIF reports 391 non-fatal lint notices/warnings in baseline code)
  - Emulator / device screenshots (`[B011]`): **BLOCKED** — 0 AVDs configured, no connected physical device, `adb` daemon blocked in sandbox (`~/.android` read-only).
  - Secret scan (`gitleaks dir` on source tree without `app/build/`): **PASS** (0 leaks across 3.24 MB). Post-build `gitleaks dir` produces 2 false-positive matches inside third-party ML Kit binary `app/build/intermediates/assets/debug/mergeDebugAssets/mlkit_label_default_model/mobile_ica_8bit_with_metadata_tflite`.
