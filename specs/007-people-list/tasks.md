---
description: "Task list for the People list"
---

# Tasks: People List

**Input**: Design documents from `specs/007-people-list/`: [plan.md](plan.md), [spec.md](spec.md),
[research.md](research.md), [data-model.md](data-model.md), [contracts/people-list.md](contracts/people-list.md),
[quickstart.md](quickstart.md)

**Tests**: Required. The constitution (principles III and IV) asks for JVM unit tests for every view
model, repository and pure function, written in the same change. There are no UI tests. Within each
story, write the tests first and see them fail.

**Paths**: `A/` = `app/src/main/java/com/monicahq/android/`, `T/` = `app/src/test/java/com/monicahq/android/`,
`D/` = `app/src/androidTest/java/com/monicahq/android/`, `R/` = `app/src/main/res/`.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: the task can run in parallel with others (different files, no unfinished dependency).
- **[Story]**: the user story the task belongs to (US1–US5 of spec.md).

---

## Phase 1: Setup (Shared Resources)

**Purpose**: Icons and words every story uses.

- [X] T001 [P] Add the vector drawables `R/drawable/ic_star_outline.xml` and `R/drawable/ic_profile.xml`, from the Monica design system's "star" and "profile" glyphs, and `R/drawable/ic_statistics.xml` (three bars: `M5 20V12M12 20V5M19 20v-5`, stroke 1.8). Draw them in the same style as `ic_star.xml`, tinted by the caller (research R12).
- [X] T002 [P] Add every new string to `R/values/strings.xml` and `R/values-fr/strings.xml`, with the web's wording and its `fr_FR.json` translations from spec FR-021, plus the new keys of research R13. That includes the `people_count` plural and the search label "Search the people in this vault". Use the `people_` prefix.

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: Shared chrome extracted from the dashboard (research R11), the domain types, the offline
copy version 4 and the repository. No user story starts before this phase is done, and the
dashboard's tests MUST stay green throughout.

### Chrome shared by a vault's screens (no change in behaviour)

- [X] T003 Move `agoText` and `relativeFormatter` from `A/vault/VaultScreen.kt` to `A/ui/RelativeTime.kt`, as `internal`, and update the calls in `A/vault/VaultScreen.kt` (research R6).
- [X] T004 Add `suspend fun switcherVaults(current: Vault?): List<Vault>` to `A/vault/VaultRepository.kt`. It returns the copy's vaults when there are any, else the instance's answer, else the current vault. This is the logic of `VaultViewModel.openSwitcher`, which then calls it. Add its tests (copy, instance, fallback) to `T/vault/VaultRepositoryTest.kt`.
- [X] T005 [P] Create `A/contact/PhotoFetcher.kt`. It holds the loop "fetch the photos not on screen yet, at most once each, cancelled with the scope" from `VaultViewModel.fetchPhotos`, taking the `AvatarRepository`, a `CoroutineScope`, the addresses, the avatars already shown and a callback. Use it in `A/vault/VaultViewModel.kt`. Cover it in `T/contact/PhotoFetcherTest.kt` (fetches missing ones only, does not ask twice while one is pending, ignores a null photo).
- [X] T006 Create `A/vault/VaultChrome.kt` with `VaultTopBar` (account button, `VaultSwitcher` with its menu, one trailing icon button passed by the caller), the moved `VaultSwitcher` and `VaultMenuItem`, an `enum class VaultTab { Dashboard, People }`, and `VaultNavigationBar(current: VaultTab, onDashboard, onPeople)`. In the bar, the current tab is selected, the other one is enabled, and Add contact, Things and Knowledge stay disabled. `A/vault/VaultScreen.kt` uses them, with search as its trailing button, and gets new `VaultActions.onPeople`. Keep the dashboard previews.
- [X] T007 [P] Give `FaceCircle` in `A/vault/VaultsScreen.kt` an optional `colours: VaultColourPair? = null`. With a pair, it draws the initials in `initial` on `tint` with no border. Without one, it stays as it is today (research R7).

### Domain and offline copy

- [X] T008 [P] Create `A/contact/PeopleList.kt` with `PeopleFilter`, `PersonListed`, `PeopleList` and `PeopleCounts`, exactly as in data-model.md (`PeopleFilter.apiValue`, `PeopleFilter.stored`, `PersonListed.avatarUrl`, which is never kept, `PersonListed.details`, `PersonListed.lastSpokeAt`, `PeopleList.total`, `PeopleList.nextPage`). Make them `@Serializable` for the copy.
- [X] T009 Add the `PeopleCopy` interface (`one(vaultId, filter)` and `replace(owner, vaultId, list, now)`) and `val people: PeopleCopy` to `A/offline/OfflineCopy.kt` (data-model.md, "Offline copy").
- [X] T010 In `A/offline/OfflineDatabase.kt`, add `PeopleListEntity` (table `people_lists`, with the columns of data-model.md, a unique index on `server_id` and an index on `vault_id`) and `PeopleListDao` (`byLocalId`, `upsert`, `deleteForVault`, `deleteForVaultsOtherThan`). Move to version 4 with `AutoMigration(from = 3, to = 4)`, and commit the generated `app/schemas/com.monicahq.android.offline.OfflineDatabase/4.json`.
- [X] T011 Implement `people` in `A/offline/RoomOfflineCopy.kt`. Store the list as JSON without `avatarUrl`. Drop a write unless the owner is still the current one. Delete a vault's lists in `vaults.remove` and in `vaults.replaceAll` for vaults no longer listed, the same way sections are deleted.
- [X] T012 [P] Add `people` to `T/offline/FakeOfflineCopy.kt`, with the same rules (owner check, photo addresses stripped, deletion with the vault).
- [X] T013 [P] Extend `T/auth/SessionOfflineCopyTest.kt` to check that the people lists are erased at every session end.
- [X] T014 [P] Extend `D/offline/OfflineDatabaseTest.kt` with the migration from 3 to 4 (existing rows kept, empty `people_lists`), a round trip of a people list, and the deletion of orphan lists.

### Repository

- [X] T015 Write `T/contact/PeopleRepositoryTest.kt` against MockWebServer, following `T/vault/VaultDashboardRepositoryTest.kt`. Cover:
  - the URL of a page: `filter`, `sort=name`, `direction=asc`, `page`, `per_page=50`, and `query` when it is given;
  - decoding as in contracts/people-list.md, including `columns`, where `last-spoke` is left out of `PersonListed.details` and several values come in order;
  - `avatar` null or not;
  - `faceColour` applied;
  - a contact without `id` or `name` dropped;
  - `PeopleList.total = max(meta.total, rows)`;
  - `total(filter, query)` with `per_page=1`;
  - 404 → `NotFound`, 422 → `Invalid`;
  - the copy written only for a page without a query, appended for page 2 or later, and holding no photo address.
- [X] T016 Create `A/contact/PeopleRepository.kt` with `cached(vaultId, filter)`, `page(vaultId, filter, query, page, loaded: PeopleList?)` (it appends, drops duplicate ids and writes the copy when `query` is blank) and `total(vaultId, filter, query)`. Decoding is private, with `ignoreUnknownKeys`. Take the client from `SessionManager` at each call, as `A/vault/VaultDashboardRepository.kt` does. Build it in `A/MonicaApplication.kt`. Make T015 pass.

**Checkpoint**: The dashboard looks and behaves as before, and the repository and the copy are tested.

---

## Phase 3: User Story 1 - See the people of a vault (Priority: P1) 🎯 MVP

**Goal**: The People tab opens the vault's people in the instance's order, with favourites grouped
first, each row showing a face, the name, a star or "You", the columns and "last spoke". More pages
load while scrolling.

**Independent Test**: In a vault of 130 people with 4 favourites, open People. The list shows "130
people", "Favourites (4)" then "Everybody else (126)", and scrolling reaches all 130 (spec US1).

### Tests for User Story 1

- [X] T017 [P] [US1] Write `T/contact/PeopleTest.kt` for the pure functions of data-model.md:
  - `peopleGroups`: headers only under Everybody with favourites, the counts `favouritesTotal` and `total - favouritesTotal`, and a run that continues from the previous page;
  - `faceColour`: the eight hexes of research R7, case-insensitive, and an unknown value or null giving Slate;
  - `lastSpoke`: the person's own contact gives `Nobody`, null gives `NotYet`, and today, days, weeks, months and years ago give `Ago`, in the phone's zone;
  - `shouldLoadMore`: the last 10 rows, everything loaded, and already loading.
- [X] T018 [P] [US1] Write `T/contact/PeopleViewModelTest.kt` for opening and paging, with `FakeOfflineCopy`, a fake session and MockWebServer, as `T/vault/VaultViewModelTest.kt` does. Cover:
  - `Loading` → `Loaded` with the first page and Everybody's total;
  - an empty vault gives `Loaded` with no rows;
  - 404 gives `VaultNotFound`;
  - a failure without a copy gives `Failed`, then `tryAgain`;
  - `visibleUntil` near the end loads page 2 once, appended without duplicates;
  - a page-2 failure sets `loadMoreError` and keeps the rows, then `tryAgainLoadMore`;
  - photos are fetched for rows with an `avatarUrl`;
  - the vault in the state comes from the copy, else from the instance.

### Implementation for User Story 1

- [X] T019 [US1] Create `A/contact/People.kt` with `peopleGroups`, `PeopleGroup`, `GroupHeader`, `faceColour`, `lastSpoke`, `LastSpoke` and `shouldLoadMore` (data-model.md, "Pure functions"; research R4, R6 and R7). Make T017 pass.
- [X] T020 [US1] Create `A/contact/PeopleViewModel.kt` with `PeopleUiState` and `ListState` as in data-model.md ("UI state"), a `factory(vaultId)`, and the events `tryAgain`, `visibleUntil`, `loadMore` and `tryAgainLoadMore`. Opening loads the vault, the first Everybody page and the favourites' total in parallel (research R3). Photos go through `PhotoFetcher`. Make T018 pass.
- [X] T021 [US1] Create `A/contact/PeopleScreen.kt` with `PeopleRoute` (it collects the state with `collectAsStateWithLifecycle`) and a stateless `PeopleScreen(uiState, accountInitials, actions, now)`. It has:
  - `VaultTopBar`, with Statistics as a disabled trailing button;
  - the "People" heading with the `people_count` plural;
  - a `LazyColumn` with sticky group headers marked as headings;
  - rows with `FaceCircle` (40 dp, colours from `faceColour`), the name, the star (`ic_star`, Amber, hidden from TalkBack), the "You" badge, the details joined with `people_details_separator`, and "last spoke" through `agoText`, else "Not yet", else nothing;
  - each row merged into one item whose description says "Favourite" or "You";
  - a "Try again" row when `loadMoreError` is set;
  - `visibleUntil` reported from the list state;
  - "Nobody here yet" with the web's line;
  - the vault-not-found and failure messages;
  - `VaultNavigationBar(VaultTab.People, …)`.

  Add previews of the loaded, grouped, empty, loading, not found and failed states, in light, dark and French.
- [X] T022 [US1] In `A/SignedInApp.kt`, add `PeopleDestination(id)` and its `composable` with `PeopleRoute`. Make the dashboard's `onPeople` push it, and People's `onDashboard` and `onBack` pop back to the dashboard (research R10). Use the `ifOnTop` guard.

**Checkpoint**: People opens from the dashboard and lists the whole vault. This is the MVP.

---

## Phase 4: User Story 2 - Find somebody by name (Priority: P1)

**Goal**: Typing in "Search names and nicknames" narrows the list through the instance, 300 ms after
typing stops, and shows "Nothing matches" when nobody is found.

**Independent Test**: Type "zzz" and see "Nothing matches". Clear the field and everybody is back
(spec US2).

### Tests for User Story 2

- [X] T023 [P] [US2] Add the search tests to `T/contact/PeopleViewModelTest.kt`, using virtual time:
  - one request after 300 ms, not one per character;
  - a slow earlier answer arriving after a later one is ignored;
  - `query` is sent trimmed and never written to the copy;
  - the headers' favourites count comes from `total(favourites, query)`;
  - no result gives "Nothing matches" (a loaded list with no rows and a query);
  - clearing goes back to the filter's list;
  - the query is kept when the filter changes.

### Implementation for User Story 2

- [X] T024 [US2] In `A/contact/PeopleViewModel.kt`, add `search(text)`, which keeps the text in the state at once and runs a query flow with `debounce(300)` and `collectLatest` (research R8). Fill `searchFavouritesTotal`. Make T023 pass.
- [X] T025 [US2] In `A/contact/PeopleScreen.kt`, add the round search field:
  - 48 dp, with the leading `ic_search`;
  - "Search names and nicknames" as the placeholder and the label "Search the people in this vault";
  - `ImeAction.Search`.

  When a search finds nobody, show "Nothing matches" and "Try a shorter search, or another filter above." Add a searching preview.

---

## Phase 5: User Story 3 - Show favourites or partial contacts (Priority: P2)

**Goal**: The chips Everybody, Favourites and Partial contacts, with the instance's counts, switch the
list.

**Independent Test**: With 3 favourites and 2 partial contacts, Favourites shows 3 people without
headers, and Partial contacts shows 2, each marked "Partial contact" (spec US3).

### Tests for User Story 3

- [X] T026 [P] [US3] Add tests to `T/contact/PeopleViewModelTest.kt`:
  - opening fills `PeopleCounts` from the three totals of research R3;
  - `selectFilter` shows that filter's copy at once, then the instance's page;
  - the headers appear only under Everybody;
  - a count of 0 is kept as 0, and the screen hides it.

  Add tests to `T/contact/PeopleTest.kt` checking that a partial row's description starts with "Partial contact".

### Implementation for User Story 3

- [X] T027 [US3] In `A/contact/PeopleViewModel.kt`, add `selectFilter(filter)` and the counts requests (`PeopleRepository.total` with `per_page=1`, in parallel with the first page). Everybody's total comes from its page when it is selected. Make T026 pass.
- [X] T028 [US3] In `A/contact/PeopleScreen.kt`, add a horizontally scrolling row of Material 3 `FilterChip`s (icons `ic_people`, `ic_star_outline` and `ic_profile`; the count after the label, hidden when null or 0; the selected chip filled, as in the design). The row is a group whose chips read their name, count and selected state. Start a partial row's second line with "Partial contact". Add Favourites and Partial previews.

---

## Phase 6: User Story 4 - The same list offline (Priority: P2)

**Goal**: The last copy of each filter shows offline with the "not up to date" notice. A pull reloads.
Search says that it needs a connection.

**Independent Test**: Open People and each chip online, go offline and relaunch. The three lists show
with the notice (spec US4).

### Tests for User Story 4

- [X] T029 [P] [US4] Add offline tests to `T/contact/PeopleViewModelTest.kt`:
  - the copy shows before the answer and is then replaced;
  - a failure with a copy gives `Loaded(staleSince = syncedAt)`, and the chips use the copy's totals;
  - a failure without a copy gives `Failed`;
  - a search failing with `Unreachable` or `Timeout` gives `SearchNeedsConnection`, and with another error gives `Failed`;
  - clearing the search offline brings back the copy;
  - `refresh` reloads from page 1 and sets `refreshing`, then `refreshError` once;
  - rows from the copy have no photo address, so nothing is fetched.

  Add `searchOutcome` tests to `T/contact/PeopleTest.kt`.

### Implementation for User Story 4

- [X] T030 [US4] In `A/contact/PeopleViewModel.kt` and `A/contact/People.kt`, add the copy-first loading, `staleSince`, `refresh`, `refreshErrorShown` and `searchOutcome` (research R8 and R9). Make T029 pass.
- [X] T031 [US4] In `A/contact/PeopleScreen.kt`, add:
  - the `StaleNotice` above the list, outside it;
  - `PullToRefreshBox`, with the "Refresh" custom accessibility action;
  - the refresh-failed snackbar;
  - the "Searching needs a connection." message in place of the list.

  Add offline and search-offline previews.

---

## Phase 7: User Story 5 - The rest of the design, inactive for now (Priority: P3)

**Goal**: The design's whole chrome is present. The account sheet and the vault switcher work.
Statistics, "Sorted by name", the rows, Add contact, Things and Knowledge are disabled.

**Independent Test**: Tap each inactive control and nothing happens; TalkBack says "disabled". The
switcher opens People of the chosen vault (spec US5).

### Tests for User Story 5

- [X] T032 [P] [US5] Add tests to `T/contact/PeopleViewModelTest.kt` for `openSwitcher` (it uses `switcherVaults`) and `closeSwitcher`.

### Implementation for User Story 5

- [X] T033 [US5] In `A/contact/PeopleViewModel.kt`, add `openSwitcher` and `closeSwitcher`. Make T032 pass.
- [X] T034 [US5] In `A/contact/PeopleScreen.kt`, add:
  - the "Sorted by name" text button with `ic_chevron_down`, disabled;
  - the "Last spoke" label, which is not a control;
  - the rows as disabled clickable items (`enabled = false`) that keep their merged description;
  - a check that Statistics is disabled.

  Wire the account sheet and the switcher callbacks. Add a switcher-open preview.
- [X] T035 [US5] In `A/SignedInApp.kt`, make choosing a vault on People navigate to `VaultDestination(new)` (popping up to `VaultsDestination`) and then to `PeopleDestination(new)`. Make "All my vaults" pop to the vault list (research R10).

---

## Phase 8: Polish & Cross-Cutting Concerns

- [X] T036 [P] Update `docs/architecture.md` with the People screen, the `people_lists` table (copy version 4) and the shared vault chrome (`VaultChrome.kt`, `PhotoFetcher`, `switcherVaults`).
- [X] T037 [P] Update `docs/FEATURES.md` with the `feature-documentator` skill.
- [X] T038 Run the `accessibility-reviewer` agent on the change, and fix what it finds in `A/contact/PeopleScreen.kt` and `A/vault/VaultChrome.kt`.
- [X] T039 Run `./gradlew spotlessApply lintDebug testDebugUnitTest koverVerifyDebug assembleDebug`. With a device, also run `./gradlew connectedDebugAndroidTest`, because T014 adds a migration. Fix every failure (the `definition-of-done` skill).
- [ ] T040 Check every scenario of `specs/007-people-list/quickstart.md` by hand on an emulator: TalkBack, Accessibility Scanner, the largest font, dark theme and French. Note in the pull request how TalkBack was checked.

---

## Dependencies & Execution Order

- **Setup (T001–T002)**: no dependency.
- **Foundational (T003–T016)**: after Setup. T003–T007 (the chrome) and T008–T016 (data) can go side by side. T009 needs T008. T010 needs T009. T011 needs T010. T016 needs T008, T009 and T015. **It blocks every story.**
- **US1 (T017–T022)**: after Foundational. This is the MVP.
- **US2 (T023–T025)**, **US3 (T026–T028)**, **US4 (T029–T031)** and **US5 (T032–T035)**: each needs the view model and screen of US1 (T020 and T021). They are independent of each other, but they all edit `PeopleViewModel.kt` and `PeopleScreen.kt`, so do them one after the other in priority order.
- **Polish (T036–T040)**: after the stories wanted.

Within a story, the tests come first and must fail, then the view model, then the screen, then the
navigation.

## Parallel Examples

```text
# Setup
T001 drawables  ‖  T002 strings

# Foundational, once T003 is done
T005 PhotoFetcher  ‖  T007 FaceCircle colours  ‖  T008 domain types
# after T011
T012 FakeOfflineCopy  ‖  T013 SessionOfflineCopyTest  ‖  T014 migration test

# US1
T017 PeopleTest  ‖  T018 PeopleViewModelTest   (then T019 → T020 → T021 → T022)

# Polish
T036 architecture.md  ‖  T037 FEATURES.md
```

## Implementation Strategy

1. **MVP**: Setup, then Foundational, then US1. Stop and check the independent test of US1: People
   lists the whole vault, with groups and paging.
2. Add US2 (search), the second P1 story. People is useful in large vaults from this point.
3. Add US3 (filters) and US4 (offline), the P2 stories. US4 is what the constitution requires before
   a pull request, because offline reading is principle VIII.
4. Add US5 (switcher and inactive chrome), then Polish.
5. One pull request for the whole feature, after T039 and T040. Each story is a commit,
   `feat(app): …`, on `2026-12-02-people-list`.
