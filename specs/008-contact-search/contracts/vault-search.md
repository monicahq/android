# Contract: Vault search, people only

The app reads one existing endpoint of the Monica API (`../monica/resources/docs/api/21-search.php`,
`app/Http/Controllers/Api/SearchController.php`). No Monica change.

## Request

```
GET /api/v1/vaults/{vaultId}/search?query={text}&scope={vault|account}&group=people&page={n}&per_page=25
Authorization: Bearer {access token}
Accept: application/json
```

- `query`: the trimmed text, URL-encoded, 2 to 255 characters (never sent shorter, R2).
- `group=people`: always (research R1); without it `page` is ignored.
- Rate limit: 60 per minute per token. With the 300 ms pause, typing does not reach it.

## Answer 200

```json
{
  "data": [
    {
      "group": "people",
      "label": "People",
      "total": 31,
      "next_page": 2,
      "results": [
        {
          "type": "contact",
          "id": "9f1c3a2e-7b4d-4c1a-8e2f-5d6b7a8c9e01",
          "name": "Dwight Schrute",
          "vault": { "id": "2c7e9b14-1f3a-4d5e-9a8b-6c4d3e2f1a07", "name": "Dunder Mifflin" },
          "archived": false,
          "date": null,
          "matched": { "label": "Employer", "excerpt": "Schrute Farms" }
        }
      ]
    }
  ],
  "meta": { "query": "farms", "scope": "vault" }
}
```

- `data` is empty when nobody is found: `SearchResults(people = [], total = 0, nextPage = null)`.
- `matched`: null when found in the name; `excerpt` null for a link or a sensitive value.
- Unknown fields are ignored; `label` and `date` are not used.

## Other answers

| Status | Meaning | App |
|--------|---------|-----|
| 401 (after renewal) | session ended | `ApiResult.SessionEnded` → welcome screen (FR-018) |
| 404 | vault not the account's (deleted meanwhile) | `ApiResult.NotFound` → `Failed(ServerError)`, generic error with Try again |
| 422 | text too short | `SearchOutcome.TooShort` |
| 429 | rate limited | `Failed(ServerError)`, Try again |
| 503 | search engine down | `AuthError.Unavailable` → `SearchOutcome.Unavailable` (FR-016) |
| network failure, timeout | offline | copy of People, else `NeedsConnection` (FR-015a/b) |

## Offline source (existing, read only)

`OfflineCopy.people.one(vaultId, filter)` for `Everybody`, `Favourites`, `Partial`; for "Every
vault", for each vault of `OfflineCopy.vaults.all()`. Fields used: `PersonListed.id`, `name`,
`details`; the vault's `name` from the vault copy.
