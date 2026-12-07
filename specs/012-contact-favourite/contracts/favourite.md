# Contract: Mark a Contact as a Favourite

## Instance API (exists; `resources/docs/api/06-contacts.php`, "Mark a favourite")

```http
PUT /api/v1/vaults/{vault}/contacts/{contact}/favourite
Authorization: Bearer <token>
Accept: application/json
Content-Type: application/json

{"favourite": true}
```

| Status | Body | App result |
|---|---|---|
| 200 | `{"data": <contact object>}` with `attributes.is_favourite` | `ApiResult.Success(ContactHeader)` |
| 404 | contact or vault not in the account | `ApiResult.NotFound` |
| 422 | `{"message": ..., "errors": {...}}` | `ApiResult.Invalid` |
| 401 | renew once, then `SessionEnded` | as every request |
| other / no answer | | `ApiResult.Failed(AuthError)` |

Sending the state the contact already has is allowed and answers 200 without change.

## ApiClient

```kotlin
internal suspend fun <T> put(path: String, jsonBody: String, parse: (String) -> T): ApiResult<T>
```

It behaves as `post`, with the HTTP method `PUT`.

## ContactRepository

```kotlin
/** Marks or unmarks the contact as a favourite; keeps the answer on the phone and tells [ContactChanges]. */
suspend fun setFavourite(vaultId: String, contactId: String, favourite: Boolean): ApiResult<ContactHeader>
```

- Body: `{"favourite": <favourite>}`.
- On `Success`: replace the `Contact` part of the copy for the signed-in owner, then
  `changes.changed(vaultId)`.
- On `NotFound`: remove the contact's copy, as `part(Contact)` does.
- Otherwise: the copy is not touched and nothing is said.

## ContactViewModel

```kotlin
fun toggleFavourite()          // see data-model.md, "Events and transitions"
val ContactUiState.savingFavourite: Boolean
```

## UI (`ContactScreen.kt`, `Header`)

```kotlin
Header(header, avatar, savingFavourite: Boolean, onToggleFavourite: () -> Unit)
```

| State | Visible | TalkBack |
|---|---|---|
| not favourite | outlined star on a plain disc | "Favourite", toggle, off (wording varies by TalkBack version) |
| favourite | filled star on an amber disc | "Favourite", toggle, on |
| saving | progress ring in the disc | "Favourite", "Saving…", disabled |

- The name heading reads the name only (no ", Favourite").
- The message is shown in the existing snackbar: `FavouriteAdded` → "Marked as a favourite.",
  `FavouriteRemoved` → "No longer a favourite.", `FavouriteFailed(e)` → `e.message`, and
  `FavouriteRefused(m)` → `m`.

## ContactChanges → People and dashboard

- `PeopleViewModel(..., changes: ContactChanges = ContactChanges())`: on its own `vaultId`, it
  calls `reload(pulled = false, withCounts = true)`.
- `VaultViewModel(..., changes: ContactChanges = ContactChanges())`: on its own `vaultId`, it calls
  `load(pulled = false)`.
- Another vault's id is ignored.
