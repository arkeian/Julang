# W06 execution, 2026-12-08
Base d9a08c577b6264882e4de116ea950ea4adda3629; runtime contracts v1. Existing SOURCE_AUDIT.md and ledger history preserved. User explicitly authorized execution without additional agents or commits.

1. S1: durable SQLite domain, strict schemas, authenticated read/create/reply; test first.
2. S2: revision/owner mutation, atomic votes/saves, block/report/moderation, authorized retrieval, durable idempotency and limits; negative tests.
3. S3: native Java transport, SQLite cache/outbox and feed/detail/composer with W01 tokens and W03 session; JVM and compile probes.
4. S4: synthetic migration dry-run/apply/rollback/counts, fixture place links, policy and security contracts.
5. S5: scoped verification, package gate, evidence, honest ledger and coordinator integration requests. Device capture remains BLOCKED per coordinator, no invented images.

## Decisions
Use additive W06 registrar; never mount legacy routes. Node 22.22.2 node:sqlite (exact tagged official docs checked) avoids a new native npm dependency; API remains experimental, synchronous, single process. WAL, 100ms busy timeout, max 20/page, 4k bodies, 8k request cap, indexed authorization predicates; no network/file work inside transactions. No production enablement until durable W03 identities and deletion participants are wired. An isolated fixture test uses actual W03 middleware and synthetic users.

Plain text is the safe rich-text subset: reject HTML/active schemes/URLs; place links and authorized media IDs are structured. No previews, URL fetching, upload or copied assets. Place lookup is injected, canonical IDs unchanged; no place table. Broadcasts await moderator approval and edits reset approval. No deletion from votes. Moderation policy v1 is a pilot proposal requiring coordinator/owner approval before production; reports, scoped moderator grants, rationale and author appeal supported.

Native layout: an editorial conversation feed with a compact “Ruang bersama” header, clear type/community labels, readable rows, bottom compose/sync action, W01 tactile controls and semantic colors. Detail exposes explicit reply/save/vote/report/block and owner edit/delete; no gesture-only operations. No proprietary mascot copied; shared mascot integration is requested. SQLite uses noBackupFilesDir, no seeds in main assets. Pending writes are explicit, idempotent and account-bound; rejected writes require edit/discard rather than silently claiming success.
