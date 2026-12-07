# Implementation Plan: A Contact's Whole Timeline

**Branch**: `2026-12-07-contact-timeline` | **Date**: 2026-12-07 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `specs/015-contact-timeline/spec.md`

## Summary

"See the whole timeline" on a contact's Overview opens a new screen listing every life event the
contact took part in, page by page (25 at a time) as the person scrolls, in sections "Upcoming" then
one per year, each with the instance's count. Two filter chips, **Period** (All, Upcoming, Past,
years) and **Event type** (types grouped by category), open bottom sheets; "Clear filters" resets
them. Everything comes from existing endpoints: `GET …/life-events?contact=` (with `slice`,
`life_event_type`, `page`), `GET …/life-event-slices?contact=`, `GET /life-event-categories`,
`GET /life-event-types`. The unfiltered list loaded so far is kept in the encrypted offline copy as a
new contact part (no schema change) and shown offline with the "not up to date" notice. One
`ContactTimelineViewModel`, one `ContactTimelineRepository`, one stateless screen.

## Technical Context

**Language/Version**: Kotlin (built into AGP 9), JDK 21

**Primary Dependencies**: Jetpack Compose, Material 3 (`FilterChip`, `ModalBottomSheet`,
`PullToRefreshBox`), Navigation Compose (type-safe routes), kotlinx.serialization. Nothing added.

**Storage**: the encrypted offline copy (Room + SQLCipher), `contact_parts` table: new part
`whole_timeline` (JSON). No migration. Filtered lists and event types are not kept.

**Testing**: JUnit + `kotlinx-coroutines-test`; repository tests against `FakeMonica`
(MockWebServer); view model tests with the fake instance and `FakeOfflineCopy`; pure functions tested
directly. No UI tests.

**Target Platform**: Android, minSdk 28, targetSdk 37

**Project Type**: mobile app (single `app` module)

**Performance Goals**: first rows at once from the copy, within 2 s online (SC-002); each further page
within 2 s (SC-003); only loaded rows in memory, `LazyColumn` with stable keys.

**Constraints**: sixty requests a minute shared with the web: opening costs four requests (page 1,
slices, categories, types), each further page one, each filter change two (page 1, slices). WCAG 2.2
AA. English and French.

**Scale/Scope**: one new screen with two sheets, ~15 new strings, four read calls, one new contact
part.

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| Principle | Check | Status |
|---|---|---|
| Product context | Same concepts and words as the web (Period, Event type, All event types, Clear filters, Upcoming, Past, ":count entries"); only existing endpoints; the instance filters, orders, counts and decides "today" | Pass |
| I. Simplicity | One repository, one view model, one screen; offline through the existing `ContactCopy` (no table); paging helper reused (generalised, two consumers); Overview row reused; no library | Pass |
| II. Android practices | UDF with one `StateFlow`; stateless screen; filters in `SavedStateHandle`; dispatchers as elsewhere; type-safe route | Pass |
| III. Unit tested | Pure functions (sections, periods, type groups, paging), repository (pages, duplicates, filters, copy, 404, types), view model (every state and event) | Pass |
| IV. No UI tests | None; previews of every state, light and dark; hand check (quickstart) | Pass |
| V. Native | Compose only | Pass |
| VI. Multilingual | All texts in `values` and `values-fr`, from the web's `lang/en.json` / `lang/fr_FR.json`; two texts the web lacks written in both | Pass |
| VII. Accessible | Headings, merged rows, radio rows with state, chips with value, live count line, Refresh action, 48 dp, 200 % text; `accessibility-reviewer`, Scanner, TalkBack before the PR | Pass |
| VIII. Offline | Unfiltered rows and counts kept per instance/account in the encrypted copy, shown with the notice; erased with the contact (404) and with the copy; filters and further pages need the instance and say so (spec FR-013–FR-016; filtering is a server-answered query, the named exception) | Pass |

Post-design re-check: all pass. No Complexity Tracking entry.

## Project Structure

### Documentation (this feature)

```text
specs/015-contact-timeline/
├── plan.md
├── research.md
├── data-model.md
├── quickstart.md
├── contracts/
│   ├── api.md            # endpoints used, mapping, repository functions
│   └── screen.md         # route, layout, states, sheets, strings, semantics
└── tasks.md              # /speckit-tasks
```

### Source Code (repository root)

```text
app/src/main/java/com/monicahq/android/
├── SignedInApp.kt                       # + ContactTimelineDestination; ContactRoute.onTimeline
├── MonicaApplication.kt                 # wires ContactTimelineRepository
├── contact/
│   ├── ContactPage.kt                   # + ContactPart.WholeTimeline, WholeTimeline, TimelineSlice
│   ├── ContactRepository.kt             # LifeEvent → LifeEventShown mapping extracted (shared)
│   ├── ContactTimeline.kt               # new: TimelineFilter, sections, periods, type groups, UI state (pure)
│   ├── ContactTimelineRepository.kt     # new: pages, slices, types, copy
│   ├── ContactTimelineViewModel.kt      # new
│   ├── ContactTimelineScreen.kt         # new: route, stateless screen, sheets, previews
│   ├── ContactOverviewScreen.kt         # "See the whole timeline" active; LifeEventRow internal
│   ├── ContactScreen.kt / ContactViewModel.kt  # onTimeline; LISTED_PARTS explicit
│   └── People.kt / PeopleViewModel.kt   # shouldLoadMore generalised
app/src/main/res/values/strings.xml, values-fr/strings.xml
app/src/test/java/com/monicahq/android/
├── FakeMonica.kt                        # + life events (filters, pages), slices, categories, types
├── contact/ContactTimelineTest.kt, ContactTimelineRepositoryTest.kt,
│   ContactTimelineViewModelTest.kt, ContactViewModelTest.kt, PeopleTest.kt
docs/FEATURES.md
```

**Structure Decision**: single `app` module, `contact` package, following the People list (paging,
copy of unfiltered pages) and the edit screen (route above the contact).

## Delivery order

1. Foundation: `WholeTimeline` part, shared mapping, repository first/next page + copy, route and
   active button.
2. P1 (US1): the screen with sections, paging, empty and error states. Mergeable on its own.
3. P2 (US2): filters, sheets, clear, saved state.
4. P2 (US3): offline: copy shown with notice, end row, filter refused offline, refresh.

## Complexity Tracking

No violation to justify.
