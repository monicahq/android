# Contract: Vault Dashboard

What the app asks the instance for, what it reads from the answer, and the one change Monica makes
first. All paths are under `/api/v1`, use the session's bearer token, and are called through
`ApiClient.get`.

## 0. Prerequisite: Monica pull request (FR-001)

`GET /vaults/{vault}/contacts` accepts `sort=last-viewed`:

- It orders by `last_consulted_at`. The default direction is descending, as for the other
  chronological sorts. Contacts never viewed (null) come last in either direction.
- It is listed in `resources/docs/api/06-contacts.php` next to `last-spoke` and `added`, and tested
  like them.
- Nothing else changes: `last_consulted_at` is already in every contact's attributes.

An instance without it answers **422** for this request. The app then marks Recently viewed
`Unavailable` and leaves its card out.

## 1. The vault

`GET /vaults/{vault}`: unchanged (`VaultRepository.vault`). A 404 gives the "vault not found"
message and removes the vault and its sections from the copy.

## 2. Timeline

`GET /vaults/{vault}/life-events?slice=past&per_page=3`

Read: `meta.total` → `total`. From each `data[]`: `id`, `attributes.name`,
`attributes.participants[].name`, `attributes.happened_on`, `attributes.date_precision`.

## 3. Needs your attention

`GET /vaults/{vault}/reminder-occurrences?per_page=3`

With no `category`, the instance returns overdue, today and the next seven days, earliest first.

Read: `meta.total` → `total`. From each `data[]`: `id` (may be null), `attributes.name`,
`attributes.date`, `attributes.category`, and `attributes.subject` (`type`, `id`, `name`, or null).

## 4. Favourite people

`GET /vaults/{vault}/contacts?filter=favourites&per_page=3`

Read: `meta.total` → `total`. From each `data[]`: `id`, `attributes.name`, `attributes.avatar`
(only whether it is null).

## 5. Recently viewed

`GET /vaults/{vault}/contacts?sort=last-viewed&direction=desc&per_page=5`

Read: from each `data[]`: `id`, `attributes.name`, `attributes.avatar` (only whether it is null),
`attributes.last_consulted_at` (seconds). The app keeps the contacts whose `last_consulted_at` is
not null, in order. `total` is the number kept, and the rows are the first 3 kept.

## 6. Photos

`GET /vaults/{vault}/contacts/{contact}/avatar` through `ApiClient.getImage`, only for rows whose
contact has an `avatar`. Same origin only, kept in memory for one hour (`AvatarRepository`), and never
asked for from the offline copy.

## Results

| Answer | Section becomes |
|---|---|
| 200, parsed | `Loaded(content, fromCopy = false)`, copy replaced |
| 200, unparseable | as a server error |
| 401 (renewal failed) | session ends; nothing shown (`SessionEnded`) |
| 404 | vault not found, for the whole screen |
| 422 on Recently viewed | `Unavailable` |
| network error, 429, 5xx | copy shown with the notice, else `Failed` with Try again |

## Navigation (inside the app)

| From | Action | To |
|---|---|---|
| Vault list | tap a vault | `VaultDestination(id)` |
| Dashboard | choose another vault in the switcher | `VaultDestination(other)`, popping up to `VaultsDestination` |
| Dashboard | "All my vaults" | back to `VaultsDestination` |
| Dashboard | Back | `VaultsDestination` |
| Dashboard | initials | account sheet (existing) |
| Dashboard | search, see all, rows, other tabs | nothing (disabled) |
