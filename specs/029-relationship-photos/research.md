# Research: Photos of related people

## R1 - What the API gives today
Decision: add the information to the existing relationship resource.
Rationale: `RelationshipResource` returns only `id`, `slug`, `name`, `is_partial`, `role` for
`contact_a` / `contact_b`. `ContactResource` already returns `avatar_colour` and
`avatar {id, url}`; the app builds the photo address itself from the contact id
(`.../vaults/{vault}/contacts/{id}/avatar`) and only checks whether `avatar` is null.
Alternatives: (a) fetch every related contact to learn whether it has a photo (N+1 requests, slow,
fails offline-first rules); (b) try the photo address for every person and fall back on 404 (wasted
requests, noisy server logs); (c) a new endpoint (not needed, field is the smallest change).

## R2 - Shape of the new fields
Decision: same names and shape as `ContactResource`: `avatar_colour` (string) and `avatar`
(`{id, url}` or null), on both `contact_a` and `contact_b`.
Rationale: the Android and iOS parsers already know this shape; documentation can reuse the
wording of `06-contacts.php`. Purely additive, so older clients are unaffected.
Alternatives: a boolean `has_avatar` (smaller, but differs from every other resource).

## R3 - Server cost
Decision: eager-load `contactA.avatar` and `contactB.avatar` in `index`, `show`, `create`, `update`
(the private `relationship()` helper and the `index` query).
Rationale: `avatar` is a `BelongsTo`; without `with()` the list costs two extra queries per row.

## R4 - Privacy
Decision: no new check. Relationships never cross vaults (`RelationshipWouldCrossVaults`), and the
reader already reaches the person's photo through the contact's own address.
Alternatives: none needed.

## R5 - Android: where the photo address comes from
Decision: `ContactRepository.toLink` builds `avatarUrl` with the existing `client.avatarUrl(vaultId)`
when `avatar` is not null, exactly like `toHeader`. `LinkedPerson` gains `avatarColour` and
`avatarUrl` (both nullable, defaults null so cached copies and previews still decode).
Rationale: same convention as the header, people list and dashboard; one way to do it.

## R6 - Android: fetching
Decision: reuse `PhotoFetcher` in `ContactViewModel` with the `pictures`-style map already in
`ContactUiState` (or a dedicated `peoplePhotos` map keyed by address), fetching once the
relationships part is loaded. The composables receive `Avatar?` for the person.
Rationale: avoids a second mechanism; `PhotoFetcher` already de-duplicates and ignores failures,
which gives FR-007 and FR-008 for free. Memory only, so FR-009 holds.
Alternatives: Coil/Glide (new library, rejected by Principle I).

## R7 - Offline copy
Decision: `ContactRelationships.withoutPhotos()` clears `avatarUrl` of every `other`; `avatarColour`
is kept (it is not a photo, and keeps the initials the same colour offline).

## R8 - Accessibility
Decision: the avatar stays decorative; the row description (name, role, "partial") is unchanged.

## R9 - iOS
Decision: a follow-up spec in `../ios`, started once the Monica change is merged. iOS already reads
`avatar` for the header (`ContactPageResource.swift`) but not for relationships.
