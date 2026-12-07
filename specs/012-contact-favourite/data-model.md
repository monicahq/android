# Data Model: Mark a Contact as a Favourite

No new stored entity. The feature reads and changes one attribute the app already has.

## ContactHeader (existing, `contact/ContactPage.kt`)

| Field | Change |
|---|---|
| `isFavourite: Boolean` | now written through the instance; the value shown is always the instance's last answer (or the copy's, offline) |

The offline copy keeps `ContactHeader` as the `Contact` part of `contact_parts`. After an accepted
change it is replaced by the `PUT`'s answer (research R2), with `withoutPhotos()` as for any part.

## ContactUiState (existing, `contact/ContactViewModel.kt`)

| Field | Type | Meaning |
|---|---|---|
| `savingFavourite` | `Boolean`, default `false` | A favourite change is in flight: the star shows progress and taps are ignored |

## ContactMessage (existing sealed interface): new cases

| Case | When | Text |
|---|---|---|
| `FavouriteAdded` | the answer says `is_favourite: true` | `contact_favourite_added` |
| `FavouriteRemoved` | the answer says `is_favourite: false` | `contact_favourite_removed` |
| `FavouriteFailed(error: AuthError)` | `ApiResult.Failed` | `error.message` (existing words) |
| `FavouriteRefused(message: String)` | `ApiResult.Invalid` | the instance's message |

## Events and transitions (`ContactViewModel.toggleFavourite()`)

```text
header not Loaded, or savingFavourite  → ignored
header Loaded(h)                        → savingFavourite = true; setFavourite(!h.isFavourite)
  Success(h2)    → header = Loaded(h2, staleSince = null), savingFavourite = false,
                   message = FavouriteAdded if h2.isFavourite else FavouriteRemoved
  Failed(e)      → header unchanged, savingFavourite = false, message = FavouriteFailed(e)
  Invalid(m, _)  → header unchanged, savingFavourite = false, message = FavouriteRefused(m)
  NotFound       → header = NotFound, savingFavourite = false
  SessionEnded / Discarded → savingFavourite = false, nothing else
```

`savingFavourite` is not saved across process death. A change in flight when the process dies is
answered by the next load of the page (spec, edge cases).

## ContactChanges (new, `contact/ContactChanges.kt`)

| Member | Meaning |
|---|---|
| `val changes: SharedFlow<String>` | ids of vaults whose contacts were changed in the app |
| `fun changed(vaultId: String)` | said by `ContactRepository` after an accepted write |

There is one instance per app, in `MonicaApplication`. `PeopleViewModel` and `VaultViewModel` reload
quietly when their `vaultId` is said (research R3).
