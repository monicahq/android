---
description: "Task list for the contact search"
---

# Tasks: Contact Search

**Input**: Design documents from `specs/008-contact-search/`: [plan.md](plan.md), [spec.md](spec.md),
[research.md](research.md), [data-model.md](data-model.md), [contracts/vault-search.md](contracts/vault-search.md),
[quickstart.md](quickstart.md)

**Tests**: Required. The constitution (principles III and IV) asks for JVM unit tests for every view
model, repository and pure function, in the same change. There are no UI tests. Within each story,
write the tests first and see them fail.

**Paths**: `A/` = `app/src/main/java/com/monicahq/android/`, `T/` = `app/src/test/java/com/monicahq/android/`,
`R/` = `app/src/main/res/`.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: the task can run in parallel with others (different files, no unfinished dependency).
- **[Story]**: the user story the task belongs to (US1–US3 of spec.md).

---

## Phase 1: Setup (Shared Resources)

**Purpose**: The words every story uses.

- [X] T001 Add every string of research R10 to `R/values/strings.xml` and `R/values-fr/strings.xml`, with the `search_` prefix plus `auth_error_unavailable`. Copy the French marked "(web fr_FR)" from `../monica/lang/fr_FR.json` and use curly quotes. `search_count_vault` and `search_count_account` are `<plurals>` with the count and the text as placeholders. `search_needs_connection` may point to the same text as `people_search_offline` but is its own key. `StringResourcesParityTest` must pass.

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: The types and pure functions all three stories use.

**⚠️ CRITICAL**: No user story work can begin until this phase is complete.

- [X] T002 [P] Create `A/search/SearchResults.kt` with `SearchScope`, `Matched`, `PersonFound` and `SearchResults`, exactly as in data-model.md ("Domain types"). Pay attention to the nullability and defaults of `Matched.excerpt`, `PersonFound.matched`, `PersonFound.details`, `SearchResults.nextPage` and `SearchResults.offlineSince`, and to `SearchScope.apiValue`.
- [X] T003 [P] Write `T/search/SearchTextTest.kt` for every function of data-model.md ("Pure functions"). `isLongEnough` returns false for "", "  ", "d", "d!", "-." and true for "dw", "d2", "é a". `words` trims, splits on any whitespace and caps the text at 255 characters. `fold` turns "Zoé" into "zoe" and "ÉCOLE" into "ecole", and maps back to original indexes. `matches` needs every word, in any order, in any field, ignoring case and accents, so "zoe mart" matches ["Zoé Martin"] and "zoe paris" does not. `highlights("Schrute Farms", ["farms"])` is [8..12]. Overlapping and repeated words merge. `highlights` works on accented originals ("Zoé" for "zoe" is [0..2]). `offlineResults` merges by `PersonListed.id`, keeps matches on `name` and `details`, and sorts by name. Use `Collator` with a fixed locale in the test.
- [X] T004 Create `A/search/SearchText.kt` with `isLongEnough`, `words`, `fold`, `matches`, `highlights` and `offlineResults(kept: List<KeptPeople>, words, collator)`, which returns `List<PersonFound>` (research R3 and R5). Make T003 pass.

**Checkpoint**: the types compile and `SearchTextTest` passes.

---

## Phase 3: User Story 1 - Find a contact from anything written on them (Priority: P1) 🎯 MVP

**Goal**: The dashboard's Search button opens the search screen. Typing finds people through the instance, shown with where the words were found and highlighted, in pages of 25.

**Independent Test**: In vault "Work", search "farms": one result, Dwight, with "Employer · Schrute Farms". Search "d": the too-short message, and no request. Search "zzzz": "Nothing matches". Scroll a result of more than 25: more people, nobody twice (quickstart scenarios 1–5 and 7).

### Tests for User Story 1

- [X] T005 [P] [US1] In `T/FakeMonica.kt`, answer `GET /api/v1/vaults/{vault}/search`. Take the results from a list of search entries set per vault (`type`, `id`, `name`, `vault`, `archived`, `matched`), and honour `group`, `page` and `per_page` the way `SearchRecords` does: `page` only applies with `group`. Answer `data: []` when nothing matches, 422 when `query` has fewer than two letters or digits, and 404 for an unknown vault. Record each request (contracts/vault-search.md).
- [X] T006 [P] [US1] Write `T/search/SearchRepositoryTest.kt`, online part, against `FakeMonica` and `TestGraph`. The request has `query` (URL-encoded, trimmed), `scope=vault`, `group=people`, `page` and `per_page=25`. Parse into `PersonFound` (data-model.md `PersonFound.matched`, `Matched.excerpt`: null when the name matched, label only for a link). A result whose `type` is not `contact`, or with no `id`, `name` or `vault.id`, is skipped. Page 2 is added after `loaded`, dropping people already listed. `SearchResults.total` is the max of the group's total and the rows. `SearchResults.nextPage` comes from `next_page` and is null after an empty page. `data: []` gives no people and a total of 0. 422 gives `SearchOutcome.TooShort`. A session ended gives `Discarded`. Nothing is written to `FakeOfflineCopy` (FR-015).
- [X] T007 [P] [US1] Write `T/search/SearchViewModelTest.kt`, US1 part, with virtual time and `SavedStateHandle()`. It starts `Idle`. Typing "fa" then "farms" within 300 ms sends one request, for "farms". A text that is too short gives `TooShort` and no request. A slow answer to an older text never replaces a newer one. `submit()` asks at once. Clearing gives `Idle` at once. `Found` with an empty list is the "nothing matches" case. `SearchUiState.words` comes from the text the results answer. `visibleUntil` near the end loads the next page once, and `loadingMore` is set meanwhile. A page that fails sets `SearchUiState.loadMoreError`, and `tryAgainLoadMore` loads it again. `query` and `scope` are written to the `SavedStateHandle`, and a view model created from a handle holding "farms" searches it at once (FR-009).

### Implementation for User Story 1

- [X] T008 [US1] Create `A/search/SearchRepository.kt` with `SearchOutcome` and `search(vaultId, text, scope, page, loaded)`, online path only (research R1, contracts/vault-search.md). Use private `@Serializable` answer types with `ignoreUnknownKeys`. Take the client from `SessionManager` at each call, as `PeopleRepository` does. Fill `PersonFound.vaultId`/`vaultName` from `vault`, and `PersonFound.archived`. Make T006 pass.
- [X] T009 [US1] Add `searchRepository` to `A/MonicaApplication.kt` and `T/TestGraph.kt`.
- [X] T010 [US1] Create `A/search/SearchViewModel.kt` with `SearchUiState`, `ResultsState` and the events `type`, `submit`, `tryAgain`, `visibleUntil` and `tryAgainLoadMore`, as in data-model.md ("UI state", transitions). Use a `MutableStateFlow` of (text, scope) with `debounce` (0 when blank, else 300 ms), `distinctUntilChanged` and `collectLatest` (research R2). Load more with People's `shouldLoadMore`. Give it a `factory(vaultId)` using `createSavedStateHandle()`, and read and write `SearchUiState.query` and `SearchUiState.scope` through the handle (research R7). Make T007 pass.
- [X] T011 [P] [US1] In `A/vault/VaultChrome.kt`, give `TopBarButton` an `onClick: (() -> Unit)? = null`. The `IconButton` is enabled with it, and disabled as today without it. In `A/vault/VaultScreen.kt`, add `VaultActions.onSearch` and pass it to the Search button. `VaultRoute` gets an `onSearch` parameter.
- [X] T012 [US1] Create `A/search/SearchScreen.kt` with `SearchRoute(vaultId, onBack)` and a stateless `SearchScreen(uiState, actions)` (research R6 and R8). The `TopAppBar` has a back arrow and "Search". The round field from People is labelled "Search for", with the placeholder, a clear button, `ImeAction.Search` calling `submit`, at most 255 characters, focused on first show, and the help line linked as its description. Below it, the count line or state message sits in a polite live region. Rows use `FaceCircle` with initials and no colour pair, the name as an `AnnotatedString` from `highlights` (bold plus a background tint with 4.5:1 contrast), the "Archived" badge, and the "label · excerpt" or label-only line. Each row is merged for TalkBack and not clickable. Show a progress row while loading more and a Try again row on `loadMoreError`. Include the US1 states and previews in light, dark and `locale = "fr"`. Use no logic beyond mapping the state.
- [X] T013 [US1] In `A/SignedInApp.kt`, add `@Serializable data class SearchDestination(val vaultId: String)` and its `composable` with `SearchRoute`. The dashboard's `onSearch` pushes it (with the `ifOnTop` guard), and `onBack` pops it.

**Checkpoint**: the search works online from the dashboard. `SearchRepositoryTest` and `SearchViewModelTest` (US1) pass.

---

## Phase 4: User Story 2 - Search offline, and when the instance cannot answer (Priority: P2)

**Goal**: Offline, the screen searches the copy of People with a notice and its date, or says a connection is needed. When the search engine is down, it shows the web's notice. Other errors offer Try again.

**Independent Test**: Open People in "Work", go offline, and search "pam": Pam, under the offline notice with the copy's date. Search "farms": nobody kept on this phone matches. Back online, Try again shows Dwight. With the instance answering 503, the "Search is unavailable" notice shows (quickstart scenarios 8–10).

### Tests for User Story 2

- [X] T014 [P] [US2] In `T/network/ApiClientTest.kt`, check that a 503 answer gives `ApiResult.Failed(AuthError.Unavailable)` and that 500 and 429 stay `ServerError`.
- [X] T015 [P] [US2] In `T/FakeMonica.kt`, add a switch that makes the search endpoint answer 503 (and leaves the other endpoints alone).
- [X] T016 [US2] Add the offline and error cases to `T/search/SearchRepositoryTest.kt`. With the instance unreachable on page 1 and People lists for Everybody and Favourites in `FakeOfflineCopy`, the result is `Found` with the matching people, merged by id and sorted by name. `SearchResults.offlineSince` is the oldest `syncedAt` used, and `SearchResults.nextPage` is null. Matching uses `name` and `details`, not values that are absent. Unreachable with no copy gives `NeedsConnection`. A timeout behaves like unreachable. A 503 gives `Unavailable`. `ServerError`, `NotAllowed` and 404 give `Failed` and never read the copy. Unreachable on page 2 gives `Failed(Unreachable)`, not the copy (data-model.md, "Fallback rule").
- [X] T017 [US2] Add the US2 cases to `T/search/SearchViewModelTest.kt`. Offline results come out as `Found` with `offlineSince` set. Offline with no copy gives `NeedsConnection`, and the text is kept. A 503 gives `Unavailable`. A server error gives `Failed`. After an offline answer, `tryAgain` with the instance back gives `Found` with `offlineSince` null. A session ended leaves the state as it is (`Discarded`; the app shell handles the sign-out).

### Implementation for User Story 2

- [X] T018 [P] [US2] Add `Unavailable(R.string.auth_error_unavailable)` to `A/auth/AuthError.kt`, and map 503 to it in `A/network/ApiClient.kt` (`finish`) (research R4). Check every `when` over `AuthError` still compiles, for example `searchFailure` in `A/contact/People.kt`. Make T014 pass.
- [X] T019 [US2] In `A/search/SearchRepository.kt`, add the offline fallback (research R3, data-model.md "Fallback rule"). On page 1, `Failed(Unreachable | Timeout)` reads `OfflineCopy.people.one` for each `PeopleFilter` of the vault, takes the vault from `OfflineCopy.vaults.one`, and calls `offlineResults`. It returns `Found` with `offlineSince`, or `NeedsConnection`. Map `Unavailable` to `SearchOutcome.Unavailable`. Make T016 pass.
- [X] T020 [US2] In `A/search/SearchViewModel.kt`, map the new outcomes to `ResultsState.NeedsConnection`, `Unavailable` and `Failed`. Add `tryAgain` for every failure state, and make sure offline results do not load more. Make T017 pass.
- [X] T021 [US2] In `A/search/SearchScreen.kt`, add the offline notice above offline results (`search_offline_notice` with the date in the phone's locale), the offline "nobody kept on this phone matches" message, the needs-connection, unavailable (title and body, as a notice) and failed states, each with Try again, and their previews in light, dark and French.

**Checkpoint**: offline and error states work, and US1 still passes.

---

## Phase 5: User Story 3 - Search every vault (Priority: P3)

**Goal**: "This vault" and "Every vault" choose where to search. Every vault shows each person's vault as a badge, with the matching count line and empty hint, online and offline.

**Independent Test**: With Zoé Martin in "Family" and the search opened from "Work", search "zoe": nothing. Choose "Every vault": Zoé, with a "Family" badge and "in every vault". Offline, the copies of every vault kept are searched (quickstart scenario 6).

### Tests for User Story 3

- [X] T022 [P] [US3] Add to `T/search/SearchRepositoryTest.kt`: `SearchScope.Account` sends `scope=account` and fills `PersonFound.vaultName` from each result. Offline with `Account`, the People lists of every vault in `OfflineCopy.vaults.all()` are searched. A vault with no list is skipped, and `NeedsConnection` comes back only when no vault has one.
- [X] T023 [P] [US3] Add to `T/search/SearchViewModelTest.kt`: the screen opens with `SearchScope.Vault`. `chooseScope(Account)` searches the same text again at once, keeps the scope in the `SavedStateHandle`, and an answer for the old scope never replaces the new one. Choosing a scope with an empty or too-short text sends nothing.

### Implementation for User Story 3

- [X] T024 [US3] In `A/search/SearchRepository.kt`, send `SearchScope.apiValue`, and for `Account` offline read every vault of `OfflineCopy.vaults.all()` (research R3). Make T022 pass.
- [X] T025 [US3] In `A/search/SearchViewModel.kt`, add `chooseScope(scope)`, which goes into the same (text, scope) flow and asks at once. Make T023 pass.
- [X] T026 [US3] In `A/search/SearchScreen.kt`, add the `SingleChoiceSegmentedButtonRow` "This vault" / "Every vault" under the field. Its accessibility name is "Where to search", and each option is read with its selected state and is at least 48 dp tall. With `Account`, show the vault badge on rows. Choose the count line (`search_count_vault` or `search_count_account`) and the empty hint (`search_nothing_hint_vault` or `search_nothing_hint_account`) by scope. Add previews.

**Checkpoint**: all three stories work.

---

## Phase 6: Polish & Cross-Cutting Concerns

- [X] T027 [P] Update `docs/architecture.md`: the `search` package, and that the offline search reads the People copy and stores nothing.
- [X] T028 [P] Update `docs/FEATURES.md` with the `feature-documentator` skill: contact search from the dashboard, offline search over the kept people, every vault.
- [X] T029 Run the `accessibility-reviewer` agent on the change and fix what it reports in `A/search/SearchScreen.kt`, `A/vault/VaultChrome.kt` and the strings.
- [X] T030 Run `./gradlew spotlessApply lintDebug testDebugUnitTest koverVerifyDebug assembleDebug` and fix every failure. Kover must stay at or above 80 %.
- [ ] T031 Check every scenario of `specs/008-contact-search/quickstart.md` by hand on an emulator: TalkBack, Accessibility Scanner, the largest font, dark theme and French. Note in the pull request how TalkBack was checked.

---

## Dependencies & Execution Order

- **Setup (T001)** → **Foundational (T002–T004)** → **US1 (T005–T013)** → **US2 (T014–T021)** and **US3 (T022–T026)** → **Polish (T027–T031)**.
- US2 and US3 each build on US1's repository, view model and screen. They touch the same three files, so do them one after the other (US2 first, by priority), not in parallel.
- Within a story, tests come before implementation: the repository, then the view model, then the screen, then navigation.
- T018 (`AuthError`, `ApiClient`) does not depend on US1 and can be done any time after T001.

## Parallel Opportunities

- Phase 2: T002 and T003 together.
- US1: T005, T006 and T007 (three test files), then T011 alongside T008–T010.
- US2: T014, T015 and T018 together, before T016.
- US3: T022 and T023 together.
- Polish: T027 and T028 together.

```text
# US1, after Phase 2:
T005 FakeMonica search endpoint  |  T006 SearchRepositoryTest  |  T007 SearchViewModelTest
T008 SearchRepository → T009 graph → T010 SearchViewModel     |  T011 TopBarButton.onClick
T012 SearchScreen → T013 navigation
```

## Implementation Strategy

- **MVP**: Phases 1–3 (US1). The Search button works online, and that alone is worth shipping. Offline, it would then fall into the generic error state.
- **Next**: US2 turns that error into the offline search and the web's notice, which the constitution's offline principle expects before merging. Ship US1 and US2 together.
- **Then**: US3, the scope choice.
- Finish with the polish phase and the definition of done before the pull request.
