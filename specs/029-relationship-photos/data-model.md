# Data model: Photos of related people

## Related person (`LinkedPerson`, Android)

| Field | Type | Notes |
| --- | --- | --- |
| id | string | unchanged |
| name | string | unchanged |
| role | string? | unchanged |
| isPartial | boolean | unchanged; a partial contact never gets a photo |
| avatarColour | string? | new. The instance's `avatar_colour`, drawn through `faceColour` |
| avatarUrl | string? | new. Where the photo is fetched; null without a photo, and always null in the offline copy |

Rules:
- `avatarUrl` is set only when the instance says the person has a photo (`avatar` not null).
- `withoutPhotos()` on the relationships part sets every `avatarUrl` to null and keeps the colour.
- Photos (`Avatar`) live in the view model state, keyed by address, in memory only.

## Screen state

`ContactUiState` gains (or reuses) a map address -> `Avatar` for the photos of related people.
A person's face is `faceShown(name, photos[avatarUrl])`: the photo when fetched, initials otherwise.

## Server

`contact_a` / `contact_b` of a relationship gain `avatar_colour` (string) and `avatar`
(`{id, url}` | null). Nothing removed.
