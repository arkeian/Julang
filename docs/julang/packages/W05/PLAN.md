# W05 bounded execution

Base d9a08c577b6264882e4de116ea950ea4adda3629; contract v1. Work stays uncommitted in W05 owned paths.

1. Canonical directory: load existing culture_places.json once through an immutable repository; preserve IDs/provider namespace; unknown verification/rights remain unknown. Test malformed/absent data, mapping collision, filters and consumers. Do not duplicate the production catalog or import legacy ratings.
2. Isolated places registrar: W03 auth/envelopes/rate limits; durable single-process state with atomic file replacement; reviews 1–5, one per account/place, edits/deletion/reporting; explicit corrections. PNG-only media validation/decoding/reencoding and thumbnails, owner/private pending moderation, deletion. Test negative cases and persistence.
3. Native discovery/detail + local recognition: W01 tokens, Java Views, search/filter, contextual typed callbacks; CameraX, Photo Picker, synthetic demo; label confidence only. Authenticated review client using W03 token refresh; account-scoped public cache, no unapproved offline write queue/saves. Shared shell/router registration is requested, not edited.
4. Compile/scoped tests, package gate, independent review, actual evidence index/requirements/handoff. Hardware/sandbox failures remain blockers.

Decisions: use existing dependencies and platform APIs. Offline catalog is bundled; review writes require a connection and an explicit retry with the same idempotency key. No proprietary reviews/geodata import; no photo reuse until per-file rights are verified. No remote inference until consented server integration exists. Rejected: adding another database stack, trusting ML labels as place IDs, inferring timezone by longitude, name-based merges, raw uploads or a server-supplied arbitrary image URL.

Discovery composition: spacious editorial header → search → horizontal categories → simple outlined place rows with original line illustration → detail with source/unknown facts → contextual action row → community reviews. Avoid stock-photo rights risk and decorative perpetual motion. Empty state invites a new search, with honest missing-source text.
