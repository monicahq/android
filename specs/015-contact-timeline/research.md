# Research: A Contact's Whole Timeline

All decisions below come from the spec, the existing code (`contact/`, `offline/`, People list) and
the Monica API docs (`resources/docs/api/22-life-events.php`, `18-life-event-categories.php`,
`19-life-event-types.php`). No unknown is left.

## R1. Which endpoints

- **Decision**: `GET /vaults/{vault}/life-events?contact={id}[&slice=][&life_event_type=]&page=&per_page=25`
  for the list; `GET /vaults/{vault}/life-event-slices?contact={id}[&life_event_type=]` for the period
  choice, the year counts and `meta.today`; `GET /life-event-categories` and `GET /life-event-types`
  (`per_page=100`, every page) for the Event type choice.
- **Rationale**: all exist; the instance filters, orders and counts. The app never counts or filters
  life events itself (constitution, product context).
- **Alternatives**: loading the whole timeline once and filtering on the phone. Rejected: unbounded
  for large timelines (SC-003) and re-implements the server's rules (what "upcoming" means, the key
  owner's today).

## R2. Upcoming and past under "All"

- **Decision**: with no period chosen the list is asked without `slice`, which the API answers newest
  first: upcoming life events (furthest first), then past ones. A life event dated on or after the
  slices' `meta.today` is drawn under an "Upcoming" heading with the `upcoming` slice's count; the
  others under their year with that year's slice count. Choosing Upcoming asks `slice=upcoming`, which
  the API orders nearest first.
- **Rationale**: one list, one cursor, no merge of two paged lists. `meta.today` is the instance's
  today in the person's time zone, so the split matches the web, whatever the phone's clock.
- **Alternatives**: two paged lists (upcoming then past) concatenated. Rejected: two cursors, two
  failure points, for an ordering detail.

## R3. Year headings across pages

- **Decision**: headings are computed by a pure function over all rows loaded so far
  (`timelineSections(rows, slices, today)`), so a year split across pages has one heading. The count
  shown is the slice's count (the whole year under the chosen type), not the rows loaded.
- **Rationale**: a count of loaded rows would grow while scrolling and lie in the meantime. The slice
  count is the web's ("2024 · 9 entries").
- **Alternatives**: the Overview's `timelineYears` (counts loaded rows). Kept for the Overview, where
  only five rows show.

## R4. Paging and duplicates

- **Decision**: same as `PeopleRepository.page`: page *n* is appended to the rows loaded, a life event
  already loaded is dropped, an empty page ends the list, and the next page is asked when one of the
  last rows becomes visible (`shouldLoadMore`, already in the People code). 25 per page.
- **Rationale**: proven pattern, already tested; FR-005, SC-005.

## R5. Offline copy

- **Decision**: a new part of the contact's copy, `ContactPart.WholeTimeline` (`"whole_timeline"`),
  holding the unfiltered rows loaded so far, `nextPage`, the slices and `today`. Stored through the
  existing `ContactCopy` (`contact_parts` table, JSON column): no schema change, no migration. Written
  only for the unfiltered list. The contact screen's `LISTED_PARTS` becomes an explicit list so it
  does not start loading this part.
- **Rationale**: the copy already erases a contact's parts on 404 and everything at session end and
  after 30 days (Principle VIII, one place). The People list keeps its unfiltered pages the same way.
- **Alternatives**: a new table and DAO. Rejected: migration and erase code for the same behaviour.

## R6. Contact name in the title

- **Decision**: the route carries the name the contact screen shows (`ContactTimelineDestination(vaultId,
  contactId, name)`).
- **Rationale**: it is already on screen, survives process death in the back stack, and costs no
  request. A rename while the timeline is open shows on return to the contact.
- **Alternatives**: reading the contact's header part. Rejected: one more read for a title.

## R7. Filter controls

- **Decision**: two `FilterChip`s under the top bar ("Period: All", "Event type: All event types"),
  each opening a `ModalBottomSheet` listing its choices as radio rows (years under a "Years" heading,
  types under their category heading), plus a "Clear filters" text button when one is set.
- **Rationale**: Material 3, the reminder sheet already uses a modal bottom sheet; radio rows give
  TalkBack a name, role and selected state; long lists scroll; text scales to 200 %. A dropdown menu
  handles long grouped lists and large fonts poorly.

## R8. Event types

- **Decision**: loaded once per screen online, from categories and types, every type of the account
  grouped by category in the account's order (retired ones included); not kept offline (filters need
  the instance anyway, FR-014). Categories without types are left out. If they fail, the Event type
  chip is inactive and Period still works.
- **Rationale**: the API has no "types used in this vault" listing; retired types still name old life
  events. Rate limit: opening the screen costs four requests (list, slices, categories, types).

## R9. "With … and you"

- **Decision**: not shown; rows say "With {others}" as the Overview does.
- **Rationale**: `participants` does not mark which contact is the person using the app, so "you"
  cannot be told apart without another endpoint. Noted in the spec's Assumptions.

## R10. Navigation and scroll position

- **Decision**: `ContactTimelineDestination` above `ContactDestination`; the Overview's button calls
  `onTimeline`. Back pops; the contact screen's list state is saved by the back stack.
- **Rationale**: same as `ContactEditDestination`; FR-001.
