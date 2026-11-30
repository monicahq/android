# Contract: Vault Card Details

## What the app consumes from the instance

Defined by Monica PR #8062 (`specs/167-vault-card-api/contracts/api.md` in the Monica repository).

| Call | Used for |
|---|---|
| `GET /api/v1/vaults?sort=recent&page=N&per_page=100` | The list in the web order, with `last_visited_at`, `faces`, `upcoming_reminder_count` |
| `GET /api/v1/vaults/{id}` | Unchanged use (vault screen); the new attributes are read and kept too |
| `GET <faces[].avatar_url>` | A face's photo, with the bearer token, only when it is on the instance's origin |

Answers handled for the photo: 200 → photo; 404, any failure, other origin, undecodable bytes →
initials, silently; 401 → renewal as for every call; session ended → the app leaves the list as today.

## What the screen shows (UI contract)

A card for a vault with `faces` (current instance):

```
┌──────────────────────────────────────────┐
│ [P]  Personal                 (Default)  │
│      Opened 3 days ago                   │
│                                          │
│  (●)(●)(PB)(DS)  and 21 more             │
├──────────────────────────────────────────┤
│  2                                       │
│  Dates this month                        │
└──────────────────────────────────────────┘
```

- Faces: 30 dp circles, photo or initials, hidden from TalkBack individually.
- Empty vault: "Nobody in it yet" in place of the faces.
- Footer left out when `upcoming_reminder_count` is missing.

A card for a vault without `faces` (older instance, or a copy written before the upgrade): today's
card, unchanged.

Spoken label of a card (one control), in the order of the card:

`<name>, <opened line>, <Default vault>, <N contacts | No contacts>, <N dates this month>`

Parts that are not shown are not spoken. The faces row is cleared for TalkBack and says the number
of contacts; a custom semantics key (`ShownFaces`, never exposed to accessibility services) lists
what it shows for UI tests.

## Strings

See research.md, R9. Every key exists in `values/strings.xml` and `values-fr/strings.xml`.
