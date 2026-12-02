# Implementation Plan: People List

**Branch**: `2026-12-02-people-list` | **Date**: 2026-12-02 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `specs/007-people-list/spec.md`

## Summary

This feature turns on the People tab of a vault. The new screen follows the design's "Android ·
People" frame:
- the vault's top bar, with a statistics button;
- "People" and how many people are shown;
- a round search field;
- the chips Everybody, Favourites and Partial contacts, each with a count;
- a "Sorted by name" button;
- rows with a coloured face, the name, a star or "You", the vault's columns as a second line, and
  "last spoke" on the right;
- the vault's bottom bar, with People as the current tab.

Under Everybody, the rows are grouped the way the web groups them, with "Favourites" and "Everybody
else".

Everything comes from the documented `GET /vaults/{vault}/contacts`. The view model loads pages of 50
as the person scrolls, and asks for each chip's total with `per_page=1`. Search waits 300 ms after
typing stops and shows only the latest answer. Each filter's loaded list is kept in a new
`people_lists` table of the encrypted copy (Room version 4, auto-migration). The top bar, the bottom
bar, the switcher's vault list and the photo fetching move into shared code, because People is their
second screen. Statistics, sorting, the rows, Add contact, Things and Knowledge are shown disabled.

## Technical Context

**Language/Version**: Kotlin 2.4 (built into AGP 9.5), JDK 21

**Primary Dependencies**: Jetpack Compose and Material 3, Lifecycle ViewModel 2.11, Navigation Compose
2.10, OkHttp 5, kotlinx.serialization, Room 2.8 with SQLCipher. **No new dependency** (Paging 3 was
set aside, R2).

**Storage**: the offline copy, version 3 → 4, with the new table `people_lists`. Photos stay in memory
only.

**Testing**: JUnit 4, kotlinx-coroutines-test (with the virtual time for the debounce) and fakes on
the JVM. MockWebServer through the repository tests. Room `MigrationTestHelper` on a device for 3 → 4.
No UI tests.

**Target Platform**: Android, minSdk 28, targetSdk 37

**Project Type**: mobile app (single `app` module)

**Performance Goals**: content from the copy in under 1 s (SC-003). 3 requests when the screen opens,
2 per search, and 1 per further page of 50. Rows have a fixed layout, so photos arriving do not move
them.

**Constraints**: readable offline (search excepted, FR-015); no photo on disk; WCAG 2.2 AA; English
and French; counts and order exactly as the instance answers them; at most 60 requests per minute.

**Scale/Scope**: one new screen; vaults up to thousands of people; one table, one repository, one view
model; the chrome extracted from the dashboard.

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| Principle | How this plan meets it | Status |
|---|---|---|
| Product context | The web's filters, groups, columns and wording; one documented endpoint (R1); no Monica change needed | ✅ |
| I. Simple | No library; paging done by hand in the view model (R2); one JSON row per list (R9); the chrome and `PhotoFetcher` are extracted only now that a second screen uses them (R11) | ✅ |
| II. Official practices | `PeopleViewModel` exposes one `StateFlow<PeopleUiState>` and takes events as functions; `PeopleScreen` is stateless with a `PeopleRoute` entry; the repository is the source of truth; the debounce uses Flow (R8); the copy's dispatcher is injected; strings live in resources; no `!!` | ✅ |
| III. Unit tested | `PeopleRepositoryTest` (paging, counts, columns, 404 and 422, copy written only without a search); `PeopleViewModelTest` (every `ListState`, filters, debounce and out-of-order answers, load more and its failure, refresh, offline search, switcher); `PeopleTest` (groups, face colours, last spoke, load-more threshold); the copy's rules in `FakeOfflineCopy` and `SessionOfflineCopyTest`; Kover ≥ 80 % | ✅ |
| IV. Thin UI, no UI tests | Every decision lives in `People.kt` or the view model; previews in light and dark (loaded, grouped, searching, empty, nothing matches, offline, search offline, partial, loading, not found); checked by hand with the quickstart | ✅ |
| V. Native only | Compose and Material 3 | ✅ |
| VI. Multilingual | Web strings with their `fr_FR.json` translations (FR-021); new strings in both languages (R13); a plural for the count; ICU for "last spoke" | ✅ |
| VII. Accessible | Headings; merged rows that name favourite, "You", partial and last spoke; selectable chips; a labelled search field; a navigation bar with the current tab; inactive controls disabled the platform's way; 48 dp targets; face colours from the measured palette (R7); the star never the only sign of a favourite; `accessibility-reviewer` and Accessibility Scanner before the pull request | ✅ |
| VIII. Readable offline | Each filter kept encrypted with its time; shown at once, then replaced; the stale notice; search is the named exception, with words saying so; photos never kept; erased with the copy | ✅ |

No violation, so Complexity Tracking stays empty.

**Post-design re-check**: unchanged. The extracted `VaultChrome.kt`, `VaultRepository.switcherVaults`
and `PhotoFetcher` each have two users (the dashboard and People).

## Project Structure

### Documentation (this feature)

```text
specs/007-people-list/
├── spec.md
├── plan.md              # This file
├── research.md          # R1–R13
├── data-model.md
├── quickstart.md
├── contracts/
│   └── people-list.md
├── checklists/
│   └── requirements.md
└── tasks.md             # /speckit-tasks
```

### Source Code

```text
app/src/main/java/com/monicahq/android/
├── SignedInApp.kt                 # + PeopleDestination; the dashboard's People tab; People's Dashboard tab and switcher (R10)
├── MonicaApplication.kt           # builds PeopleRepository
├── contact/
│   ├── PeopleList.kt              # NEW: PeopleFilter, PersonListed, PeopleList, PeopleCounts
│   ├── PeopleRepository.kt        # NEW: page(), total(), the copy; JSON decoding
│   ├── People.kt                  # NEW: peopleGroups, faceColour, lastSpoke, shouldLoadMore, searchOutcome
│   ├── PeopleViewModel.kt         # NEW: PeopleUiState, paging, debounce, filters, refresh, switcher
│   ├── PeopleScreen.kt            # NEW: PeopleRoute and the stateless screen, with previews
│   └── PhotoFetcher.kt            # NEW: moved out of VaultViewModel (R11)
├── vault/
│   ├── VaultChrome.kt             # NEW: VaultTopBar, VaultSwitcher, VaultNavigationBar(current, …) (R11)
│   ├── VaultScreen.kt             # uses VaultChrome; the People tab is enabled
│   ├── VaultViewModel.kt          # uses switcherVaults and PhotoFetcher
│   ├── VaultRepository.kt         # + switcherVaults(current)
│   └── VaultsScreen.kt            # FaceCircle gains an optional colour pair (R7)
├── offline/
│   ├── OfflineCopy.kt             # + PeopleCopy
│   ├── OfflineDatabase.kt         # version 4, AutoMigration(3, 4), PeopleListEntity + DAO
│   └── RoomOfflineCopy.kt         # people lists; deleted with their vault
└── ui/RelativeTime.kt             # + agoText moved here from VaultScreen.kt (R6)

app/src/main/res/
├── drawable/ic_star_outline.xml, ic_profile.xml, ic_statistics.xml
├── values/strings.xml (+ plurals), values-fr/strings.xml
app/schemas/com.monicahq.android.offline.OfflineDatabase/4.json

app/src/test/java/com/monicahq/android/
├── contact/PeopleRepositoryTest.kt    # NEW
├── contact/PeopleViewModelTest.kt     # NEW
├── contact/PeopleTest.kt              # NEW
├── contact/PhotoFetcherTest.kt        # NEW (or covered through both view models)
├── vault/VaultRepositoryTest.kt       # + switcherVaults
├── vault/VaultViewModelTest.kt        # still green after the extraction
├── offline/FakeOfflineCopy.kt         # + people
└── auth/SessionOfflineCopyTest.kt     # people lists erased with the session

app/src/androidTest/java/com/monicahq/android/
└── offline/OfflineDatabaseTest.kt     # + migration 3 → 4, round trip, orphan deletion
```

**Structure Decision**: the single `app` module. The new screen lives in `contact/`, next to
`AvatarRepository`, because it lists contacts. The chrome shared by a vault's screens stays in
`vault/`.

## Order of work

1. Extract the chrome, `switcherVaults` and `PhotoFetcher` from the dashboard with no change in
   behaviour. The dashboard's tests stay green.
2. Domain, `PeopleRepository` and the copy (version 4), with their tests and the migration test.
3. `PeopleViewModel`, with its tests.
4. The screen, strings, icons and previews, then the navigation (the People and Dashboard tabs, the
   switcher).
5. Accessibility review, Accessibility Scanner, TalkBack, and the quickstart by hand.

## Documentation to update

- `docs/architecture.md`: the People screen, the `people_lists` table of the copy, and the shared
  vault chrome.
- `docs/FEATURES.md`, through the `feature-documentator` skill.

## Complexity Tracking

None.
