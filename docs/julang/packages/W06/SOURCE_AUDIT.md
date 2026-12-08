# W06 verified source audit and implementation plan

Recorded by coordinator from independent read-only audit on 2026-12-08. Proposed interfaces and future tests below are plans, not implementations. Audit findings describe base `d9a08c5`; the separate coordinator repair `c3c22b0` addresses registration/token races, request logging and auth backup exclusions. Durable auth, shared wiring and deletion propagation remain open. No real data migration is authorized.

**Read-only audit completed at `d9a08c577b6264882e4de116ea950ea4adda3629`. W06 implementation has not started.** The worktree remains clean. I ran no builds, installs, migrations, commits, hosted services or subagents, and created no files.

I read the master requirements, both READMEs, protocol, ownership manifest, release gates, W06 brief, applicable reviewed skills, W00 runtime contracts, W01 tokens, W03 source/integration requests, W04 place adapter, and the existing discussion implementations.

The private ITS Now ZIP contains **106 files**; every extracted counterpart is byte-identical. Its backend declares **27 routes and four Mongoose models**. It contains no tests or database export. Actual community record counts and deployed Firebase rules therefore remain unknown.

The implementation plan below assumes the specified small pilot on one durable backend instance.

The following references identify the exact archived controller sources used in the route matrix:

- A: authController.ts (`private ITS Now archive: backend/src/controllers/authController.ts`)
- U: userController.ts (`private ITS Now archive: backend/src/controllers/userController.ts`)
- T: threadController.ts (`private ITS Now archive: backend/src/controllers/threadController.ts`)
- C: commentController.ts (`private ITS Now archive: backend/src/controllers/commentController.ts`)
- B: broadcastController.ts (`private ITS Now archive: backend/src/controllers/broadcastController.ts`)
- Upload: uploadRoutes.ts (`private ITS Now archive: backend/src/routes/uploadRoutes.ts:16`)

All old routes require JWT authentication except registration, login and upload.

| Old route | Verified behavior and security finding | Parity decision |
|---|---|---|
| `POST /api/auth/register` | Validates username/email/password; bcrypt hashing; distinguishes existing email/username; no rate limit. No maximum password length. A:7. | Replace with W03 identity; do not import credentials implicitly. |
| `POST /api/auth/login` | Password verification and seven-day JWT; generic invalid-credentials response; no throttling or refresh lifecycle. A:50. | Replace with W03 sessions. |
| `GET /api/users/me` | Excludes password, returns email and bookmark IDs. U:7. | Retain self-profile semantics through W03. |
| `GET /api/users/:id` | Excludes password/email but exposes that user’s bookmarks. U:17. | Redesign public projection; bookmarks stay private. |
| `PUT /api/users/edit` | Updates self; accepts arbitrary badge; password change needs no existing-password confirmation; returns unprojected document containing password hash. U:22. | Replace with W03 profile controls and explicit projections. |
| `POST /api/users/bookmark` | Toggles untyped ObjectId; no target existence/visibility check; read-modify-save race. U:74. | Retain saving; use typed, idempotent set/remove operations. |
| `DELETE /api/users/me` | Verifies password and deletes only the user document. Posts/comments remain; JWT middleware does not check account existence. U:101. | Replace with coordinated deletion and revocation. |
| `GET /api/threads` | Optional tag and raw regex title search; fetches everything, populates complete users, sorts in memory. T:5. | Retain search/filter/sort; replace query, pagination and projection. |
| `GET /api/threads/:id` | Returns thread and complete populated author. T:31. | Retain detail; enforce visibility and minimal DTO. |
| `POST /api/threads` | Strips HTML tags; accepts unchecked image/video strings; returns complete populated author. T:36. | Retain posting; strict schema, policy acknowledgment and media IDs. |
| `POST /api/threads/:id/vote` | Removes caller from both arrays, optionally adds up/down, then saves. Other values clear the vote. Not an atomic per-account operation. T:52. | Retain up/down/clear using constrained rows and transactions. |
| `PUT /api/threads/:id` | Correct author equality check; strips HTML; unchecked media strings; complete populated author returned. T:71. | Retain ownership; add revision conflicts and strict validation. |
| `DELETE /api/threads/:id` | Correct owner check; deletes only thread, leaving comments/bookmarks. T:93. | Redesign deletion with tombstones and dependent cleanup. |
| `GET /api/comments/threads/:threadId` | Lists matching comments without checking thread existence; complete users returned; no pagination. C:7. | Retain; authorize root before comments. |
| `POST /api/comments/threads/:threadId` | Does not verify thread exists or parent belongs to it; separate insert and counter increment. C:18. | Retain; same-thread parent constraint and transaction. |
| `GET /api/comments/broadcasts/:broadcastId` | Same unbounded query and author disclosure; no root check. C:7. | Retain through unified thread/comment domain. |
| `POST /api/comments/broadcasts/:broadcastId` | Same missing root/parent checks and nontransactional count. C:18. | Retain through constrained comment creation. |
| `POST /api/comments/vote/:id` | Same array-based vote update; no parent visibility check. C:44. | Replace with transactional vote set. |
| `PUT /api/comments/:id` | Correct owner check; strips body HTML; no root visibility check; complete author returned. C:61. | Retain editing with root authorization and revision. |
| `DELETE /api/comments/:id` | Owner check, then deletes all descendants regardless of their authors. Traversal is not restricted to the same root; count update is separate. C:78. | Delete caller’s content only; preserve others’ replies under a tombstone. |
| `GET /api/broadcasts` | Returns all broadcasts with complete users; no search, ordering or pagination. B:5. | Retain announcements with bounded queries. |
| `GET /api/broadcasts/:id` | Complete populated author; no moderation visibility. B:10. | Retain authorized detail. |
| `POST /api/broadcasts` | Any authenticated account may publish immediately; no broadcaster role/approval. B:15. | Redesign as approved broadcasts. |
| `POST /api/broadcasts/:id/vote` | Array read-modify-save; complete author returned. B:31. | Retain constrained voting. |
| `PUT /api/broadcasts/:id` | Owner check exists; no approval/review lifecycle after editing. B:50. | Retain author revision; material edits require renewed approval. |
| `DELETE /api/broadcasts/:id` | Owner check; leaves comments/bookmarks. B:72. | Redesign deletion and dependent visibility. |
| `POST /api/upload` | Unauthenticated MIME-label check and data-URI echo. No byte decoding, magic/dimension checks, ownership or durable upload. | Deprecate endpoint; use shared secure media provider. |

Several material findings follow from those routes:

1. **High: ordinary authenticated reads disclose password hashes and email addresses.** `populate("user")` has no field projection, and `User.password` has no default exclusion. Thread, comment and broadcast responses serialize full author documents. Explicit author DTOs are mandatory.

2. **High: deletion does not revoke old identity or hide dependent content.** A deleted account’s still-valid JWT can reach protected handlers because old middleware trusts the decoded ID without loading an active account. Comments also remain readable through their old root URL after the root is deleted.

3. **High: comment ancestry and deletion are unsafe together.** A comment can name a parent from another thread/broadcast. The descendant deletion walk follows that relationship across roots and updates only the original root’s count.

4. **High: attachment and link handling cannot be carried forward.** Image/video strings bypass content validation. The web frontend embeds arbitrary video URLs and sends discovered links to Microlink for previews. That third-party disclosure is unnecessary for native parity.

5. **Medium: reads and writes lack practical bounds.** Lists return whole collections; search accepts a raw regex; models lack content-length limits; votes and counters lack transactional consistency. These are source-backed risks, not load-test results.

6. **Rights remain unresolved.** The old backend manifest says ISC, but the archive has no standalone license. That does not establish redistribution rights for every file or associated data.

One existing audit claim needs correction: the old JWT code does use `JWT_SECRET || ""`, but calling this a demonstrated empty-secret authentication bypass is inaccurate for its locked `jsonwebtoken@9.0.2`. That version rejects empty-key signing and requires explicit configuration for unsigned verification. The verified defect is missing startup validation and unrestricted weak-secret configuration. [Official signing source](https://raw.githubusercontent.com/auth0/node-jsonwebtoken/v9.0.2/sign.js), [verification source](https://raw.githubusercontent.com/auth0/node-jsonwebtoken/v9.0.2/verify.js).

The old server also has a **2 MB JSON limit**; the W03 ADR’s statement that it lacks request-size bounds is incorrect.

The frontend confirms some README claims and contradicts others:

| README claim | Source result |
|---|---|
| Threads, broadcasts, nested comments, votes and bookmarks | Present. |
| Anonymous voting | Authentication is mandatory, and voter account IDs are returned in arrays. |
| Downvotes hide/delete posts | No implementation found across backend/frontend source. Preserve this absence; add transparent moderation. |
| Reporting and spam moderation | No report, block, queue or moderation implementation found. |
| “Hot” means comment activity | Backend actually sorts by `upvotes.length + downvotes.length`. |
| Search across thread/broadcast keywords | Thread title regex search exists. Broadcast search does not. |
| Infinite scrolling | Repeated full-list downloads followed by client slicing, eight items initially. |
| Editing | Backend edit routes exist. Thread update API has no caller; comment editing state has no activation path. |
| Rich formatting | Tiptap emits HTML, but backend strips all tags. Native parity must define supported formatting explicitly. |
| Draft saving | Create forms and top-level comments save drafts; keys lack account scope. |
| Profile activity history | Profile page shows basic profile fields, without a post/comment history query. |
| Account deletion removes associated content | UI promises this; controller deletes only the user. |
| Image/video upload | Image endpoint echoes data; video component is an iframe URL embed. |

The native discussion code provides a useful room fallback, but it is not a community implementation.

- LocalDiscussionRepository.java (`app/src/main/java/com/example/julang/data/LocalDiscussionRepository.java:73`) uses parameterized room queries, background execution and the latest 200 messages. Those are useful behaviors to preserve.
- ChatDbHelper.java (`app/src/main/java/com/example/julang/data/ChatDbHelper.java:17`) has no account/author identity column, inserts **eight example messages unconditionally**, and drops all messages during an upgrade.
- ChatAdapter.java (`app/src/main/java/com/example/julang/ui/discussion/ChatAdapter.java:42`) decides “mine” by display-name equality. That cannot establish ownership.
- FirebaseDiscussionRepository.java (`app/src/main/java/com/example/julang/data/FirebaseDiscussionRepository.java:31`) enables persistent cache/writes, starts anonymous authentication asynchronously, and always reports `isOnline() == true`. It does not represent actual connectivity or successful authentication.
- Firebase listener storage permits only one listener per room. Removing one subscriber can remove another subscriber’s listener.
- Firebase messages contain caller-controlled sender/text/client timestamp, without Julang account ownership. No deployed rules were available. The README’s suggested rules authorize any authenticated user to write anywhere under a room’s messages.
- Existing chat sends silently truncate text to 700 characters. A successful response also clears the current editor even if the user typed new text while sending.
- The current UI has room listing and chat only: no threads, votes, saved posts, reports, blocking or moderation.

Firebase persistence includes cached data and pending writes across process restarts. Consequently, a W03 logout alone cannot establish Firebase cache/outbox isolation. [Firebase Android offline documentation](https://firebase.google.com/docs/database/android/offline-capabilities).

The current W03 foundation has useful controls, but these shared gaps must be resolved.

| Finding | Concrete consequence | Required resolution |
|---|---|---|
| app.ts:38 (`backend/src/app.ts:38`) defaults to `InMemoryAuthStore`; `server.ts` supplies no alternative. | Restart loses accounts and session state. Durable community content would reference identities that disappear. | Inject durable W03 auth storage, preserving account IDs, refresh rotation and revocation state together. |
| Registration checks uniqueness before hashing/creating; store has no uniqueness constraint. Refresh checks and marks tokens in separate awaited operations. | Concurrent requests can pass the same preconditions. | Database uniqueness and atomic token consumption. These are source-derived race findings, not executed reproductions. |
| idempotency.ts (`backend/src/core/idempotency.ts:44`) stores responses only after handlers finish. | Concurrent duplicates can both execute; restart forgets operations. Cached responses can outlive visibility changes. | Commit operation identity and domain mutation in one durable transaction; reauthorize replay responses. |
| Pagination helper is an encoded offset over arrays. | It does not provide database pagination or stable traversal under insertions. | W06-owned keyset queries with deterministic ordering. |
| JulangApplication.java (`app/src/main/java/com/example/julang/JulangApplication.java:15`) and `MainActivity` still instantiate legacy services/screens. | W03 auth and W01/W00 registry seams are not integrated into the running app. | Serialize shell/session integration before claiming an end-to-end W06 journey. |
| Backup rules exclude only legacy preferences/database. | W03 account metadata and encrypted credential files remain outside requested exclusions. | Apply W03 exclusions and include community cache/outbox exclusions. |
| Main manifest forbids cleartext; requested debug network configuration is absent. | W03’s allowed emulator HTTP endpoint is still blocked by Android policy. | Add narrowly scoped debug-only network configuration. Release already declares cleartext disabled. |
| Account deletion only soft-deletes W03 identity and clears password/provider subject. | Other profile data remains; no community/media deletion participant exists. | Coordinate domain erasure, retention and invalidation before returning deletion success. |
| Registration checks `acceptedTerms`, but does not store policy version/receipt. | W06 cannot prove current community-rule acknowledgment. | Persist a W06 policy acknowledgment before UGC writes. |
| Request logger records `originalUrl`. | Future search queries would enter logs despite key-based secret redaction. | Log route/path without query values. |

W03’s active-account lookup, current stored role, explicit public/self projections, fail-closed configuration and injectable registrar should be reused.

The frozen extension point is real:

```ts
interface JulangModuleRegistrar {
  mountPrefix:
    | "/api/v1/places"
    | "/api/v1/community"
    | "/api/v1/ai"
    | "/api/v1/assets";
  register(app: ExpressRouterRegistry): void;
}
```

W06 should export a registrar factory and receive **the same** `AuthStore` used by authentication:

```ts
// Proposed W06-owned signatures; not implemented.
export interface CommunityDependencies {
  config: AppConfig;
  authStore: AuthStore;
  store: CommunityStore;
  places: CommunityPlaceLookup;
  media: CommunityMediaLookup;
  policy: CommunityPolicy;
}

export function createCommunityModule(
  deps: CommunityDependencies
): JulangModuleRegistrar;

export interface CommunityPlaceLookup {
  resolveForTag(
    placeId: string,
    viewer: AuthenticatedContext | null
  ): Promise<
    | { state: "FOUND"; placeId: string; displayName: string }
    | { state: "NOT_FOUND" | "DELETED" | "FORBIDDEN" | "UNAVAILABLE" }
  >;
}

export interface CommunityMediaLookup {
  authorizeAttachment(
    viewer: AuthenticatedContext,
    mediaId: string,
    visibility: "PUBLIC" | "AUTHENTICATED" | "PRIVATE"
  ): Promise<AuthorizedMedia>;
}

export interface CommunityRetrieval {
  query(
    viewer: AuthenticatedContext | null,
    request: CommunityRetrievalQuery
  ): Promise<CommunitySourcePage>;
}
```

`CommunityRetrievalQuery` should contain bounded text, optional community/place filters, cursor and `limit <= 20`. Each result needs a stable source ID, thread/comment identity, authorized snippet, timestamps, canonical link, provenance, revision and place IDs. The authenticated viewer comes from middleware, never a request-body user ID.

Android should consume W00 models through a small injected lookup:

```java
// Proposed W06-owned signatures; operations run off the main thread.
public interface CommunityPlaceLookup {
    AppResult<PlaceRef> findById(String placeId);
    AppResult<List<PlaceRef>> search(String query, int limit);
}

public interface CommunityRepository {
    AppResult<ThreadPage> listThreads(FeedQuery query);
    AppResult<ThreadDetail> getThread(String threadId);
    AppResult<CommentPage> listComments(CommentQuery query);
    AppResult<MutationReceipt> createThread(CreateThread command);
    AppResult<MutationReceipt> reply(CreateComment command);
    AppResult<MutationReceipt> edit(EditContent command);
    AppResult<MutationReceipt> delete(DeleteContent command);
    AppResult<VoteSummary> setVote(SetVote command);
    AppResult<MutationReceipt> setSaved(SetSaved command);
    AppResult<MutationReceipt> report(ReportContent command);
    AppResult<MutationReceipt> setBlocked(SetBlocked command);
}
```

Commands carry operation IDs and, where applicable, expected revisions. They do not accept a trusted author ID from UI state.

All **16 catalog IDs are unique and valid** under W00’s ID pattern. W04’s LegacyCulturePlaceAdapter.java (`app/src/main/java/com/example/julang/rework/map/LegacyCulturePlaceAdapter.java:185`) preserves those valid IDs unchanged. W06 must store place references only; W05 supplies lookup/search. Test adapters belong in synthetic fixtures. There is no justification for another canonical place table.

Two W00 contract gaps need coordinated changes:

- `ReworkDeepLink.toTarget()` requires a place ID, although region/topic discussions may have none. Add a typed place-independent thread/comment route, preserving existing links. Do not invent a placeholder place.
- `SourceRef.SourceType` lacks `COMMENT`, and its visibility helper has no blocked-user input. Version the comment-source contract with W07; enforce record-aware authorization before constructing retrieval results. Generic moderator access in `AccountRef.canAccessAccount()` is insufficient for scoped moderation or private retrieval.

The bounded implementation sequence is below. Each slice should land with focused tests and evidence before the next; this audit consumes no implementation slot.

| Slice | Concrete delivery | Acceptance and verification |
|---|---|---|
| **S1: authenticated read path** | Community registrar, durable thread query, Java transport/repository and XML feed/detail. Reuse W03 auth and W01 tokens. | Two real local accounts; bounded pages; minimal authors; guest policy enforced; restart preserves identities/content. |
| **S2: create and reply** | Native composer, questions/recommendations/discussions, region/city/place/topic communities, structured parent comments and policy acknowledgment. | Duplicate/concurrent submissions create one record; parent must exist in same thread; malformed/oversized content rejected; drafts survive recreation. |
| **S3: owner mutation and votes** | Edit/delete controls, revision conflicts, up/down/clear votes and atomic counts. | Cross-account edits/deletes denied; parallel votes remain unique; deleting a comment preserves others’ replies; retry after restart is safe. |
| **S4: find and save** | Search, community/place/topic filters, saved feed and explicit sorting. | Literal bounded search; no raw regex; saved data private; keyset traversal; deleted/hidden/blocked targets excluded. |
| **S5: report, block and moderation** | Report content/users, block controls, scoped queue, reasoned decisions, appeal and approved broadcasts. | Member cannot moderate/publish privileged broadcast; decisions audited; edits cannot bypass broadcast approval; blocking applies across every read path. |
| **S6: place and media journey** | Inject W05 lookup/media adapters; native place chips and safe navigation. | Synthetic Hot Wheels question → branch-tagged reply → W05 detail/reviews → W04 route; missing/deleted place recovery; unauthorized/unsafe media rejected. |
| **S7: account-isolated offline operation** | SQLite cache/drafts/outbox, explicit pending/conflict/failure states and foreground reconnect sync. | A→B→guest switching, delayed callbacks, logout, process death, endpoint changes and retry duplication tests. |
| **S8: migration and retrieval** | Private-input migration CLI, synthetic dry run/apply/rollback receipts, authorized W07 retrieval and native journey evidence. | Count reconciliation; rerun produces no duplicates; rollback restores fixture baseline; hidden/deleted/blocked content never reaches retrieval. |

W06 changes stay within its package ownership: `rework/community`, `rw_community_*` resources, matching tests, `backend/src/community`, `backend/test/community`, `backend/migrations/community`, community fixtures/tools and W06 documentation.

The real backend should use constrained relational tables for communities, memberships, threads, comments, place references, media references, votes, saves, reports, blocks, moderation actions, policy acknowledgments, operation receipts and migration mappings. This adds no place directory.

Essential invariants:

- One vote per `(account, target)` with value `-1`, `0` or `1`; mutation and aggregate update share a transaction.
- Comment parent and child belong to the same thread.
- Client operation identity is durable and unique per account. Retrying after a response is lost must not create another post.
- Edits compare expected revision; conflicts preserve the user’s draft.
- Owner deletion removes body/attachments while retaining only the tombstone needed for other replies.
- Every detail, comment, search, saved, media and retrieval read applies root visibility, deletion, moderation and block policy.
- Reports do not automatically delete content. Staff actions require community scope, reason and audit record.
- Ordinary private-content access remains owner-scoped; exceptional moderation access uses an explicit case path and audit.
- Ranked cursors bind filters/viewer/ranking revision; changed rankings require refresh rather than silently skipping results.

Proposed routes under `/api/v1/community`:

| Capability | Routes |
|---|---|
| Browse | `GET /communities`, `GET /threads`, `GET /threads/:threadId`, `GET /threads/:threadId/comments` |
| Write | `POST /threads`, `POST /threads/:threadId/comments`, `PATCH/DELETE /threads/:threadId`, `PATCH/DELETE /comments/:commentId` |
| Vote/save | `PUT /threads/:threadId/vote`, `PUT /comments/:commentId/vote`, `PUT/DELETE /saved/:threadId`, `GET /saved` |
| Safety | `POST /reports`, `PUT/DELETE /blocks/:accountId`, `GET /blocks`, `PUT /policy-acknowledgements/:version` |
| Moderation | `GET /moderation/queue`, `POST /moderation/decisions`, `POST /moderation/appeals` |
| Retrieval | `POST /retrieval/query` with bounded results and normal viewer authorization |

All responses use the existing v1 envelope. Existing error codes suffice: validation, unauthorized, forbidden, not-found, conflict, rate-limited and unavailable. Restricted targets should use consistent non-disclosing responses.

For content, use bounded plain text plus allowlisted formatting/link spans rendered with native Android text APIs. Do not render arbitrary HTML. External links require parsed HTTPS validation; internal place tags use canonical IDs. Do not fetch arbitrary link previews. Shared media must validate bytes, dimensions, ownership, moderation and visibility; W06 accepts media IDs, never base64 URLs.

The native UI should use a readable feed with community context, title/excerpt, author/time, place chips and compact actions. Thread replies use a flattened `RecyclerView` with bounded indentation and a visible parent link. Compose, reply, report and block actions remain reachable without long press. Consume W01 `JulangTokens`, `JulangThemeResolver`, `JulangTactileButton`, `JulangStateView` and `AccessibilityEffectApplier`.

Loading, empty, offline, stale, pending, conflict, hidden and deleted states need explicit Indonesian copy. Preserve submitted draft revisions so a late success cannot erase newer typing. Actual light/dark/high-contrast, 200% text, keyboard/inset, focus, TalkBack and one-handed screenshots remain required evidence.

Offline state needs these concrete rules:

- Scope cache, drafts, saves, block state and outbox by **backend namespace plus account ID**.
- Capture session generation for each request; cancel subscriptions and reject late UI updates after a transition.
- Keep an operation bound to its originating account. It cannot replay using the next account’s credentials.
- On logout, remove that account’s cached UGC and pending remote operations; on account switch, isolate retained drafts and pause its outbox.
- Pending create/reply/edit operations keep operation ID, expected revision and explicit sync state. Permission/moderation failures require user action.
- Reconcile tombstones and block changes before presenting refreshed results.
- Keep legacy sender-only messages in an explicitly unclaimed local archive. Do not assign them to the currently logged-in account or upload them automatically.
- Keep Firebase outside the W06 release path until identity, rules and persistent-write cleanup are deliberately reconciled.

No new Android database dependency is necessary for this plan. Existing `SQLiteOpenHelper` is viable with tested migrations and background IO. Foreground reconnect sync is sufficient initially; durable pending state survives process death without requiring an always-running service.

Migration must cover both source formats without touching originals:

1. Read approved Mongo JSON exports and SQLite/Firebase snapshots read-only. The ZIP supplies schema/behavior, not a database.
2. Produce deterministic legacy-to-new ID mappings. Prefix Mongo IDs to satisfy W00 validation; preserve canonical place IDs exactly.
3. Map verified accounts through an explicit W03 mapping. Never promote old badges into roles or infer authorship from display names.
4. Convert broadcasts to reviewable announcement records, validate comment ancestry, reconcile counters, deduplicate votes and validate bookmarks.
5. Quarantine orphaned authors/parents, cross-root replies, unsupported media and unresolved references. Exclude known demo seeds from public import.
6. Dry run defaults to no target writes. Apply requires the matching input fingerprint, plan hash and target schema version.
7. Apply within transactions and produce per-entity accepted/quarantined/excluded/deduplicated counts. A second run must create no additional records.
8. Roll back by migration batch only when its records have no subsequent edits; otherwise refuse destructive rollback and require a reviewed recovery path.

Proposed synthetic acceptance fixture—not generated or executed here:

| Input | Expected disposition |
|---|---|
| 2 threads + 1 broadcast | 3 mapped roots; broadcast awaits approval |
| 6 comments | 4 accepted, 1 orphan quarantined, 1 cross-root quarantined |
| 12 vote entries | 8 accepted, 2 duplicate entries reconciled, 2 invalid entries quarantined |
| 5 bookmarks | 3 accepted, 2 unresolved targets quarantined |
| Native fixture: 8 known seeds + 2 unowned messages | 8 excluded; 2 remain local unclaimed archive entries |

Receipts must reconcile input units with accepted, quarantined, excluded and deduplicated units. No real before/after database totals are available from this audit.

A live SQLite backup must use a consistent database snapshot or quiesced copy. The existing tar-directory script alone is not a demonstrated safe backup of an actively changing WAL database.

These are the precise shared requests for coordinator serialization:

| Owner/shared paths | Request |
|---|---|
| **W03:** `backend/src/auth/store.ts`, auth routes/tokens, shared database setup, `app.ts`, `server.ts` | Durable auth store; database uniqueness; atomic refresh consumption; deletion transaction including community/media; inject one shared auth instance into W06. |
| **W03/coordinator:** `backend/package*.json`, runtime/container configuration | Freeze the durable SQLite driver/runtime choice and compatible types. Current installed Node is `22.22.2`; no dependency installation occurred. |
| **W03/core:** idempotency, logging, readiness | Durable transactional operation handling; strip query values from logs; readiness checks actual required storage/modules. |
| **Coordinator:** `JulangApplication.java`, `MainActivity.java` | Instantiate W03 session service and W06 repository; register native community factory; redirect legacy `openChat(placeId, draft)` into the place-filtered W06 flow while preserving drafts. |
| **W03:** `AuthSessionManager.java` | Provide a pinned account/session-generation access context and account-specific unauthorized handling. Session events need enough information to distinguish switch, logout, revocation and deletion cleanup. |
| **Coordinator:** backup XML and debug network XML/manifest | Apply outstanding W03 exclusions; exclude W06 private database/outbox and sidecars; narrowly allow debug emulator HTTP. |
| **W05:** place lookup and media exports | Supply adapters for the proposed W06 lookup contracts. Register the same canonical source for W04. No W06 place storage. |
| **W00/W09 + W07:** deep links and source contracts | Version place-independent thread/comment links and comment source identity; add shared contract fixtures and consumers together. |
| **W09/policy owner** | Reconcile guest-read decision, UGC rules, moderator coverage, appeal/retention policy, legacy redistribution rights and release deletion resource. These do not block synthetic local implementation. |

The current backend lock resolves Express **5.3.0**, `jsonwebtoken` **9.0.3**, Zod **3.25.76** and other versions newer than those named in W03 prose. Dependency work must use the actual lock. No vulnerability scan or dependency installation was performed.

Official documentation was accessed on **2026-12-08**:

| Source | Verified point and limitation |
|---|---|
| [Google Play UGC policy](https://support.google.com/googleplay/android-developer/answer/9876937?hl=en) | Requires terms acceptance before UGC creation, objectionable-content rules, reporting/blocking and ongoing moderation. No publication date displayed. A queue alone does not prove ongoing moderation. |
| [Google Play account deletion requirements](https://support.google.com/googleplay/android-developer/answer/13327111?hl=en) | Requires in-app deletion access and a web deletion-request resource for apps offering account creation. No resource was provisioned. |
| [Firebase Android offline capabilities](https://firebase.google.com/docs/database/android/offline-capabilities) | Disk persistence includes queued writes and cached data. Page displays updated **2026-12-08 UTC**. Deployed project behavior was not tested. |
| [Android SQLite guide](https://developer.android.com/training/data-storage/sqlite) | Documents Java `SQLiteOpenHelper`, parameterized operations and background database opening. Updated **2026-11-16 UTC**; recommends Room generally. No compile/device probe performed. |
| [Node official `v22.22.2` SQLite documentation](https://raw.githubusercontent.com/nodejs/node/v22.22.2/doc/api/sqlite.md) | `DatabaseSync` is synchronous; module remains experimental/active-development in this exact version. If selected, isolate bounded database work appropriately. Node documentation-site URLs failed; official tagged source was reachable. |
| [SQLite foreign keys](https://www.sqlite.org/foreignkeys.html), [transactions](https://www.sqlite.org/lang_transaction.html) | Enable/verify foreign-key enforcement and use transactions for mutation invariants. No publication date displayed. |

Requirement coverage is explicit:

| Requirements | Planned proof |
|---|---|
| **F001, F023** | Route matrix and README/source distinctions in this audit; later persist in W06 evidence ledger. |
| **F002** | Original native implementation and reviewed backend reuse; rights gate remains explicit. |
| **F003, F024** | S1–S8 native Java/XML journeys, W01 tokens and actual visual/accessibility evidence. |
| **F004** | S2 communities/questions/recommendations; S5 approved broadcasts. |
| **F005, F006** | S2–S4 comments, replies, votes, tags, search, pagination, saves and owner mutations. |
| **F007–F009** | S6 canonical tags, synthetic branch journey, ID authorization and missing-place recovery. |
| **F010** | S3 concurrent vote uniqueness and aggregate reconciliation tests. |
| **F011–F013** | S5 report/block/queue/appeal, scoped roles, audit and abuse controls. |
| **F014, F015** | Strict content/link/media validation, size limits and malicious-input tests. |
| **F016** | Shared visibility enforcement across every read and retrieval path. |
| **F017, F018** | S7 account/backend-scoped cache/outbox and transition/restart tests. |
| **F019, F020** | S8 deliberate room archive, seed isolation, migration/dry-run/rollback/count evidence. |
| **F021** | Authorized W07 retrieval contract with stable source identity and deletion/block filtering. |
| **F022** | Focused backend, Android state/migration and instrumented journey tests across the slices. |

**Verification status:** source inspection, archive comparison and static counts were performed. Runtime security reproductions, backend tests, Android builds, screenshots, live provider checks and migration execution were not run. W06 source directories and its ledger/handoff do not yet exist at this commit. The next implementation work is S1 after the coordinator resolves durable W03 identity/storage wiring; it must not be reported as a functioning forum while those dependencies remain in memory or disconnected from the shell.