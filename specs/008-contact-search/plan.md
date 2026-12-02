# Implementation Plan: Contact Search

**Branch**: `2026-12-02-contact-search` | **Date**: 2026-12-02 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `specs/008-contact-search/spec.md`

## Summary

The dashboard's Search button opens a search screen for the vault. It shows the people that the
instance's vault search finds (`GET /vaults/{vault}/search`, always with `group=people`), best match
first. Each person shows where the words were found, with the words highlighted. Results come in
pages of 25 and can cover this vault or every vault. Offline, the screen searches the existing
encrypted copy of People (names and list columns) and says the results are partial and how old they
are. Nothing new is stored. A 503 from the instance becomes a new `AuthError.Unavailable`, so the
screen can show the web's "Search is unavailable right now" notice.

## Technical Context

**Language/Version**: Kotlin (AGP 9 built-in), JDK 21

**Primary Dependencies**: Jetpack Compose + Material 3, Navigation Compose (type-safe routes),
Lifecycle ViewModel + `SavedStateHandle`, kotlinx.coroutines/Flow, kotlinx.serialization, OkHttp
(existing `ApiClient`). No new dependency.

**Storage**: none new. The existing Room/SQLCipher copy of People is read only.

**Testing**: JUnit on the JVM with `kotlinx-coroutines-test` (virtual time for the pause), `FakeMonica`
(MockWebServer) and `FakeOfflineCopy`, `TestGraph`. Kover ≥ 80 %. No UI tests.

**Target Platform**: Android, minSdk 28, targetSdk 37

**Project Type**: mobile app (single `app` module)

**Performance Goals**: at most one request per pause in typing (SC-002); an offline search over a few
thousand kept people answers in under 100 ms on the copy's dispatcher.

**Constraints**: the server is the source of truth; online answers are never stored (FR-015);
offline matching cannot do better than the copy (names and list columns); 60 requests per minute.

**Scale/Scope**: one new screen, a new package `search` (5 files), small changes to 7 existing files,
about 25 strings in 2 languages.

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| Principle | How this plan meets it | Status |
|---|---|---|
| Product context | The web's Search page: same endpoint, wording, scope choice, count line and empty hints; only the People group (spec, Assumptions); no Monica change (R1) | ✅ |
| I. Simple | No library, no new table. The offline search reuses the People copy (R3). One pure file holds matching and highlighting for both paths (R5). Paging reuses People's `shouldLoadMore` (R9). A 503 becomes one new enum value rather than a new result type (R4) | ✅ |
| II. Official practices | `SearchViewModel` exposes one `StateFlow<SearchUiState>`, with events as functions and text and scope in `SavedStateHandle` (R7). `SearchScreen` is stateless, with a `SearchRoute` entry. `SearchRepository` is the single source for both paths. Flow `debounce`/`collectLatest` (R2), strings in resources, no `!!` | ✅ |
| III. Unit tested | `SearchTextTest` covers folding, accents, words, matching, highlight ranges and the too-short rule. `SearchRepositoryTest` covers the request shape, parsing, skipped results, paging dedup, 422/503/404/429, the offline fallback (vault, every vault, merge by id, oldest date, no copy) and the rule that later pages never fall back. `SearchViewModelTest` covers every `ResultsState`, the pause, out-of-order answers, the search key, scope change, clear, load more and its failure, Try again, saved-state restore and session end. `ApiClientTest` covers 503 → `Unavailable` | ✅ |
| IV. Thin UI, no UI tests | Decisions live in the view model and `SearchText.kt`. Previews in light, dark and French: idle, too short, searching, found (vault and every vault, archived, matched with and without excerpt), nothing found (both hints), offline results, offline nothing, needs connection, unavailable, failed, loading more, load-more error. Checked by hand with the quickstart | ✅ |
| V. Native only | Compose and Material 3 (`TopAppBar`, `OutlinedTextField`, `SingleChoiceSegmentedButtonRow`) | ✅ |
| VI. Multilingual | Web strings with their `fr_FR.json` translations, and new strings in both languages (R10). The count uses plurals, curly quotes go in resources, and dates use the phone's locale | ✅ |
| VII. Accessible | The field is labelled "Search for" with its hint and help line. The scope is a single-choice row read with its state. Rows are merged into one item each. The count and state messages go in a polite live region. Highlights use bold plus a background, never colour alone, and keep 4.5:1. Touch targets are 48 dp. `accessibility-reviewer` and Accessibility Scanner run before the PR | ✅ |
| VIII. Readable offline | Online search is the named exception (FR-015): nothing stored. Offline, the existing copy is searched, with the notice and its date (FR-015a). Erasure is unchanged, since the copy is the People one | ✅ |

No violation, so Complexity Tracking stays empty.

**Post-design re-check**: unchanged. `TopBarButton.onClick` is the only change to shared chrome. The
existing `PeopleFilter` values and `OfflineCopy` reads are used as they are.

## Project Structure

### Documentation (this feature)

```text
specs/008-contact-search/
├── plan.md              # This file
├── research.md          # Phase 0: R1–R10
├── data-model.md        # Phase 1: types, pure functions, UI state and transitions
├── quickstart.md        # Phase 1: checks by hand
├── contracts/
│   └── vault-search.md  # The endpoint read, its answers, the offline source
└── tasks.md             # Phase 2 (/speckit-tasks)
```

### Source Code (repository root)

`A` = `app/src/main/java/com/monicahq/android`, `T` = `app/src/test/java/com/monicahq/android`,
`R` = `app/src/main/res`.

```text
A/search/
├── SearchResults.kt       # SearchScope, Matched, PersonFound, SearchResults (new)
├── SearchText.kt          # isLongEnough, words, fold, matches, highlights, offlineResults (new)
├── SearchRepository.kt    # online search + offline fallback, SearchOutcome (new)
├── SearchViewModel.kt     # SearchUiState, ResultsState, factory with SavedStateHandle (new)
└── SearchScreen.kt        # SearchRoute, stateless SearchScreen, previews (new)

A/network/ApiClient.kt     # 503 → AuthError.Unavailable
A/auth/AuthError.kt        # + Unavailable
A/vault/VaultChrome.kt     # TopBarButton.onClick
A/vault/VaultScreen.kt     # VaultActions.onSearch, the Search button enabled
A/SignedInApp.kt           # SearchDestination(vaultId), pushed from the dashboard
A/MonicaApplication.kt     # searchRepository
R/values/strings.xml, R/values-fr/strings.xml   # search_* and auth_error_unavailable

T/search/SearchTextTest.kt, SearchRepositoryTest.kt, SearchViewModelTest.kt   (new)
T/network/ApiClientTest.kt # 503
T/FakeMonica.kt            # /vaults/{vault}/search, a 503 switch
T/TestGraph.kt             # searchRepository
```

**Structure Decision**: a new feature package `search`, next to `contact` and `vault`, as the
architecture doc lays packages out by feature. It reads `contact.PeopleFilter`/`PersonListed` and
`vault.FaceCircle`/initials rather than duplicating them.

## Documentation to update

- `docs/FEATURES.md` (feature-documentator skill): contact search, offline search.
- `docs/architecture.md`: the `search` package, and the offline search reading the People copy.

## Complexity Tracking

No violation.
