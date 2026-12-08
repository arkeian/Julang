# Foundation audit and coordinator repair — 2026-12-08

Scope: serialized coordinator amendment from integrated `d9a08c577b6264882e4de116ea950ea4adda3629`. W02/W05/W06 implementations stay in their isolated worktrees. This is a repair of reviewed W03 code and its outstanding backup integration request, not an assertion that W03 or release gates are complete.

## Reproduced defects and repair

- Concurrent same-identity registration returned four HTTP 201 responses. Enforce normalized email, username and Google subject uniqueness atomically inside AuthStore.createUser; conflict semantics stay uniform.
- Concurrent reuse of one refresh token returned two successful rotations. AuthStore.markRefreshTokenUsed now returns an atomic compare-and-set result; a failed claim revokes the session family before rejecting the replay. HTTP v1 is unchanged. Durable adapters must implement the conditional update transactionally.
- Two concurrent confirmations of one password recovery token both returned 200. Claim the token atomically after hashing and before password mutation; only one confirmation can succeed.
- Request logs included raw queries, precise coordinates and unmatched paths. Log server-defined route templates or `[unmatched]` for both request and unexpected-error logs, preserving request correlation.
- Apply W03's pending auth token/account metadata exclusions to legacy backup, cloud backup and device transfer XML. XML checks verify all three policies contain both stores.

## Evidence and limits

Backend tests: `npm run build && npm test`; original four regression cases all failed before repairs (0/4), then complete suite passed (23/23, 4 suites, 0 skipped). One initial assertion compared unique request IDs as part of equal conflict payloads; corrected it to compare code/message/retryability and separately require request IDs. No product assertion was removed.

Android: `ANDROID_HOME=<SDK> bash ./gradlew :app:assembleDebug :app:lintDebug :app:testDebugUnitTest --console=plain` passed after XML changes; 52 tasks executed. Gitleaks on repaired backend/src passed. Full pre-commit changed-file scan and independent exact-commit review remain required before merging.

Private local logs: `/tmp/julang-foundation-{red,green,android,gitleaks}.log`. Initial reproduction script and output stay private. Dependencies installed per worktree with reviewed lock, `npm ci --ignore-scripts --offline`, from existing cache. No dependency or technology added.

Unresolved baseline gaps: production entrypoint still defaults to InMemoryAuthStore, with no durable auth adapter; the recovery sender is not configured; account deletion only soft-deletes a StoredUser without documented personal-data erasure/retention and domain deletion propagation; new auth/map/settings fragments remain disconnected from legacy MainActivity. These gaps keep end-to-end/retention/recovery gates open. New code must not treat the current server as production-ready.

W03 ledger corrections preserve historical PASS claims in notes but move incomplete end-to-end requirements to NOT RUN. Passing unit/API tests are narrower evidence than a working integrated app journey. Existing OAuth owner decisions and device blockers remain unchanged.

## Integration and rollback

Only coordinator edits these common paths. No worker scope or dependency manifest amendment is needed: W05/W06 consume AuthStore through existing middleware, with the concrete implementation unchanged in name. New atomic boolean results strengthen the internal store contract; any future adapter must meet them. Rebase/merge worker branches only through coordinator after their owned changes are sealed/reviewed. No automatic merge conflict resolution. Rollback is a normal revert of this repair commit, which would reopen the documented defects; never deploy the vulnerable state.
