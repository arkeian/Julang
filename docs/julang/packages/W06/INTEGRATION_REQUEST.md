# W06 shared integration requests — pending coordinator review

Base d9a08c577b6264882e4de116ea950ea4adda3629; all W06 work is uncommitted. Do not cherry-pick or merge from this worker. Parent ce43dc2 / c3c22b0 context has not been merged here. These are concrete requests, not changes applied by W06.

1. **Backend registration/runtime — `backend/src/server.ts`, `backend/src/app.ts`, `backend/package.json`.** Instantiate one durable W03 AuthStore, then pass that exact object to createApp and createCommunityModule. Construct a dedicated CommunityStore with authoritative W05 lookup/media adapters; register only `/api/v1/community` through the frozen registrar seam. Pin Node 22.22.2 in engines/runtime setup until a separate compatibility review. Close the store on server shutdown. `productionApproved` defaults false and production also refuses in-memory auth/domain storage. Do not set it true until items below, policy approval and independent review are complete. Preserve coordinator c3c22b0 safe path-only logging and atomic auth changes; the worker did not modify those paths. Rollback: remove registrar; retain the domain DB read-only until an approved data-retention decision.

   ```ts
   const community = new CommunityStore(configuredCommunityFile, {
     placeAllowed: (id, viewer) => canonicalPlaces.authorizeTag(id, viewer),
     mediaAllowed: (id, viewer, visibility) => approvedMedia.authorizeAttachment(id, viewer, visibility)
   });
   // Adapter method names above illustrate the required semantics, not a claim they exist in W05.
   const registrar = createCommunityModule({config, authStore, store:community});
   const app = createApp({config, authStore, registrars:[registrar]});
   ```

2. **Native shell/session — `app/src/main/java/com/example/julang/MainActivity.java`, `JulangApplication.java`, `rework/shell/FeatureRegistry.java`.** Host the real ReworkCommunityFragment in Diskusi, implementing CommunityHost. Provide the shared W03 AuthSessionManager, W01 PreferencesSnapshot, configured HttpCommunityApi, CommunityLocalStore, CommunityRepository and W05 CommunityPlaceLookup. Derive `communityReleaseBuild()` from `!BuildConfig.DEBUG`. Register a single application/session-lifetime CommunitySessionBinding and a serial worker; close only when that host lifetime ends. Its callback must clear/suppress visible UI immediately; old-account cache/outbox/drafts are wiped on logout/switch, not only when the fragment is visible. Do not keep the legacy SQLite/Firebase discussion instance as another live writer. Legacy data import remains opt-in, with rights/consent review. W06 foreground reconnect uses existing ACCESS_NETWORK_STATE and API24 registerDefaultNetworkCallback; no new service/permission/dependency is requested. Rollback: restore old tab mapping only in a debug comparison build; disable online writes rather than accidentally enabling legacy Firebase.

3. **Canonical place/media wiring — W05 `rework/places/**`, `backend/src/places/**` and shared W03 media seam once reviewed.** Implement lookup/search using the existing 16 canonical IDs unchanged. Do not add a place catalog or invent an Indomaret branch. The synthetic ID exists only in tests/fixtures. Validate place access/deletion on selection AND navigation, then delegate DETAIL/REVIEWS/ROUTE to W05/W04. CommunityAdapters are synchronous local metadata predicates; do not perform network/URL work inside them. If W05 only exposes asynchronous authorization, arrange a coordinator-reviewed prepared authorization snapshot or change the W06 boundary serially, rather than treating a Promise as true. Default deny remains safe. Media needs owner, visibility compatibility, approved moderation, verified MIME/bytes/size/checksum/access URI. W06 rejects unknown IDs and offers no upload/URL echo. Native attachment picker/preview is deliberately unavailable until that actual shared contract is provided. No frontend MIME-only acceptance is sufficient.

4. **Deletion/retention — `backend/src/auth/routes.ts`, `backend/src/auth/store.ts` and shared lifecycle participants.** Add durable deletion coordination: revoke/mark identity unavailable, call idempotent community.eraseAccount(userId), erase media/reviews as applicable, and return final deletion success only after participants finish. Retry failure safely; do not claim a cross-database transaction already exists. W06 caps authored records at 500, tombstones them atomically, removes own votes/saves/policy/operations/limits/grants/appeals/blocks/reports, anonymizes audit/account references and scrubs notes on owned content. REST/source projection also suppresses inactive authors, but that is not physical erasure. Integrate WAL checkpoint and restricted backup expiration into the server privacy/deletion plan. Run trusted purgeExpiredModeration periodically (<=500 rows/table/call; proposed 90-day retention). No public erasure, scope-grant or maintenance endpoint is added. Android no-backup DB is already under noBackupFilesDir; verify coordinator auth backup exclusions remain intact.

5. **Typed links/source contract — `rework/shell/ReworkDeepLink.java`, `rework/core/contracts/SourceRef.java`, relevant `contracts/runtime/v1/**`.** Version in a place-independent `julang://community/thread/<threadId>[/<commentId>]` route and COMMENT SourceType while preserving existing place URLs. Dispatch the new grammar to CommunityLinks.parseThread/ReworkCommunityFragment.openSource; do not interpret `thread` as a fake Place ID. For place links preserve `julang://discover/<id>`. Generic AccountRef moderator privilege is insufficient for private retrieval; keep W06 record-aware authorization and block filtering before constructing shared SourceRefs. W07 should consume CommunityRetrieval from retrieval.ts with a fresh W03 request context, never cached/user-supplied actor JSON. Test legacy/new deep links, malformed/encoded IDs, missing/deleted/blocked roots and private sources. Rollback the new route dispatch without reinterpreting old links.

6. **Policy, scoped roles and UI QA — W03 legal/onboarding surfaces and W09 release gate.** Approve or amend `community-v1` UGC policy, report escalation/appeal handling and 90-day proposed moderation retention before production. Bootstrap moderator grants server-side only, with a reviewed operational revocation path; current stored role plus exact community grant are required. Confirm approved-broadcast semantics: members may propose; only scoped moderator/admin approval publishes; edits renew approval. Add a shared semantic mascot feedback hook after the W02 API is available; do not copy the old character or create an independent mascot rig. Validate no double system/IME insets: W06 applies its own content insets and needs the shell's window resize/edge-to-edge convention to agree. No manifest, Gradle, credentials or shared ownership change was made here.

## Parent verification commands

Use the already reviewed dependencies, isolated node_modules, installed SDK and serial Gradle/device slot. No global install or cache copying is necessary.

```sh
npm ci --ignore-scripts --offline --prefix backend
npm run build --prefix backend
node backend/dist/test/community/http.test.js
npm test --prefix backend
bash gradlew --offline :app:assembleDebug :app:lintDebug :app:testDebugUnitTest --console=plain
bash gradlew --offline :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.example.julang.rework.community.CommunityLocalStoreTest --console=plain
python feature-tools/community/verify.py --http --benchmark
```

The worker runner intentionally reports BLOCKED for Gradle/device/integration review; it is not the parent's package seal command. Preserve worker sandbox failures as history and append actual parent outcomes. Use DEVICE_JOURNEY.md for screenshots and focus/keyboard/rotation/account-switch journeys. Review the exact coordinator-sealed result independently; W06 does not self-approve.
