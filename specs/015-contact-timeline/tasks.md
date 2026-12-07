---
description: "Task list for A Contact's Whole Timeline"
---

# Tasks: A Contact's Whole Timeline

**Input**: Design documents from `specs/015-contact-timeline/`

**Prerequisites**: plan.md, spec.md, research.md, data-model.md, contracts/api.md, contracts/screen.md,
quickstart.md

**Tests**: Required by the constitution (Principles III and IV): JVM unit tests for every pure
function, repository and view model, covering every screen state and journey. No UI tests.

**Organization**: Tasks are grouped by user story so each can be implemented and tested on its own.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies)
- **[Story]**: Which user story the task belongs to (US1, US2, US3)

Paths: `main/` = `app/src/main/java/com/monicahq/android/`, `test/` =
`app/src/test/java/com/monicahq/android/`, `res/` = `app/src/main/res/`.

---

## Phase 1: Setup (Shared Infrastructure)

**Purpose**: Test fixtures the stories' tests depend on.

- [X] T001 Extend the fake instance in `test/FakeMonica.kt`: on `GET /vaults/{v}/life-events?contact=`, honour `slice` (`upcoming`: dated on or after a settable `today`, nearest first; `past`: before it; a year: that year before `today`; anything else → 422) and `life_event_type` (match `attributes.life_event_type.id` of the fixture JSON), then page; add `GET /vaults/{v}/life-event-slices?contact=[&life_event_type=]` answering upcoming, past, then each year newest first with `count`/`total` and `meta.today`; add `GET /life-event-categories` and `GET /life-event-types` from settable lists, paged; 404 for an unknown contact as today (contracts/api.md)
- [X] T002 [P] Add life event fixture builders with a date, a precision, a type id and participants (JSON as the instance writes it) in `test/contact/ContactJson.kt`

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: The kept part, the shared mapping, the paging helper and the route: needed by every story.

**⚠️ CRITICAL**: No user story work can begin until this phase is complete.

- [X] T003 Add `ContactPart.WholeTimeline("whole_timeline")`, `TimelineSlice` and `WholeTimeline : ContactPartContent` (`@SerialName("whole_timeline")`) per data-model.md `WholeTimeline.events`, `WholeTimeline.nextPage`, `WholeTimeline.total`, `WholeTimeline.slices`, `WholeTimeline.today`, `TimelineSlice.slice`, `TimelineSlice.count` in `main/contact/ContactPage.kt`
- [X] T004 Make `ContactViewModel.LISTED_PARTS` the explicit list `Pages, Reminders, Relationships, Groups, Timeline` (data-model.md `ContactPart`) in `main/contact/ContactViewModel.kt`, and update the part list assertion in `test/contact/ContactPageTest.kt`
- [X] T005 Extract the per-event mapping of `LifeEventList.toTimeline` into a shared `toShown(contactId)` (same dropping rules, data-model.md `LifeEventShown`) and make the life event list DTOs `internal` for reuse in `main/contact/ContactRepository.kt`; existing `test/contact/ContactRepositoryTest.kt` stays green
- [X] T006 [P] Generalise `shouldLoadMore(lastVisibleIndex, loaded, hasNext, loading)` (data-model.md "Pure functions") in `main/contact/People.kt`, update its caller in `main/contact/PeopleViewModel.kt` and its tests in `test/contact/PeopleTest.kt`
- [X] T007 Add `ContactTimelineDestination(vaultId, contactId, contactName)` and its `composable` (placeholder route call wired in US1) in `main/SignedInApp.kt`; add `onTimeline: (String) -> Unit` to `ContactRoute` and `seeWholeTimeline` to `ContactActions` in `main/contact/ContactScreen.kt` (contracts/screen.md "Route")

**Checkpoint**: Foundation ready; the contact screen behaves as before.

---

## Phase 3: User Story 1 - Read a contact's whole timeline (Priority: P1) 🎯 MVP

**Goal**: "See the whole timeline" opens a screen listing every life event, newest first, in an
"Upcoming" section then one per year with the instance's counts, loading pages while scrolling.

**Independent Test**: A contact with 60 life events over 8 years: tap "See the whole timeline"; scroll
to the end; all 60 show once, no year heading repeated, counts match the instance's.

### Tests for User Story 1 ⚠️ (write first, see them fail)

- [X] T008 [P] [US1] Test `timelineSections`: split on `today` (an event dated today is upcoming), one section per year across pages, counts from slices, fallback to loaded rows when a slice is missing, `periodChoices` All count, in `test/contact/ContactTimelineTest.kt`
- [X] T009 [P] [US1] Test `ContactTimelineRepository.firstPage`/`nextPage` against `FakeMonica`: page 1 + slices make one `WholeTimeline`; next page appends and drops duplicates; an empty page ends the list (`nextPage` null); either call failing fails the load; 404 removes the contact's kept parts and answers `NotFound`; signed out → `Discarded`, in `test/contact/ContactTimelineRepositoryTest.kt`
- [X] T010 [P] [US1] Test `ContactTimelineViewModel` states and journey: Loading → Loaded; `NothingYet` empty; `Failed` with Try again; `ContactNotFound`; `visibleUntil` near the end loads the next page once; a failed next page keeps rows and sets `loadMoreError`; `tryAgainLoadMore`, in `test/contact/ContactTimelineViewModelTest.kt`

### Implementation for User Story 1

- [X] T011 [US1] Create `main/contact/ContactTimeline.kt`: `TimelineFilter` (data-model.md `TimelineFilter.slice`, `TimelineFilter.typeId`), `TimelineSection`, `SectionHeading`, `timelineSections`, `periodChoices`, and `ContactTimelineUiState` / `TimelineListState` with derived `sections` and `empty` (data-model.md "UI state")
- [X] T012 [US1] Create `main/contact/ContactTimelineRepository.kt`: `cached`, `firstPage`, `nextPage` per contracts/api.md (page 1 and slices in parallel, `per_page=25`, dedupe, owner taken before the call, unfiltered answer replaces the `WholeTimeline` part in `ContactCopy`, 404 → `contacts.remove`); wire it in `main/MonicaApplication.kt`
- [X] T013 [US1] Create `main/contact/ContactTimelineViewModel.kt`: one `StateFlow<ContactTimelineUiState>`, copy first then instance (research R5), `visibleUntil`, `tryAgain`, `tryAgainLoadMore`, factory from the route arguments and `SavedStateHandle`
- [X] T014 [US1] Make `LifeEventRow` `internal` and the year/section header take a label and a count in `main/contact/ContactOverviewScreen.kt`; activate "See the whole timeline" calling `actions.seeWholeTimeline`
- [X] T015 [US1] Create `main/contact/ContactTimelineScreen.kt`: `ContactTimelineRoute` + stateless `ContactTimelineScreen` (top bar with Back, title and name; count line; `LazyColumn` with stable keys, section headings as `heading()`, `LifeEventRow`; end rows for loading more and Try again; loading, empty, failed and not-found states) per contracts/screen.md "Layout" and "States"; previews of each state, light and dark
- [X] T016 [US1] Wire `ContactTimelineDestination` to `ContactTimelineRoute` and `onTimeline` from the contact route (pass the shown name) in `main/SignedInApp.kt` and `main/contact/ContactScreen.kt`
- [X] T017 [P] [US1] Add strings `timeline_title`, `timeline_upcoming`, `timeline_empty_title`, `timeline_empty_line`, count line, loading more, in `res/values/strings.xml` and `res/values-fr/strings.xml` (wording from the web's `lang/en.json` and `lang/fr_FR.json`, contracts/screen.md "Strings")

**Checkpoint**: US1 works on its own; it is a mergeable increment.

---

## Phase 4: User Story 2 - Narrow the timeline by period and event type (Priority: P2)

**Goal**: Period and Event type choices, each reloading from page 1 with the instance's counts, and
"Clear filters".

**Independent Test**: Contact with events in 2019, 2023, 2024 of types Meal and Trip: choose 2023 →
only 2023 with its count; then Trip → only 2023's trips; "Clear filters" → all back.

### Tests for User Story 2 ⚠️

- [X] T018 [P] [US2] Test `eventTypeGroups` (category order, types by position, empty categories dropped, unknown category last) and `periodChoices` with years, in `test/contact/ContactTimelineTest.kt`
- [X] T019 [P] [US2] Test repository filters: `slice` and `life_event_type` sent on the list and the slices; filtered answers not kept in the copy; `eventTypes` reads every page of categories and types; a 422 on `slice`, in `test/contact/ContactTimelineRepositoryTest.kt`
- [X] T020 [P] [US2] Test view model: `choosePeriod`/`chooseType` reload from page 1 and update counts; same choice again only closes the sheet; `NothingMatches` empty; `clearFilters`; types `Unavailable` on failure keeps Period working; a 422 on a year falls back to All; filters restored from `SavedStateHandle` (rotation, FR-012), in `test/contact/ContactTimelineViewModelTest.kt`

### Implementation for User Story 2

- [X] T021 [US2] Add `EventTypeGroup`, `EventTypeChoice`, `eventTypeGroups` (data-model.md `EventTypeGroup.category`, `EventTypeGroup.types`, `EventTypeChoice.id`, `EventTypeChoice.name`) and `NothingMatches` to `main/contact/ContactTimeline.kt`
- [X] T022 [US2] Add `eventTypes()` and the `slice` / `life_event_type` parameters (kept only when unfiltered) to `main/contact/ContactTimelineRepository.kt` per contracts/api.md
- [X] T023 [US2] Add `types` state, `openSheet`, `choosePeriod`, `chooseType`, `clearFilters`, `closeSheet` and the saved filter to `main/contact/ContactTimelineViewModel.kt`
- [X] T024 [US2] Add the filters row (two `FilterChip`s with their value, "Clear filters"), the Period and Event type `ModalBottomSheet`s with radio rows and headings, the "Nothing matches" state and the polite live count line to `main/contact/ContactTimelineScreen.kt` per contracts/screen.md "Sheets" and "Accessibility"; previews with filters set
- [X] T025 [P] [US2] Add strings `timeline_period`, `timeline_event_type`, `timeline_all`, `timeline_all_event_types`, `timeline_past`, `timeline_years`, `timeline_clear_filters`, nothing-matches line, in `res/values/strings.xml` and `res/values-fr/strings.xml`

**Checkpoint**: US1 and US2 both work.

---

## Phase 5: User Story 3 - The timeline offline (Priority: P2)

**Goal**: The unfiltered timeline last loaded shows offline with the "not up to date" notice; further
pages and filters say they need a connection; pull down refreshes.

**Independent Test**: Open a timeline online and scroll two pages; go offline, relaunch, open it: the
same events show with the notice.

### Tests for User Story 3 ⚠️

- [X] T026 [P] [US3] Test repository copy: `cached` returns the kept part with its date; a `nextPage` unfiltered rewrites the part with every row loaded; erased with the contact on 404 and with the whole copy at session end (via `FakeOfflineCopy`), in `test/contact/ContactTimelineRepositoryTest.kt`
- [X] T027 [P] [US3] Test view model offline: copy shown at once then replaced; instance unreachable → `Loaded(staleSince)`; `moreNeedsConnection` and no next page asked; a filter chosen while stale reverts and sets `filterNeedsConnection`; no copy + offline → `Failed`; `refresh` success and failure (`refreshError`, rows kept), in `test/contact/ContactTimelineViewModelTest.kt`

### Implementation for User Story 3

- [X] T028 [US3] Add stale handling, `moreNeedsConnection`, `filterNeedsConnection` (+ `messageShown`), `refresh` and `refreshErrorShown` to `main/contact/ContactTimelineViewModel.kt` and the derived fields to `main/contact/ContactTimeline.kt` (data-model.md "UI state", "State transitions")
- [X] T029 [US3] Add the stale notice, the "connect to load the rest" end row, the snackbar for filtering offline and for refresh errors, `PullToRefreshBox` and the Refresh accessibility action to `main/contact/ContactTimelineScreen.kt`; previews stale
- [X] T030 [P] [US3] Add strings `timeline_filter_needs_connection`, `timeline_more_needs_connection` in `res/values/strings.xml` and `res/values-fr/strings.xml`

**Checkpoint**: All stories work independently.

---

## Phase 6: Polish & Cross-Cutting Concerns

- [X] T031 Run the `accessibility-reviewer` agent on the changed screens and fix what it finds in `main/contact/ContactTimelineScreen.kt` and `main/contact/ContactOverviewScreen.kt`
- [X] T032 [P] Add the feature to `docs/FEATURES.md` (feature-documentator skill)
- [X] T033 Run `./gradlew spotlessApply lintDebug testDebugUnitTest koverVerifyDebug assembleDebug` and fix any failure
- [ ] T034 Run the quickstart.md hand checks on an emulator (TalkBack, largest font, Accessibility Scanner, English and French, offline)

---

## Dependencies & Execution Order

### Phase Dependencies

- **Setup (Phase 1)**: no dependency.
- **Foundational (Phase 2)**: after Setup; blocks every story.
- **US1 (Phase 3)**: after Foundational.
- **US2 (Phase 4)** and **US3 (Phase 5)**: after US1 (they extend its repository, view model and
  screen files); independent of each other in behaviour, but they touch the same files, so run them
  one after the other.
- **Polish (Phase 6)**: after the stories wanted.

### Within Each Story

Tests first (failing) → `ContactTimeline.kt` → repository → view model → screen → strings.

### Parallel Opportunities

- T001 and T002; T006 with T003–T005.
- In each story, its test tasks ([P]) together, and its strings task alongside the code.
- T032 alongside T031.

## Parallel Example: User Story 1

```bash
Task: "Test timelineSections in test/contact/ContactTimelineTest.kt"
Task: "Test the repository's pages in test/contact/ContactTimelineRepositoryTest.kt"
Task: "Test the view model's states in test/contact/ContactTimelineViewModelTest.kt"
Task: "Add US1 strings in res/values/strings.xml and res/values-fr/strings.xml"
```

---

## Implementation Strategy

### MVP First (User Story 1 Only)

1. Phases 1 and 2.
2. Phase 3 (US1): the whole timeline, paged.
3. Stop and validate with quickstart.md steps 1, 2 and 6.

### Incremental Delivery

1. Foundation → US1 (MVP) → US2 (filters) → US3 (offline) → Polish.
2. The pull request needs all three: the constitution makes offline reading part of done.

## Notes

- Commit after each task or logical group, on `2026-12-07-contact-timeline`, Conventional Commits
  (`feat(contacts): …`), never on `main`.
- No `!!`, every text in resources, dispatchers injected.
