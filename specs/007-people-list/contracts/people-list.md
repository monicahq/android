# Contract: People list (Monica API, read only)

Source: `resources/docs/api/06-contacts.php` in the Monica repository ("List contacts").

## Request

```http
GET /api/v1/vaults/{vaultId}/contacts?filter={all|favourites|names-only}&sort=name&direction=asc&page={n}&per_page={50|1}[&query={text}]
Authorization: Bearer <token>
Accept: application/json
```

| Use | Parameters |
|---|---|
| Page of the current filter | `filter`, `page=n`, `per_page=50`, `query` when searching |
| Chip counts (R3) | `filter=all\|favourites\|names-only`, `per_page=1`, no query |
| Header count while searching | `filter=favourites`, `per_page=1`, `query` |

## Response (fields read)

```json
{
  "data": [{
    "id": "c4a1f7b2-…",
    "attributes": {
      "name": "Pam Beesly",
      "avatar_colour": "#0ea5e9",
      "avatar": { "id": "…", "url": "…" } | null,
      "is_favourite": true,
      "is_partial": false,
      "is_me": false,
      "last_interaction_at": 1756166400 | null
    },
    "columns": [
      { "source": "email", "values": ["pam@dundermifflin.com"] },
      { "source": "phone", "values": ["+1 570 555 0162 (Work)"] },
      { "source": "last-spoke", "values": [] }
    ]
  }],
  "meta": { "page": 1, "per_page": 50, "total": 130 }
}
```

- The app reads the photo from `{instance}/api/v1/vaults/{vaultId}/contacts/{id}/avatar` when `avatar`
  is not null. That is the address a key reads, and specs/006 uses it already.
- Unknown fields are ignored. A missing `columns` array means no second line.

## Outcomes

| Answer | App |
|---|---|
| 200 | rows appended or replaced; copy written when there is no query |
| 404 | `ListState.VaultNotFound` (the existing "vault not found" message) |
| 401 or a refused renewal | the session ends (existing `ApiResult.SessionEnded`) |
| 422 | `AuthError.ServerError` (the app only sends valid parameters) |
| 429, 5xx, offline, timeout | the copy with the stale notice, else the error with Try again; while searching, offline shows "Searching needs a connection" |
