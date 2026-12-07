# Data Model: A Contact's Whole Timeline

All types live in `contact/`. Serializable ones are kept in the offline copy as JSON (research R5).

## Kept on the phone

### `LifeEventShown` (existing, unchanged)

The Overview's row: `id`, `name`, `happenedOn` (ISO date), `precision`, `location?`, `narrative?`,
`participants` (other names, in order, without the contact). The whole timeline uses the same mapping
(`LifeEventList.toTimeline`'s per-event part, extracted as `LifeEvent.toShown(contactId)`). A life
event missing its id, name or a valid date is left out, as today.

### `TimelineSlice` (new, serializable)

| Field | Type | From |
|---|---|---|
| `slice` | `String` | `data[].slice`: `upcoming`, `past` or a four-digit year |
| `count` | `Int` | `data[].count`: under the contact and the chosen type |

Rules: kept in the API's order (upcoming, past, then years newest first). An unknown `slice` value is
dropped. `isYear` = four digits.

### `WholeTimeline` (new, `ContactPartContent`, `@SerialName("whole_timeline")`)

| Field | Type | Meaning |
|---|---|---|
| `events` | `List<LifeEventShown>` | every row loaded so far, in the instance's order, no duplicate id |
| `nextPage` | `Int?` | the page to ask next; null when the list is complete |
| `total` | `Int` | `meta.total` of the list (at least `events.size`) |
| `slices` | `List<TimelineSlice>` | the periods and their counts |
| `today` | `String` | `meta.today` of the slices, ISO date: what is upcoming |

`part` = `ContactPart.WholeTimeline` (stored `"whole_timeline"`). Only the unfiltered list is kept.
Erased with the contact's other parts (404) and with the whole copy (session end, 30 days).

### `ContactPart` (existing)

Gains `WholeTimeline("whole_timeline")`. `ContactViewModel.LISTED_PARTS` becomes the explicit list
`Pages, Reminders, Relationships, Groups, Timeline` so the contact screen does not load it.

## Not kept

### `TimelineFilter`

| Field | Type | Meaning |
|---|---|---|
| `slice` | `String?` | null = All; else a `TimelineSlice.slice` |
| `typeId` | `String?` | null = All event types |

`isSet` = either is non-null. Saved in the `SavedStateHandle` (FR-012).

### `EventTypeGroup` / `EventTypeChoice`

`EventTypeGroup(category: String, types: List<EventTypeChoice>)`, `EventTypeChoice(id, name)`: built
from categories (`id`, `name`, `position`) and types (`id`, `life_event_category_id`, `name`,
`position`), categories in their order, types by `position` inside each; a type whose category is
unknown goes last under no heading; empty categories are dropped. Read online only.

## Pure functions (`ContactTimeline.kt`, unit tested)

- `timelineSections(events, slices, today, filter): List<TimelineSection>`: groups loaded rows into
  sections in order. A row dated on or after `today` goes to the **Upcoming** section (count = the
  `upcoming` slice); the others to their year (count = that year's slice, or the rows loaded when the
  slice is missing). One section per key even across pages.
  `TimelineSection(heading: SectionHeading, count: Int, events: List<LifeEventShown>)`,
  `SectionHeading = Upcoming | Year(Int)`.
- `periodChoices(slices): PeriodChoices`: All, then the non-year slices (Upcoming, Past), then the
  years; each with its count. All's count = upcoming + past.
- `eventTypeGroups(categories, types): List<EventTypeGroup>` (above).
- `shouldLoadMore(lastVisibleIndex, loaded, hasNext, loading)`: the People helper, generalised from
  `PeopleList` to these four values; People calls it with its list's.

## UI state (`ContactTimelineUiState`)

| Field | Type | Notes |
|---|---|---|
| `contactName` | `String` | from the route |
| `filter` | `TimelineFilter` | |
| `list` | `TimelineListState` | `Loading`, `Loaded(timeline: WholeTimeline, staleSince: Long?)`, `ContactNotFound`, `Failed(error)` |
| `types` | `TypesState` | `Loading`, `Loaded(groups)`, `Unavailable` (offline or failed) |
| `loadingMore` | `Boolean` | |
| `loadMoreError` | `AuthError?` | "Try again" row at the end |
| `refreshing` | `Boolean` | |
| `refreshError` | `AuthError?` | said once |
| `filterNeedsConnection` | `Boolean` | a filter chosen offline: said once, copy kept (FR-014) |
| `openSheet` | `FilterSheet?` | `Period`, `EventType` or null |

Derived: `sections` (`timelineSections`), `periods` (`periodChoices`), `empty`:
`NothingYet` (no filter, no row) or `NothingMatches` (filter set, no row), and `moreNeedsConnection`
(`staleSince != null && nextPage != null`: the end of the list says a connection is needed).

## State transitions

```text
open ──► Loading ──copy?──► Loaded(stale = syncedAt) ──instance answers──► Loaded(stale = null)
                 └─no copy, instance fails──► Failed ──Try again──► Loading
instance 404 ──► ContactNotFound (copy of the contact erased)
filter changed (online) ──► Loading ──► Loaded(filtered, not kept)
filter changed (offline answer) ──► filter reverts, filterNeedsConnection = true, copy kept
scroll near end ──► loadingMore ──► rows appended | loadMoreError
pull / Refresh action ──► refreshing ──► page 1 + slices replaced | refreshError (rows kept)
```
