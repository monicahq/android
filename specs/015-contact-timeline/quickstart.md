# Quickstart: validating a contact's whole timeline

## Prerequisites

- A Monica instance and an account with a vault holding a contact with **more than 25** life events
  over several years, at least one dated in the future, of at least two types (e.g. Meal, Trip).
- A second contact with no life event.
- JDK 21 via `mise`, an emulator or device (API 28+).

## Automated checks

```sh
./gradlew spotlessApply lintDebug testDebugUnitTest koverVerifyDebug assembleDebug
```

Unit tests to expect green (names indicative):

- `ContactTimelineTest`: `timelineSections` (upcoming split on `today`, one heading per year across
  pages, slice counts, missing slice), `periodChoices`, `eventTypeGroups`, `shouldLoadMore`.
- `ContactTimelineRepositoryTest` (against `FakeMonica`): first page + slices, next page appends
  without duplicates, empty page ends, filtered answers not kept, unfiltered kept, 404 erases the
  contact's parts, types across pages.
- `ContactTimelineViewModelTest`: every `ContactTimelineUiState` (loading, loaded, stale, empty,
  nothing matches, failed, not found), filter change, clear, offline filter refused, load more and its
  failure, refresh and its failure, rotation (saved filter).
- `ContactViewModelTest` / `PeopleViewModelTest`: still green (listed parts, generalised paging).

No UI tests (constitution IV).

## By hand (emulator)

1. Open the contact → Overview → **See the whole timeline**: the screen opens titled with the name;
   "Upcoming" first, then years, each with its count.
2. Scroll to the end: further pages load; every life event appears once; no year heading repeats.
3. **Period → 2023**: only 2023, count line "2023 · n entries". **Event type → Trip**: only trips.
   **Clear filters**: everything back.
4. Rotate with filters set: same filters and list.
5. Airplane mode, relaunch, open the same timeline: the copy shows with "Not up to date"; the end says
   a connection is needed; choosing a filter says so and keeps the list.
6. The contact without life events: "Nothing on {name}’s timeline yet".
7. TalkBack: headings navigable, chips and radio rows read their state, a filter change is announced.
   Font size at maximum: nothing cut. Accessibility Scanner: no blocking issue. Same in French.
