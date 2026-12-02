# Data Model: People List

## Domain (`contact/PeopleList.kt`)

```kotlin
enum class PeopleFilter(val apiValue: String, val stored: String) {
    Everybody("all", "all"),
    Favourites("favourites", "favourites"),
    Partial("names-only", "partial"),
}

/** One person as listed (FR-006). */
data class PersonListed(
    val id: String,
    val name: String,
    val avatarUrl: String?,      // null in the copy, never kept on disk
    val colour: VaultColour,     // faceColour(avatar_colour), research R7
    val isFavourite: Boolean,
    val isPartial: Boolean,
    val isMe: Boolean,
    val details: List<String>,   // column values except last-spoke, instance order (R5)
    val lastSpokeAt: Long?,      // millis, from last_interaction_at; null = "Not yet"
)

/** One filter's list as loaded so far (no search), as kept in the copy. */
data class PeopleList(
    val filter: PeopleFilter,
    val rows: List<PersonListed>,
    val total: Int,              // meta.total of this filter
    val nextPage: Int?,          // null when rows.size >= total
)

/** The three chip totals, from the instance (R3). */
data class PeopleCounts(val everybody: Int?, val favourites: Int?, val partial: Int?)
```

Validation, done while decoding the instance's answer:
- A contact without `id` or `name` is dropped. It is never a failure of the whole page, which is the
  rule specs/006 used.
- `total = max(meta.total, rows.size)`.
- A row whose id is already loaded is dropped when pages are appended (R2).

## Pure functions (`contact/People.kt`, unit tested)

- `peopleGroups(rows, filter, favouritesTotal, total): List<PeopleGroup>`, where
  `PeopleGroup(header: GroupHeader?, rows)` and `GroupHeader` is `Favourites(count)` or
  `Others(count)`. Headers appear only when the filter is Everybody and `favouritesTotal > 0` (R4).
- `faceColour(hex: String?): VaultColour` (R7).
- `lastSpoke(row, now, zone): LastSpoke`, which is one of `Nobody` (the person's own contact),
  `NotYet`, or `Ago(ago)` (R6).
- `shouldLoadMore(lastVisibleIndex, loaded, total, loading): Boolean` (R2).
- `searchOutcome(error): SearchError`, which is either `NeedsConnection` or `Other(error)` (R8).

## UI state (`contact/PeopleViewModel.kt`)

```kotlin
data class PeopleUiState(
    val vault: Vault? = null,                     // top bar and switcher; from the copy, else the instance
    val filter: PeopleFilter = PeopleFilter.Everybody,
    val query: String = "",
    val counts: PeopleCounts = PeopleCounts(null, null, null),
    val searchFavouritesTotal: Int? = null,       // headers while searching (R3)
    val list: ListState = ListState.Loading,
    val loadingMore: Boolean = false,
    val loadMoreError: AuthError? = null,         // "Try again" row at the end (FR-017)
    val refreshing: Boolean = false,
    val refreshError: AuthError? = null,          // snackbar, said once
    val switcherOpen: Boolean = false,
    val vaults: List<Vault> = emptyList(),
    val avatars: Map<String, Avatar> = emptyMap(),
)

sealed interface ListState {
    data object Loading : ListState
    data class Loaded(val list: PeopleList, val staleSince: Long? = null) : ListState
    data object VaultNotFound : ListState
    data object SearchNeedsConnection : ListState  // FR-015
    data class Failed(val error: AuthError) : ListState  // no copy: error + Try again
}
```

A loaded list with no rows shows one of two empty states. With no search and Everybody selected, it
is "Nobody here yet" and the web's line (FR-008). Otherwise it is "Nothing matches" and its line.

Events: `selectFilter(filter)`, `search(text)`, `loadMore()`, `tryAgainLoadMore()`, `refresh()`,
`refreshErrorShown()`, `tryAgain()`, `openSwitcher()`, `closeSwitcher()`, `visibleUntil(index)`.

### State transitions

```text
open ──> Loading ──copy──> Loaded(stale since t) ──answer──> Loaded
   │                        └──failure──> Loaded(staleSince = copy time)
   └──no copy & failure──> Failed ──tryAgain──> Loading
search(text) ──300 ms──> Loading ──answer──> Loaded (not written to the copy)
                                  └─Unreachable/Timeout──> SearchNeedsConnection
search("") ──> the filter's copy, then the instance's answer
selectFilter(f) ──> f's copy (if any), then the instance's answer; the query is kept
404 on the vault ──> VaultNotFound
```

## Offline copy (database version 4)

Table `people_lists`, an auto-migration from 3 to 4:

| Column | Type | Notes |
|---|---|---|
| `local_id` | TEXT PK | `{vaultId}:{filter.stored}` |
| `server_id` | TEXT, unique index | the same value, because a list has no id on the instance |
| `sync_state` | TEXT, default `synced` | |
| `server_updated_at` | INTEGER, nullable | always null |
| `synced_at` | INTEGER | when the instance answered |
| `vault_id` | TEXT, indexed | |
| `filter` | TEXT | `PeopleFilter.stored` |
| `content` | TEXT | JSON of `PeopleList` without `avatarUrl` |

The `PeopleCopy` interface on `OfflineCopy` has two calls:
- `one(vaultId, filter): Cached<PeopleList>?`
- `replace(owner, vaultId, list, now)`

Writes are dropped unless the owner is still the current one. A vault's lists are deleted with the
vault, and when the vault list no longer holds that vault. The whole table goes with `erase()`.
