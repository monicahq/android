# Implementation Plan: Contact Page

**Branch**: `2026-12-03-contact-page` | **Date**: 2026-12-03 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `specs/009-contact-page/spec.md`

## Summary

Tapping a person in People, in Search, or in another contact's family opens their contact screen.
It shows the design's Android frame:

- a top bar;
- a header with face, star, age and template, and badges;
- quick actions;
- a facts card;
- a pinned row of tabs: Overview, then the pages of **the contact's own template version**, then
  Relationships.

Overview has four blocks: Reminders (with filter chips), Immediate family, Groups and Timeline.

Everything template-driven comes from the new `GET /vaults/{v}/contacts/{c}/pages`. The app shows each
field's value **as the instance writes it**, and keeps the field type as a raw string. So a page,
section or field type the app has never seen still renders.

The screen is six parts that each load on their own and are each kept as one encrypted JSON row
(new table `contact_parts`, database v5), as the vault dashboard does. Write controls are shown but
inactive.

## Technical Context

**Language/Version**: Kotlin (AGP 9 built-in), JDK 21

**Primary Dependencies**: Jetpack Compose + Material 3 (`PrimaryScrollableTabRow`, `FilterChip`, `stickyHeader`), Navigation Compose (type-safe routes), Lifecycle ViewModel + `SavedStateHandle`, kotlinx.coroutines/Flow, kotlinx.serialization, Room + SQLCipher (existing copy), OkHttp via `ApiClient`. No new dependency.

**Storage**: the existing encrypted offline copy, plus one table `contact_parts` (version 4 → 5, `AutoMigration`).

**Testing**: JUnit on the JVM with `kotlinx-coroutines-test`, `FakeMonica` (MockWebServer), `FakeOfflineCopy` and `TestGraph`. `OfflineDatabaseTest` on a device covers the migration. Kover ≥ 80 %. No UI tests.

**Target Platform**: Android, minSdk 28, targetSdk 37

**Project Type**: mobile app (single `app` module)

**Performance Goals**: header from the copy in under 1 s (SC-001). Parts load in parallel, about 8 requests per open.

**Constraints**: the server is the source of truth and the app formats no field value. 60 requests per minute per user (research R1). Reading changes nothing on the instance. Write controls are inactive.

**Scale/Scope**: one screen with three tab kinds, 6 parts, about 6 new files in `contact/`, changes to about 10 existing files, about 60 strings in 2 languages.

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| Principle | How this plan meets it | Status |
|---|---|---|
| Product context | The web's contact page (`ContactViewModel`): same tabs (Overview, template pages, Relationships), same Overview blocks, same filters and wording. Only public API endpoints. The missing template endpoint was added to Monica first (#8120). The fields still missing (highlighted, section icon, colour and collapsed state, family ages) are listed for the API and have plain fallbacks, never workarounds (R3, R4) | ✅ |
| I. Simple | No library. Field values are not formatted in the app: the instance's text is shown (R3). Field types stay strings, with no renderer hierarchy. One table, using the dashboard's "part as JSON row" pattern (R6). Pure functions in one rules file. No cross-contact cache for relationship types (R1) | ✅ |
| II. Official practices | `ContactViewModel` exposes one `StateFlow<ContactUiState>`, with events as functions, and keeps the tab and filter in `SavedStateHandle` (R8). Stateless screen composables, with a `ContactRoute` entry. `ContactRepository` is the single source per part. Injected dispatchers, strings in resources, no `!!` | ✅ |
| III. Unit tested | `ContactPageRulesTest`: tabs and counts, selected-tab fallback, field display (text, file, rows, hidden, not recorded, unknown type), reach and URIs, reminder filters and counts, awaiting count, immediate family (each behaviour, both sides, ended partner, partial person), relationship groups, timeline years, membership spans. `ContactRepositoryTest`: each request shape and parse, skipped malformed rows, two-request parts, paging of relationships and types, 404 rules, the copy written per owner and read back. `ContactViewModelTest`: every part transition, whole-screen not found and failure, retry, stale date, tab and filter events, saved-state restore, the no-app message, session end. `OfflineDatabaseTest` (device): migration 4→5 and vault deletion cascading | ✅ |
| IV. Thin UI, no UI tests | Decisions live in `ContactPageRules.kt` and the view model. Previews in light, dark and French cover: loading, loaded Overview, template page (every display kind), Relationships tab, empty blocks, offline with stale notice, part failed, not found, groups unavailable, no quick actions. Checked by hand with [quickstart.md](quickstart.md) | ✅ |
| V. Native only | Compose and Material 3. Device intents for call, SMS and mail. No WebView, even for files (only their names are shown) | ✅ |
| VI. Multilingual | Web strings with their `fr_FR.json` translations, and new strings in both languages (R11). Plurals for counts. Dates from the instance, or formatted with the phone's locale | ✅ |
| VII. Accessible | The name and block titles are headings. Tabs are announced with position and selected state, chips with selected state. The star and badges are words. Overdue is a word badge, not colour alone. Inactive controls are announced as disabled. Targets are 48 dp. The tab row and chips are reachable by keyboard and Switch Access. Text wraps at the largest font size. `accessibility-reviewer` and Accessibility Scanner run before the PR | ✅ |
| VIII. Readable offline | Every part is kept encrypted per instance and account, shown at once, then replaced. `staleSince` is the oldest part shown from the copy, with `StaleNotice`. Rows are erased with the session, their vault, their contact (404) and after 30 days (R6). No exception used | ✅ |

No violation, so Complexity Tracking stays empty.

**Post-design re-check**: unchanged. Three shared things change:

- `OfflineCopy` gains `contacts`;
- the People and Search rows become clickable, which spec 007 and spec 008 planned;
- `VaultNavigationBar` gains a "People is current but not this screen" use, through its existing
  parameters.

## Project Structure

### Documentation (this feature)

```text
specs/009-contact-page/
├── plan.md               # This file
├── research.md           # Phase 0: R1–R12
├── data-model.md         # Phase 1: parts, types, pure functions, UI state, table
├── quickstart.md         # Phase 1: automated and by-hand checks
├── contracts/
│   └── contact-page.md   # Requests, answers, copy, navigation, intents
└── tasks.md              # Phase 2 (/speckit-tasks)
```

### Source Code (repository root)

`A` = `app/src/main/java/com/monicahq/android`, `T` = `app/src/test/java/com/monicahq/android`,
`D` = `app/src/androidTest/java/com/monicahq/android`, `R` = `app/src/main/res`.

```text
A/contact/
├── ContactPage.kt            # ContactPart, ContactPartContent and the six part types (new)
├── ContactPageRules.kt       # tabs, filledCount, fieldDisplay, reach, URIs, reminders, family, years, spans (new)
├── ContactRepository.kt      # the 8 requests, JSON, copy reads and writes (new)
├── ContactViewModel.kt       # ContactUiState, PartState, factory with SavedStateHandle (new)
├── ContactScreen.kt          # ContactRoute, top bar, header, quick actions, facts, tabs, previews (new)
├── ContactOverviewScreen.kt  # Reminders, Immediate family, Groups, Timeline blocks (new)
├── ContactPageScreen.kt      # template page sections and fields, Relationships tab (new)
└── PeopleScreen.kt           # rows clickable → onContact(id)

A/search/SearchScreen.kt      # results clickable → onContact(vaultId, id)
A/offline/OfflineCopy.kt      # ContactCopy, OfflineCopy.contacts
A/offline/OfflineDatabase.kt  # ContactPartEntity, ContactPartDao, version 5, AutoMigration(4, 5)
A/offline/RoomOfflineCopy.kt  # contacts; vault removal also deletes contact_parts
A/SignedInApp.kt              # ContactDestination(vaultId, contactId), wired from People, Search, Contact
A/MonicaApplication.kt        # contactRepository
app/schemas/…/5.json          # exported schema
R/values/strings.xml, R/values-fr/strings.xml, plurals   # contact_* strings

T/contact/ContactPageRulesTest.kt, ContactRepositoryTest.kt, ContactViewModelTest.kt   (new)
T/offline/FakeOfflineCopy.kt  # contacts
T/FakeMonica.kt               # the 8 endpoints, a 404 switch for groups and contacts
T/TestGraph.kt                # contactRepository
D/offline/OfflineDatabaseTest.kt   # migration 4 → 5, contact_parts deleted with their vault
```

**Structure Decision**: the contact page joins the existing `contact` package, next to People, as
the architecture doc lays packages out by feature. It reuses `vault.FaceCircle`, `faceColour`,
`personInitials`, `AttentionCategory`, `DatePrecision`, `ui.StaleNotice`, `ui.relativeTime` and
`contact.AvatarRepository`/`PhotoFetcher`, rather than copying them. The composable files are named
`*Screen.kt`, so they stay out of the coverage measure under the existing Kover and Sonar rules.

## Documentation to update

- `docs/FEATURES.md` (feature-documentator skill): contact page, template tabs, offline contact.
- `docs/architecture.md`: `ContactDestination` under Navigation, `contact_parts` under Offline copy,
  and the rule "template values are shown as the instance writes them".

## API additions to request from Monica (not blocking)

These are listed in the spec's Assumptions. Each has a fallback until it lands:

- `is_highlighted` on each field of `/pages` (facts card);
- `icon`, `colour` and `is_collapsed_by_default` on each section of `/pages`;
- the age of each person in `/relationships` (Immediate family).

## Complexity Tracking

No violation.
