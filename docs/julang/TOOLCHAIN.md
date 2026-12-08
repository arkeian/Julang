# Julang Toolchain, Skills & Verification Manifest

Last verified: 2026-12-08
Host OS: `Linux-7.3.4-200.fc44.x86_64-x86_64-with-glibc2.43`

## 1. Core Host & Android Toolchain

| Tool | Status | Observed Version / Path | Notes / License |
|---|---|---|---|
| Python | Installed | `3.14.10` (`/usr/bin/python3`) | PSF License |
| Git | Installed | `2.56.1` (`/usr/bin/git`) | GPL-2.0 |
| Node.js / npm | Installed | `v22.22.2` / `10.9.7` (`/usr/bin/node`, `/usr/bin/npm`) | MIT; meets Skills CLI `>=22.20` |
| JDK (Temurin) | Installed | `25.0.3+9-LTS` (`/home/fedora/.sdkman/candidates/java/current`) | GPLv2+CE; matches `gradle-daemon-jvm.properties` (`toolchainVersion=25`) |
| Gradle Wrapper | Installed | `9.5.0` (SHA-256 `553c78f50dafcd54d65b9a444649057857469edf836431389695608536d6b746`) | Apache-2.0; invoke with `bash ./gradlew` |
| Android SDK | Installed | `/home/fedora/Android/Sdk` (`platforms/android-37.0`, `build-tools/36.0.0`, `platform-tools`, `emulator`, `system-images/android-37.0` & `37.1`) | Pass `ANDROID_HOME=/home/fedora/Android/Sdk` (no `local.properties` committed) |
| ADB | Installed | `1.0.41` / `36.0.0-13206524` (`/usr/local/sbin/adb`) | Daemon fails in sandbox (`~/.android` read-only); 0 AVDs created |
| ImageMagick | Installed | `/usr/bin/magick`, `/usr/bin/convert` | ImageMagick License; available for icon contact sheet rendering |
| Podman | Installed | `/usr/bin/podman` | Apache-2.0; available for future Fedora rootless container testing |
| Gitleaks | Installed (user-space) | `v8.30.1` (`/home/fedora/.local/bin/gitleaks`, SHA-256 `551f6fc83ea457d62a0d98237cbad105af8d557003051f41f3e7ca7b3f2470eb`) | MIT; verified against official `gitleaks_8.30.1_checksums.txt` |
| `codex` CLI | **MISSING** | Not on PATH | Orchestration runs via Antigravity subagents / manual worktree flow (`[OPS023]`) |
| `sdkmanager` | **MISSING** | Not on PATH | Required SDK platform (`android-37.0`) and `build-tools/36.0.0` already present |
| `emulator` on PATH | **MISSING from PATH** | Present at `$HOME/Android/Sdk/emulator/emulator`; 0 AVDs configured | Emulator tests currently `BLOCKED` until AVD/KVM device setup |
| `inkscape`, `blender`, `ffmpeg` | **MISSING** | Not on PATH | Needed for W02/W08 advanced SVG/3D/video pipelines; ImageMagick handles W01 raster contact sheets |
| `osv-scanner`, `semgrep`, `trivy`, `maestro`, `MobSF`, `zap` | **MISSING** | Not on PATH | Required before W09 `--security` / `--strict` release gates |

## 2. Audited Project-Local Skills (`.agents/skills/`)

Installed using pinned `skills@1.10.1` (MIT, `dist.integrity`: `sha512-1MeCSbmkj2h67upAOckv0Wvo22hjnghhJGp7NeBWkmWe0+1Pmmat5apbNd+RfmzpJZHMyD00Ztk+YojglGS6bQ==`) with `DISABLE_TELEMETRY=1 DO_NOT_TRACK=1` for non-symlink snapshots, plus manual pure-markdown installation (`[T016]`) after auditing all 10 repositories (`skills.py install` refused `addyosmani/agent-skills` and `trailofbits/skills` due to symlinks in their source trees):

- **All executable scripts, shell hooks, and binary launchers were stripped** during audit; `.agents/skills/` contains **76 pure-markdown/reference skill directories**, **0 symlinks**, and **0 executable files**.
- Exact pinned commits & licenses are tracked in `.agents/skills/SKILLS_MANIFEST.json`:
  - `obra/superpowers` (`22f0b463e7a5e579904dd6211a520321035526f7`, MIT) — 9 planning/TDD/debugging/review skills
  - `DietrichGebert/ponytail` (`ebd8654c2c627f721eb8f9c0d1bd4090a29f9e10`, MIT) — 3 simplification/review skills
  - `pbakaus/impeccable` (`9196bd73e0dd7c6b949ace432922ed1fbc1236e8`, Apache-2.0) — `impeccable` markdown guides (external binary launcher excluded)
  - `emilkowalski/skills` (`f2a50de0df80919bea4a498af1c7d2b38bce5ebf`, MIT) — all 21 motion/craft skills (`[T005]`)
  - `android/skills` (`3b5552aefa4cdf0fe5996a002ff4dea7f0e14fe9`, Apache-2.0) — 9 non-Compose Android platform/security/CameraX/AGP9/Play skills
  - `trailofbits/skills` (`149d7b21f4067765b82e67029730b42d228ef4b4`, CC-BY-SA-4.0) — 5 pure-markdown security audit skills (symlinks in `modern-python` excluded; CC-BY-SA-4.0 `LICENSE` retained inside each copied skill folder)
  - `LottieFiles/motion-design-skill` (`d77a9fc8cb371cab1ba5420df5bfd232cd14c9bb`, MIT) — `motion-design`
  - `addyosmani/agent-skills` (`57d90c8b288b6d87787e6451f24af6e095ef4488`, MIT) — 11 engineering/a11y/architecture skills (`.opencode/skills` symlink excluded)
  - `JuliusBrussee/caveman` (`c5fea1e0b4f1a619f1c92f0ca5faa78d746bff97`, Apache-2.0) — 4 concise-communication skills (hooks/binaries excluded)
  - `blader/humanizer` (`a32f24407364c74c812b43c15926d638bee1e072`, MIT) — `humanizer` v4.0.0 for natural Indonesian copy (`[T011]`–`[T012]`)
  - `julang-rework/skills/local/*` — all 12 project-specific Julang skills

## 3. Reproducible Build & Verification Commands
```bash
export ANDROID_HOME=/home/fedora/Android/Sdk
bash ./gradlew :app:assembleDebug :app:lintDebug :app:testDebugUnitTest --console=plain
python3 julang-rework/tools/traceability.py report
gitleaks git --redact --no-banner
```
