# Data Model: Contact Search

Package `com.monicahq.android.search`. Nothing is stored: no Room entity, no schema change. The
offline search reads the existing People copy (`specs/007-people-list/data-model.md`).

## Domain types (`search/SearchResults.kt`)

```kotlin
enum class SearchScope(val apiValue: String) { Vault("vault"), Account("account") }

/** Where the words were found, when not in the name. */
data class Matched(
    val label: String,
    /** Null for a link or a sensitive value: show the label only. */
    val excerpt: String?,
)

/** One person a search found. */
data class PersonFound(
    val id: String,
    val name: String,
    val vaultId: String,
    val vaultName: String,
    val archived: Boolean = false,
    /** Null when the name holds the words, or offline (the copy has no labels). */
    val matched: Matched? = null,
    /** Offline only: the list columns from the copy, shown as People shows them. */
    val details: List<String> = emptyList(),
)

/** The people found so far for one text and scope. */
data class SearchResults(
    val people: List<PersonFound>,
    val total: Int,
    /** Next page to ask for; always null offline. */
    val nextPage: Int?,
    /** Set when answered from the phone's copy: the oldest copy's time, milliseconds. */
    val offlineSince: Long? = null,
)
```

Validation, from the API answer (contract below):
- A result whose `type` is not `contact`, or missing `id`, `name` or `vault.id`, is left out rather than
  failing the page (as People does).
- `total` is `max(group.total, people.size)`; `nextPage` is `group.next_page`, forced to null when the
  page was empty.
- A person already listed is dropped from a later page.

## Pure functions (`search/SearchText.kt`)

| Function | Rule | Spec |
|----------|------|------|
| `isLongEnough(text)` | at least 2 characters that are letters or digits | FR-004 |
| `words(text)` | trimmed text split on whitespace, empties dropped, at most 255 characters kept | FR-003 |
| `fold(text)` | NFD, combining marks removed, lowercase `Locale.ROOT`; keeps the index of each folded char in the original | FR-012 |
| `matches(words, fields)` | every folded word is contained in at least one folded field | FR-015a |
| `highlights(text, words)` | ranges of `text` (original indexes) covering each occurrence of each word, merged when they overlap | FR-012 |
| `offlineResults(lists, words)` | merge the copy's people by id, keep matches on `name` + `details`, sort by name (`Collator`, phone locale) | FR-015a |

## Repository (`search/SearchRepository.kt`)

```kotlin
class SearchRepository(sessions: SessionManager, offlineCopy: OfflineCopy, clock: () -> Long) {
    /** Page [page] from the instance, after [loaded]; offline on page 1, from the copy. */
    suspend fun search(vaultId: String, text: String, scope: SearchScope, page: Int, loaded: SearchResults?): SearchOutcome
}

sealed interface SearchOutcome {
    data class Found(val results: SearchResults) : SearchOutcome
    /** Offline and no copy for the scope. */
    data object NeedsConnection : SearchOutcome
    /** The instance's search engine is down (503). */
    data object Unavailable : SearchOutcome
    /** The instance refused the text as too short (422), should the local rule ever disagree. */
    data object TooShort : SearchOutcome
    data class Failed(val error: AuthError) : SearchOutcome
    /** The session ended, or the answer belongs to an older session. */
    data object Discarded : SearchOutcome
}
```

Fallback rule: page 1 answered `Failed(Unreachable | Timeout)` → read the copy; copies found →
`Found(offlineSince = oldest)`, none → `NeedsConnection`. A later page failing never falls back (spec,
Edge Cases): the view model shows Try again under the rows.

## UI state (`search/SearchViewModel.kt`)

```kotlin
data class SearchUiState(
    val query: String = "",
    val scope: SearchScope = SearchScope.Vault,
    val results: ResultsState = ResultsState.Idle,
    val loadingMore: Boolean = false,
    /** The next page failed: a Try again row ends the list. */
    val loadMoreError: AuthError? = null,
    /** Words to highlight, from the text the shown results answer. */
    val words: List<String> = emptyList(),
)

sealed interface ResultsState {
    data object Idle : ResultsState               // "Nothing searched yet"
    data object TooShort : ResultsState           // FR-004
    data object Searching : ResultsState
    data class Found(val results: SearchResults) : ResultsState   // empty list → "Nothing matches"
    data object NeedsConnection : ResultsState    // FR-015b
    data object Unavailable : ResultsState        // FR-016
    data class Failed(val error: AuthError) : ResultsState        // FR-017
}
```

Transitions:

```
Idle ──type ≥2──(300 ms)──▶ Searching ──▶ Found | NeedsConnection | Unavailable | Failed
Idle ──type <2──▶ TooShort ──type ≥2──▶ Searching
any ──clear──▶ Idle (at once)
Found(online) ──scroll near end──▶ loadingMore ──▶ Found(+page) | loadMoreError
any ──scope change / Try again / search key──▶ Searching (at once)
Found(offline) ──Try again, online──▶ Found(online)
```

Events: `type(text)`, `submit()`, `chooseScope(scope)`, `tryAgain()`, `visibleUntil(index)`,
`tryAgainLoadMore()`. Saved in `SavedStateHandle`: `query`, `scope`.

## Changes to existing types

- `AuthError.Unavailable` (new, R4) and `ApiClient` mapping 503 to it.
- `TopBarButton` gets `onClick: (() -> Unit)?` (null keeps it disabled); `VaultActions.onSearch`.
- `SignedInApp`: `SearchDestination(vaultId: String)`.
- `MonicaApplication`: a `searchRepository`; `TestGraph`: the same.
- `FakeMonica`: answers `GET /api/v1/vaults/{vault}/search` from its contacts, and can be told to
  answer 503.
