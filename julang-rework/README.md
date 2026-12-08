# Julang full rework — multi-agent execution kit

**Start here.** This is a specification, prompt and orchestration kit, not the rewritten application. It assumes Codex CLI or an equivalent agent already available; no additional MCPs or skill service accounts are needed. Codex itself may require your existing login/entitlement. Never bypass sandbox/approval policy. Illustrations discussed earlier are rough composition references only, not finished assets or pixel-perfect targets.

## Start in an existing Git checkout

1. Extract `julang-rework/` into the root of your actual Julang repository (do not replace the app with this kit). If you only have the source ZIP, extract it into a new directory, initialize Git, review `.gitignore`, and commit the clean original first. Do not accidentally commit credentials or the old archive.
2. Place the three original input files in a private directory **outside** the repository, and set `JULANG_INPUTS` to its absolute path. For example `export JULANG_INPUTS="$HOME/julang-inputs"` (PowerShell: `$env:JULANG_INPUTS = "$HOME/julang-inputs"`). The kit's inventory contains original SHA-256 values; `doctor` verifies them. The original mascot must be available before generating assets.
3. Read `MASTER_PROMPT.md` once; give `prompts/COORDINATOR.md` to the lead agent. Commit the kit (excluding `inputs/` and any secrets). Existing `AGENTS.md` must be preserved/merged; use `templates/AGENTS.md` as a proposal, not a blind overwrite.
4. From repo root, run `python3 julang-rework/tools/manage.py doctor` and `python3 julang-rework/tools/manage.py plan`. Python 3.10+, Git, Node/npm, a compatible JDK/Android SDK, and Codex CLI are prerequisites for the full path. Windows users may use `py -3` instead of `python3`; the test runner understands `gradlew.bat`. WSL device integration needs configuration; use native Android tooling if appropriate.
5. Let the coordinator run the bootstrap and package commands. `doctor` is read-only. `skills.py fetch` fetches public repos into Git-private state for review; `skills.py install --approve-reviewed` installs only reviewed pinned snapshots using a pinned Skills CLI version. Review manifest before running executable code. Confirm the installed project skills are available in each worktree: commit only redistribution-authorized skill files/lock data, or install reviewed snapshots per worktree (do not commit ignored local caches or private absolute paths). `toolchain.py` probes and prints install commands; `--install-android --approve-install` uses existing sdkmanager and explicit package list. Other tools are proposed/installable by the agent using official package managers, not blindly downloaded binaries.
6. Use a dedicated clean integration branch (e.g. `git switch -c julang/rework-integration`), never your production branch. Worktree operations refuse dirty integration state. Run `manage.py init` on it. The source inputs stay outside worktrees. The coordinator owns shared paths, contracts and merge order.
7. `manage.py ready` lists dependency-ready packages. `manage.py prepare W00` creates an isolated branch/worktree. `manage.py run W00` launches Codex noninteractively if supported; `manage.py run-ready --jobs 2` prepares and launches a bounded wave. `manage.py cycle --jobs 2` additionally seals and independently reviews that wave; the coordinator still inspects evidence before integrating. Agents must not commit or merge on their own. Logs stay in Git-private state; avoid sensitive output. Manual alternative: open the printed worktree in Codex, give its package prompt plus the master, then run `seal`.
8. `manage.py seal W00` validates owned paths, runs the baseline test runner, commits the worktree changes (no empty commits), and records the exact head. `manage.py review W00` starts a fresh read-only Codex review; or `record-review` imports a separately produced review. Review must name the exact commit, include the literal `VERDICT: PASS` line, and describe evidence. A review is not a substitute for testing. `manage.py integrate W00` merges only a sealed, reviewed commit on the integration branch and runs build/lint/unit smoke checks again before committing. It will stop and leave an uncommitted merge if conflicts or failures occur. Resolve/abort under coordinator supervision; never mark a failed merge as success. `manage.py status` shows state.
9. Continue waves; use `manage.py run-ready --jobs 2` only after previous dependency packages are integrated. Agents can prepare independent branches at the same time, but merging, shared Gradle wiring, emulator access and release signing are serialized. A sealed branch cannot be silently modified. If a review fails, `manage.py reopen Wxx` invalidates seal/review and lets the agent fix it; integrate only after a fresh seal/review.
10. W09 independently audits the integrated whole. `python3 julang-rework/tools/verify.py --strict --device --security --backend` is an example final local gate, not a substitute for all required human/device/Play checks. Missing tools, credentials, evidence or devices are reported, never marked pass. Review release packet before any production deployment or signing.

## Commands and control

```sh
python3 julang-rework/tools/manage.py --help
python3 julang-rework/tools/toolchain.py
python3 julang-rework/tools/skills.py --help
python3 julang-rework/tools/verify.py --help
python3 julang-rework/tools/manage.py plan
```

The coordinator may execute routine reversible tasks without asking at each step, including builds, local test runs, local fixture generation, creating branches and writing reports. It must ask before paid resources, external account setup, secret entry, OS-level privilege changes, destructive actions, third-party uploads, public deployments, signing/publication, or changing a hard product constraint. No auto-deployment, no sudo, no unsafe sandbox override. The kit does not schedule agents in the background or supply a Codex account. The launcher is a local foreground process; if stopped, rerun it after inspecting state.

## Package map

| ID | Scope | Depends on |
|---|---|---|
| W00 | Baseline, contracts, build, module seams and shared shell | — |
| W01 | Design system, SVG icons, settings/accessibility | W00 |
| W02 | Bird rig, animation, loading and mascot integration | W00, W01 |
| W03 | Accounts, backend core, future server foundation | W00 |
| W04 | Map, navigation, weather, sensors | W00, W01 |
| W05 | Canonical places, discovery, reviews and photos | W00, W01, W03 |
| W06 | Forum migration, moderation, place links | W00, W01, W03 |
| W07 | AI, retrieval, local inference, companion UI | W00, W01, W02, W05, W06 |
| W08 | Prerendered landmark pipeline and downloads | W00 |
| W09 | Whole-product integration, security, QA, Play release | W00–W08 |

W08 can work against synthetic fixture assets and stable contracts early; W03 and W01 can work concurrently. W04 and W05/W06/W02 can overlap once their gates are ready. W07 must not invent forum/directory interfaces. W09 can advise and define test cases early but its implementation/release branch comes last. Parallelism is bounded (start with two agents) because builds, RAM, emulator and context limits are real.

## What's inside

- `MASTER_PROMPT.md`: long product constitution; read relevant sections, never lose requirements.
- `prompts/`: coordinator and ten executable package briefs plus independent review prompt.
- `contracts/`: ownership/dependency manifest, interface proposals, merge and release gates.
- `templates/`: living SRS, research record, ADR, progress/handoff, approval and test evidence.
- `skills/`: project-local skill templates and reviewed dependency manifest. They are authored instructions, not magic capability or preinstalled skills.
- `tools/`: local automation scripts with conservative defaults; run `selftest.py` for kit-level checks.
- `research/`: verified archive inventory, observed risks and reference register. Prior research findings are not the same as fresh verification; refresh policy/API details before use.

## Verification limits

This kit has not built Julang or executed Codex, installed Android SDKs, installed third-party skills, provisioned accounts or validated a real device. Local script self-tests cover orchestration mechanics, not app readiness. W00 must reconcile proposed paths with actual source and record changes in the manifest before launching other agents. If a source archive is missing, stop affected migration/assets tasks; do not substitute fabricated originals. A complete rework is many iterations, not a guarantee that one unattended run can safely release an app.

## Backend dependencies across isolated worktrees

Each worktree and the integration checkout need their own reviewed dependency install. `toolchain.py --install-backend --approve-install` runs `npm ci` from that checkout. Alternatively set `JULANG_APPROVE_NPM_CI=1` for a single `seal`/`integrate` invocation only after the coordinator reviews the exact package lockfile and lifecycle scripts; the smoke runner installs if node_modules is absent. Never use this switch for unreviewed code. The SDK installer takes explicit `--sdk-package` values and does not auto-accept licenses.

## Optional bootstrap shortcut

```sh
python3 julang-rework/tools/bootstrap.py inspect
python3 julang-rework/tools/bootstrap.py fetch-skills
# Coordinator reviews exact snapshots, skill selection and CLI package before next step.
python3 julang-rework/tools/bootstrap.py install-reviewed-skills --approve-reviewed
```

For example, `toolchain.py --install-android --sdk-package 'platforms;android-37' --sdk-package platform-tools --approve-install` is valid only after W00 verifies these packages really match the available SDK/build setup. The runner uses real commands, not stubbed success. Each seal/integration now requires Gitleaks on PATH and performs a local secret check, plus basic refusal to stage obvious key/private input files. Review all unignored paths regardless; this is not comprehensive secret detection. `svg_check.py` validates new SVG structure and disallows active/external content; use real renderer previews too.

## Requirement traceability automation

`tools/traceability.py index` emits the full requirement register. Every worker initializes its own ledger with `traceability.py init Wxx` (no overwriting). Evidence is indexed via repository-relative sanitized evidence files; the actual private logs may remain outside Git. `traceability.py report` reports progress; `report --strict` blocks unresolved/missing requirements or absent evidence files. Primary ownership is for ledger coordination, not exclusion of cross-cutting duties. A NOT APPLICABLE status needs an explicit approved applicability decision. W09 strict verification includes this check. The checker cannot judge the truth or quality of evidence; independent review remains mandatory.
