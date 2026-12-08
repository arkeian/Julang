# W05 test and evidence index

Use EVIDENCE_INDEX.json for the final owned run's exact timestamp, tool versions, commands, working directories, exit codes, sanitized output, raw /tmp log paths and checksums. No raw auth tokens, personal photos or student data are test inputs. Do not replace this index with a successful worker-exit message.

Reproduce from the prepared worktree with the reviewed existing backend dependencies present:

```sh
python feature-tools/places/verify_owned.py --baseline-build "$JULANG_BASELINE_BUILD"
```

`JULANG_BASELINE_BUILD` is the coordinator baseline checkout's existing app/build directory. Optional signature checking reads installed dependencies/SDK and baseline compiled classes; it does not copy Gradle caches, install tools or produce a full application. All 77 existing rework Java dependency sources compared equal to the baseline checkout when inspected. The helper generates actual owned R symbols using aapt2 with existing W01 colors/fonts; this still does not test app-wide resource/theme/shell integration.

Executed owned checks:

- Pure JUnit: **16 tests**, canonical mapping/search/missing fields/duplicates, 16 IDs across all deep-link tabs, five consumer fixture references, label evidence without named identity, cache TTL/account/generation isolation, queued account guard, review saved-state JSON/retry keys/foreign and malformed state rejection, strict remote review/aggregate/thumbnail bounds. These do not prove Android lifecycle execution.
- TypeScript build plus **8 domain + 3 API tests**: actual W03 Express registrar/auth/envelopes/body parsing are exercised in-process using Node IncomingMessage/ServerResponse; no socket bypass. Domain tests use real isolated temporary files/restart, failure-before-rename, injected failure-after-rename and durable replay, review uniqueness/ownership/aggregation/moderation/deletion/replay tombstones, photo ownership/moderation/credit/deletion, decoded metadata stripping, CRC/type/size/dimension/filter/animation/interlace/bomb handling and pilot storage quota. API tests cover guest/member/staff authorization, UTF-8 description/attribution, contract-required fields/enums, pagination scope and deletion continuity. Injected fsync errors are not a physical power-loss test.
- Installed SDK aapt2: compile/link owned values/vector resources, minSdk 24, real W01 resource dependencies.
- Narrow javac: **15 owned Android Java sources** against Android 37 SDK and installed dependencies plus actual owned R; no APK, lint or runtime claim.
- Basic SVG safety/path validation for four source variants; rendered/visually inspected light/dark original illustration PNGs under previews/. These are asset previews, not native screenshots.
- Gitleaks: final owned-source/resources/assets/evidence scan, no suppressed rules; source fixture passwords and JWT config are cryptographically random per run. Root scan's known generated ML Kit token-like binary findings are separate coordinator triage.
- Owned-path check against packages.json and whitespace check. No commit, merge, rebase, credentials or permission changes.

Preserved wider-gate results:

- Worker `python julang-rework/tools/verify.py --backend --secrets` exited **1** (`/tmp/w05-package-gate.log`): wrapper lock in read-only Gradle home blocked all Gradle steps; W03 network-listening suites failed EPERM; root Gitleaks found two fixture-code patterns and two generated ML Kit binary patterns. Fixture source patterns have since been removed by using random ephemeral values, without scanner exclusions. Full-gate PASS is not claimed.
- Alternate read-only installed Gradle invocation with private /tmp user home also exited **1**, unable to determine a usable wildcard IP (`/tmp/w05-gradle-isolated.log`). No permission bypass, cache copying or repeated build attempts were made after coordinator feedback.
- Direct W03 HTTP test confirmed `listen EPERM 127.0.0.1` (`/tmp/w05-w03-network-block.log`); this is a sandbox limitation, not a passing network smoke.
- Coordinator feedback records an earlier real localhost backend **24/24 PASS** and a real Android source compile followed by lint failure on the API26 autofill call. W05 fixed that call with a real SDK_INT guard. Those earlier results precede later localization/art/state changes; final Gradle/full HTTP rerun is required. See COORDINATOR_FEEDBACK.md and its actual coordinator log paths.

Device gate: **BLOCKED / NOT RUN**. Coordinator says a newly approved API35 image/tooling install is in progress after earlier emulator failures. W05 did not start a device or capture any screen. `LocalImageDecoderTest` has two actual Android test methods written; they are unexecuted. Actual ML Kit inference, permission revocation, TalkBack, keyboard/insets, 200% type, app theme/high-contrast, refresh-preserved drafts, live account switching, rotation/process death, and Android offline/reconnect remain unrun.

Coordinator reproduction journeys after shell/router wiring:

1. Browse offline, search each known category and an empty category, open known/unknown PlaceRef, deep-link to map/community/AI with the same ID. Verify unconfigured actions remain visibly unavailable.
2. Enter a review draft, rotate/recreate/kill background process, and verify account, place, rating, comment and retry key; rapidly recreate during catalog load. Switch account and verify no old draft/image/dialog appears. Refresh a token/profile for the same account and verify draft is retained. Check dynamic-feed scroll restoration as best-effort, not exact stable feed position.
3. Lose network before/after saving, retry unchanged content, verify one review and correct aggregation. Edit/delete/report; hold review as moderator, delete/repost and verify hold persists. Replay a deleted write key and verify conflict instead of resurrection.
4. Deny camera, use settings recovery/gallery/demo, background and return; camera must not silently restart. Rotate or change account with permission/picker/upload dialog pending. Private photo/consent must be reselected; no restoration claim. Demo cannot upload.
5. Select a corrupt/oversize image and an EXIF-location photo. Consent and upload a real owned synthetic test photo, verify display-name credit, private owner/staff preview, staff queue/approval, public visibility, report and owner deletion. Account deletion must call the outstanding purge hook; verify both current storage and approved backup-retention behavior.
6. Capture light/dark/high-contrast at narrow phone widths and 200% text; inspect focus, targets, color contrast, clipping, screen reader names and actual UI composition. Rendered vector previews do not satisfy this step.

Traceability report executed after ledger update, exit 0 in non-strict mode (`/tmp/w05-traceability.log`). It reports missing other-package ledgers/unresolved global requirements at this prepared base; this is not a global strict traceability PASS. W05 itself has 10 PASS / 12 BLOCKED rows. SOURCE_SNAPSHOT.json records final owned implementation hashes, not a seal/review approval.


## Creative Direction & Full Gradle Recovery Pass (2026-12-09)

- **Artwork & Previews (`feature-tools/discover/build_scene.py`, `assets/discover/illustrations/`, `docs/julang/packages/W05/previews/`)**:
  - Replaced primitive geometric illustration with *Nusantara Canopy Craft* multi-layered vector landscape (`journey_{light,dark,hc_light,hc_dark}.svg`, 42 paths each; `rw_discover_journey.xml`) plus illustrated Candi sample (`rw_discover_demo_candi.xml`, `demo_candi.png`). Visually inspected `journey_light.png`, `journey_dark.png`, and `demo_candi.png` via `read_file`.
  - `python3 julang-rework/tools/svg_check.py assets/discover` -> Exit `0` (4/4 SVGs PASS).
- **Consumer UI & Copy Overhaul (`AndroidDiscoveryUi.java`, `ReworkDiscoveryFragment.java`, `ReworkRecognitionFragment.java`, `AndroidReviewsView.java`, `rw_discover_strings.xml`, `rw_reviews_strings.xml`)**:
  - Added all missing `rw_discover_saved_*` / `rw_discover_browse_tab` string IDs, eliminated engineering jargon (`ML Kit`, `sintetis`, inline provenance walls) from primary views into progressive-disclosure dialogs (`Info sumber`, `Info privasi`), converted Discover cards to direct-tap cards with inline bookmark chips and 2-column W01-icon detail grids, replaced Recognition's 6-button stack and rectangle/circle bitmap with a rounded Visual Stage + contextual controls + illustrated Candi sample, and replaced the Review `Spinner` with 5 accessible star buttons (`rw_design_ic_review_star`).
- **Backend (`cd backend && npm run build && npm test`)**: Exit `0` (**30 / 30 tests passed**, 3 suites, 0 failed, 0 skipped).
- **Android Build, Lint & Unit Tests (`ANDROID_HOME=/home/fedora/Android/Sdk bash ./gradlew :app:assembleDebug :app:lintDebug :app:testDebugUnitTest --console=plain`)**: Exit `0` (`BUILD SUCCESSFUL`), **74 / 74 JUnit tests passed** (0 failures, 0 errors, 0 skipped), **`0` W05-scoped SARIF lint issues**.
- **Security & Ownership**: `gitleaks dir --redact --no-banner` across `app/src`, `assets`, `backend/src`, `backend/test`, `docs`, `feature-tools`, `fixtures` -> Exit `0` (`no leaks found`). Strictly W05 owned paths (`61` files, `0` outside ownership).
- **Device UI Gate**: Still `BLOCKED` / not re-captured on live emulator after this final pass.

## Unified XML + `ListAdapter` + W08-Unified Verification Pass (2026-12-09)

- **UI Architecture Rebuild (`res/layout/rw_discover_*.xml`, `res/layout/rw_reviews_*.xml`, `DiscoverPlaceAdapter.java`, `ReworkDiscoveryFragment.java`, `ReworkRecognitionFragment.java`, `AndroidReviewsView.java`)**:
  - Replaced remaining programmatic ViewBuilders with declarative XML layouts, `DiscoverPlaceAdapter` (`ListAdapter` + `DiffUtil`), bespoke category thumbnails (`rw_discover_thumb_{candi,museum,heritage}.xml`), `rw_design_tactile_press.xml` `StateListAnimator`, compound chevron fix (`rw_discover_place_card.xml`), and live `JulangMascotView` state reactions (`WELCOME`, `THINK`, `SUCCESS`, `REASSURE`, `ERROR`).
- **Full Unified Verification**:
  - `backend`: `npm run build && npm test` -> Exit `0`, **`63 / 63` tests passed** across 5 suites (`0` failures, `0` skipped).
  - Android: `:app:assembleDebug :app:lintDebug :app:testDebugUnitTest` -> Exit `0`, **`102 / 102` JUnit tests passed** (`0` failures, `0` errors, `0` skipped), **`0` W05-scoped SARIF issues**.
  - SVGs (`svg_check.py assets/design assets/mascot assets/startup assets/discover`) & Gitleaks (10 repo dirs) -> Exit `0` (`0` leaks).
