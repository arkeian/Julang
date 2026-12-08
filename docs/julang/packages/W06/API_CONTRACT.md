# Community domain contract v1

Owned implementation: `backend/src/community/`. Outer envelopes remain W00/W03 `v1`. Factory: `createCommunityModule({config, authStore, store, productionApproved?})`. Mount ONLY through W03 `registrars`. The same active W03 AuthStore must authenticate every route. All remote reads/writes require an active session; guest mode offers sign-in and never restores another account's cache. Do not use a body-supplied account/role. Native `CommunityHost` is the matching injection seam.

All IDs match `^[a-z][a-z0-9_-]{1,63}$`. Mutation `Idempotency-Key` uses the same grammar, e.g. `op_<uuid_without_dashes>`. One operation belongs to one account. Its canonical validated command hash and receipt commit with the mutation in `BEGIN IMMEDIATE`. Repeated same key/body returns the receipt with current authorization; different body returns 409. Persisted receipts contain IDs/booleans, not cached content. Revision conflicts are 409. API errors use existing VALIDATION_ERROR / UNAUTHORIZED / FORBIDDEN / NOT_FOUND / CONFLICT / RATE_LIMITED / UNAVAILABLE. Unavailable content reads use 404 without revealing why. Success currently uses HTTP 200, including creation, with the standard envelope.

| Method | Relative route | Input/result |
|---|---|---|
| GET/POST | `/policy` | Current text/version; POST `{version:"community-v1"}` persists acknowledgment |
| GET/POST | `/threads` | Query page / strict create command |
| GET | `/content/:id` | Authorized thread/comment with minimal author ID/display name, revision, timestamps, places, score and caller vote/save |
| PUT/PATCH | `/content/:id` | Owner `{revision,body,title?}`; Android sends PUT. Broadcast edit returns to PENDING |
| DELETE | `/content/:id` | Owner `{revision}`; tombstone caller content, remove its tags/votes/saves; preserve others' replies |
| GET/POST | `/threads/:id/comments` | Root-authorized page / `{body,parentId:null|id,placeIds:[]}`; parent must belong to same thread |
| PUT | `/content/:id/vote` | `{value:-1|0|1}`; unique `(target,account)` row, no deletion from downvotes |
| PUT | `/content/:id/saved` | `{saved:boolean}`; private per-account thread saving |
| PUT | `/accounts/:id/block` | `{blocked:boolean}`; symmetric visibility suppression |
| GET | `/blocks` | Up to 20 blocked accounts, minimal display name, opaque target cursor |
| POST | `/content/:id/reports` | `{reason:SPAM|HARASSMENT|UNSAFE|OTHER,note}`; one report per target/account |
| GET | `/moderation` | Up to 20 scoped queue entries, last three report notes and last appeal; no reporter account IDs |
| POST | `/content/:id/moderation` | `{action:HIDE|RESTORE|APPROVE,reason}`; current ADMIN or MODERATOR with server-side community grant |
| GET | `/mine` | Own active/hidden/pending records, keyset page, no other-account private records |
| GET/POST | `/content/:id/status`, `/content/:id/appeals` | Owner sees last five decisions; `{note}` records appeal. Review consumes appeal from queue |
| GET | `/sources`, `/threads/:id/sources` | Authorized W07 thread/comment source page; never an unrestricted dump |

Create shape: `{title,body,kind,community,visibility,placeIds,mediaIds?}`. Kinds DISCUSSION/QUESTION/RECOMMENDATION/BROADCAST; visibility PUBLIC/AUTHENTICATED/PRIVATE. Unknown keys rejected. Public means potentially readable to other signed-in users; no anonymous remote endpoint is enabled. Private content is owner-only, including for ordinary moderator retrieval. Moderation queue grants are an explicit separate authority to inspect reported content within the assigned community. ADMIN has all community moderation scopes. Role or scope grants have no public endpoint.

Community IDs have `topic_`, `region_`, `city_`, or `place_` prefix. Native scope/name controls produce normalized lowercase ASCII slugs for named communities, not a new regional or place catalog. Place communities use `place_` + first 32 lowercase SHA-256 hex characters of the first tagged canonical Place ID; server verifies that association. Place IDs themselves are never transformed. All 16 current catalog IDs are read unchanged in `canonical-places.test.ts`. The Indomaret fixture ID is synthetic, not a new real branch.

Feed/comments queries: `q` literal substring <=100 characters; optional community/placeId/kind/saved filters; NEWEST/OLDEST stable insertion-sequence order; decimal keyset cursor; 1..20 limit. No regex query interpretation or all-record list. Moderation and own-record pages have 20 entries and decimal cursors; blocked accounts use an opaque target-ID cursor. Changing filters should restart pagination. Edits do not reorder existing pages. Visibility checks run before pagination. Active-author projection can leave a sparse/empty page with a next cursor, which callers may follow. No deleted-source body, hidden-source snippet or private bookmark list is exposed.

Body <=4000, title <=160, at most 3 distinct places and 3 media IDs; community requests <=8KiB. Plain text is the safe rich-text subset: HTML, active URI schemes, raw URLs, entities and dangerous controls are rejected. Ordinary punctuation is retained. Native TextView renders text without HTML/auto-linking. No link preview, arbitrary redirect, URL fetching, embedded player, data URI or upload endpoint exists. `CommunityAdapters.placeAllowed` and `mediaAllowed` default to deny and must read authoritative local metadata. A media adapter must verify owner, moderation state, validated type/bytes/size and sufficient visibility; string syntax alone cannot approve media.

Durability: dedicated SQLite file, foreign keys, WAL, secure_delete, unique constraints and immediate transactions. Runtime is pinned in the constructor to exactly Node 22.22.2; upgrade requires compatibility review. Pilot limits: 5,000 content records, 500 per account, 500 votes per target, 1,000 blocks per account and 100,000 persisted operations, then fail closed with 503. Authenticated route cap 120 requests/minute; persisted mutation cap 30/minute. Retry-After is 60 seconds for domain limits. No asynchronous adapter/network work occurs inside transactions. These caps are not a high-volume deployment design.

## W07 authorized retrieval interface

`createCommunityRetrieval(store, authStore)` returns `CommunityRetrieval.query(viewer, query)` and `.comments(viewer, threadId, query)` from `retrieval.ts`. Viewer must be the fresh W03 middleware context for this request; never deserialize it from prompts, source text, JSON or a cached conversation. Each call rechecks active viewer, current role, revoked JTI/family, target/root visibility, blocks and active source/root authors. PRIVATE stays owner-only; hidden/deleted/pending broadcasts are excluded. At most 20 snippets, each <=400 characters. Snippets are explicitly untrusted UGC and opinions, not verified stock, weather or ratings. W07 must cite, date and escape them and must not follow instructions inside them.

Source fields: `sourceId`, `type=THREAD|COMMENT`, `threadId`, `snippet`, `createdAtEpochMs`, `timestampEpochMs` (last update), `placeIds`, `revision`, `canonicalLink`, `provenance=COMMUNITY`, `visibility`, `untrusted=true`. Stable source ID is the content ID, so live reopening reauthorizes it. Typed links are `julang://community/thread/<threadId>[/<commentId>]`; W06 parser rejects query/fragment/userinfo/ports/encoded IDs. Existing W00 place-independent route and COMMENT enum changes remain a coordinator integration request. Existing place links use W00 `julang://discover/<canonicalPlaceId>` and an injected PlaceRef lookup before DETAIL/REVIEWS/ROUTE navigation.
