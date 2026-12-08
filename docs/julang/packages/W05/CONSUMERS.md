# Canonical directory consumer interface

The existing 16 catalog IDs stay unchanged. `borobudur` and `prambanan` are examples of existing identifiers, not synthetic community records. `fixtures/places/consumer_refs.json` contains reference-only examples and is never bundled as community content.

```java
// On a worker. Share this instance; do not copy it into a feature-specific database.
CanonicalPlaceRepository directory = AndroidPlaceDirectory.load(context);
PlaceRef tagged = directory.findById("borobudur");
PlaceRef providerRoundTrip = directory.findByProvider("julang_catalog", "borobudur");
// W04 PlaceCatalogSource = directory;
// W06 stores only tagged.getPlaceId() alongside its ThreadRef.
// W07 resolves source IDs through this directory and retains source/unknown timestamps.
ReworkDeepLink link = ReworkDeepLink.toPlace(ReworkTab.COMMUNITY, tagged.getPlaceId());
```

`listAll()` and search results are immutable. `search(query, category)` combines text and category; null/empty means all. `detail(id)` adds legacy description plus explicit unknown hours/contact/license and a media-reuse flag. Coordinates with an absent/invalid pair or legacy (0,0) sentinel become null. Timezone is not guessed from longitude. Unknown IDs return null; malformed catalog/duplicate ID import throws rather than silently hiding corruption. The loader returns one shared public bundled snapshot and does not hold account data.

`PlaceRef` uses existing v1 fields. `sourceNamespace=julang_catalog`, `sourceProviderId=original ID`, `provenance=PROVIDER_CACHED`; updated/verified times and timezone are null. The catalog is preserved, not newly verified. No OSM IDs or verification dates are invented. Current mapping history is only this preserved initial legacy mapping; external remapping and canonical merges are deliberately blocked pending a reviewed migration/redirect contract. Names never identify or merge places.

Backend registrar lists/searches the same catalog via `loadLegacyCatalog(path)`. `GET /api/v1/places` accepts `q`, `category`, `limit` 1–50 and scoped keyset cursor. Detail is `GET /:placeId`. Review read is `GET /:placeId/reviews`; own read/write is `GET/PUT /:placeId/reviews/mine`, with PUT body `{rating: 1..5, comment}`. DELETE uses `/:placeId/reviews/:reviewId`. All writes require W03 authentication and Idempotency-Key; body-supplied account IDs are rejected. Aggregates count ACTIVE reviews only; average is rounded to one decimal and null at count 0. One account/place has one review. Hidden-review holds survive delete/repost. Deleted mutation receipts retain only hashes/tombstones for 24h to reject resurrection by retry; account purge removes account-scoped receipts.

Photos: POST `/:placeId/photos`, raw static RGB/RGBA8 PNG <=2 MiB, sides <=2048 and <=1 megapixel. Android converts bounded JPEG/PNG/WebP inputs to stripped PNG. Headers: `X-Photo-Description` is URL-encoded UTF-8, `X-Photo-License` is CC0-1.0 or CC-BY-4.0. Attribution is captured from the authenticated profile. No filenames/storage paths are accepted. Pending output has v1 moderation FLAGGED / visibility PRIVATE. Only owner/staff may preview; staff approval sets ACTIVE/PUBLIC. GET `/:placeId/photos` paginates; `GET /media/:id/{image|thumbnail}` enforces visibility/active owner and no-store, never exposes raw upload metadata; DELETE `/media/:id` checks owner and removes both variants. No private photo disk cache exists on Android.

Reports: POST `/reports/{review|photo}/:id`, `{reason}`. Corrections: POST `/:placeId/corrections`, `{kind: correction|duplicate, duplicateOf: null|knownPlaceId, details}`. They enter a staff queue; names are never silently merged. Rate limits use W03 per-IP/account controls.

Offline policy: bundled catalog is available without network. Public review first pages have a bounded, memory-only 5-minute cache, explicitly stale on connection failure and discarded on account change. No offline write queue or saved-place feature has been approved. Explicit user retries preserve unchanged review draft keys; writes are never shown as confirmed on timeout. No remote AI inference is configured.
