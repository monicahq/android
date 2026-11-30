# Research: Vault Card Details

Every decision below was taken by reading the app's code (`vault/`, `network/`, `offline/`,
`ui/StaleNotice.kt`) and Monica's `origin/main` after PR #8062 (`VaultController`, `VaultResource`,
`ContactAvatarController`, `VaultsViewModel`, `index.blade.php`). No question was left open.

## R1. Asking for the web order

- **Decision**: `VaultRepository.vaults()` adds `sort=recent` to every page request:
  `/api/v1/vaults?sort=recent&page=N&per_page=100`. The offline copy keeps the answer's order in its
  existing `position` column, so it reads back in the same order with no change.
- **Rationale**: the instance computes the order (last visit first, never opened last, then
  position), so the app and the web cannot disagree (spec FR-001, FR-008). Paging stays stable
  because the instance's order ends on position and id.
- **Older instance**: before #8062 the controller ignored unknown query parameters
  (`VaultController::index` read only `per_page`), so it answers in position order: the list works
  as today (spec FR-016).
- **Alternatives considered**: sorting on the phone by `last_visited_at` (duplicates the instance's
  rule and its tie-breaks; rejected by FR-008).

## R2. Reading the new attributes

- **Decision**: `VaultAttributes` gains three optional fields, `last_visited_at: Long?`,
  `faces: List<FaceObject>?` and `upcoming_reminder_count: Int?`, all defaulting to `null`. `Vault`
  gains `lastVisitedAt: Long?` (milliseconds), `faces: List<Face>?` and `upcomingReminderCount: Int?`.
- **Rationale**: `null` means "the instance did not say" (older instance), which is how the card
  knows to leave a detail out (FR-016). An instance that says "never opened" sends
  `last_visited_at: null` too, so the card cannot tell it from an older instance by that field alone:
  the presence of `faces` (always an array on a new instance) is the marker. See R6.
- **Alternatives considered**: a separate "details supported" flag from `/api/v1/me` or the
  instance's version (an extra call or a version table for one screen; rejected as not simple).

## R3. Fetching a photo with the session

- **Decision**: `ApiClient` gains `getImage(url: String): ApiResult<ByteArray>`. It accepts only an
  absolute address of the client's own origin (any other answers `NotFound` without a request, so the
  token never leaves the instance), sends `Accept: image/*`, and goes through the same token,
  renewal, 401, 404 and discard handling as `get`. To carry bytes, `HttpAnswer` keeps the body as
  `ByteArray`; `get`/`post` decode it to text as before.
- **Rationale**: `avatar_url` is an API address that answers only to the bearer token (contract,
  `GET /vaults/{vault}/contacts/{contact}/avatar`), so a plain image loader cannot fetch it. Putting the
  request in `ApiClient` reuses the origin check and renewal instead of copying them.
- **Alternatives considered**: Coil with an OkHttp interceptor adding the token (a new library, a disk
  cache to switch off, and a second place that adds credentials; rejected by principle I and by the
  "no photo on the phone" clarification); building the address from vault and contact ids (the
  instance already gives it, and may change its shape).

## R4. Where photos live: memory only

- **Decision**: a new `contact/AvatarRepository` keeps fetched photos in memory, keyed by address, for
  at most one hour (the instance's `max-age=3600`), up to 200 entries, and forgets everything when the
  session's owner changes. Nothing is written to disk: the HTTP client has no cache
  (`HttpClients.create`), and the offline copy stores no address and no image.
- **Rationale**: clarification "Initials offline": photos are never stored on the phone, so session-end
  erasure has nothing new to cover. The memory cache keeps a reload, or returning to the list, from
  fetching the same photos again (FR-010). 200 entries of 96 px WebP (a few kilobytes each) stay well
  under a megabyte.
- **Package**: a face is a contact, so its photo belongs to the contact resource, the first file of
  the future `contact/` package (docs/architecture.md: one package per resource).
- **Alternatives considered**: keeping photos in the offline copy (rejected in clarification); no
  cache (each pull to refresh would fetch up to 400 images).

## R5. Who loads photos, and how the screen gets them

- **Decision**: `VaultsViewModel`, after each list it shows (copy or answer), asks
  `AvatarRepository` for the photos of the faces that have an address and are not loaded yet, a few at
  a time, and adds each one to `VaultsUiState.avatars: Map<String, Avatar>` (keyed by address).
  `Avatar` wraps the bytes. The screen decodes them with `BitmapFactory` inside `remember(avatar)`; a
  photo that does not decode, or is missing, shows initials.
- **Rationale**: the state stays in one `StateFlow` (principle II) and the ViewModel is JVM-testable
  with a fake repository returning bytes. Decoding a 96 px image is cheap enough for composition and
  keeps Android graphics out of the ViewModel.
- **Concurrency**: OkHttp already runs at most five requests per host; the ViewModel starts the loads
  in its scope, so leaving the screen cancels them.
- **Offline copy**: faces from the copy have no address (R7), so offline nothing is requested and
  every face shows initials, as clarified.
- **Alternatives considered**: a composable that fetches its own image (state outside the ViewModel,
  not testable on the JVM); `ImageBitmap` in the state (needs Android graphics in JVM tests).

## R6. Drawing the card

- **Decision**: when the vault has `faces` (a new instance), the card shows:
  1. under the name, the opened line ("Opened 3 days ago" or "Not opened yet") in place of today's
     contacts line;
  2. a row of up to four 30 dp circles, photo or initials (`personInitials`, or a person shape), then
     "and N more" when `contactCount > 4`, or "Nobody in it yet" when `faces` is empty;
  3. a footer, separated by a line, with the count of `upcomingReminderCount` and the caption "Dates
     this month".
  Without `faces` (older instance) the card is today's card: contacts line, badge, nothing else.
- **Rationale**: same layout as the web card and the design frame, minus "Open tasks" (FR-007). The
  contacts line goes because the faces and "and N more" say the same thing; TalkBack still says the
  number (FR-013).
- **"And N more"**: `contactCount - 4`, as the web computes it (`Vault::FACES_SHOWN`). The web counts
  every contact while faces skip partial and archived ones; the app follows the web exactly (spec
  Edge Cases).
- **Footer count when missing**: if a new instance ever omitted `upcoming_reminder_count`, the footer
  is left out rather than showing 0 (FR-016).

## R7. Offline copy: one migration, one JSON column

- **Decision**: `OfflineDatabase` goes to version 2 with a Room `AutoMigration(from = 1, to = 2)`
  adding three nullable columns to `vaults`: `last_visited_at INTEGER`, `upcoming_reminder_count
  INTEGER`, `faces TEXT`. `faces` holds the faces as JSON (`[{"id": "...", "name": "..."}]`), without
  the photo address. The exported schema `2.json` is committed, and a migration test opens a version 1
  database and reads it back at version 2.
- **Rationale**: faces are read and written only with their vault, never queried, so a column is the
  simplest correct storage; a child table would need its own five synchronisation columns and update
  rule for no gain. Additive nullable columns are what `AutoMigration` handles without code. A row
  copied before the upgrade reads back with `faces = null`, which draws today's card until the next
  answer: never a wrong value.
- **Why not the address**: the clarification keeps photos off the phone. The address alone is not a
  photo, but without it the copy cannot trigger requests from stale data, and offline it would be
  useless anyway.
- **Alternatives considered**: a `vault_faces` table (more code, same behaviour); a destructive
  migration (forbidden by the offline contract).

## R8. Relative time

- **Decision**: move the private `relativeTime(since, now)` of `ui/StaleNotice.kt` to an internal
  `ui/RelativeTime.kt` and use it for both the stale notice and the opened line: "Opened %1$s" with
  "3 days ago" / "il y a 3 jours", in the screen's locale. A visit in the future or under a minute
  gives ICU's "now" ("Opened now" / "Ouvert maintenant").
- **Rationale**: one formatter, already tested, already locale-correct; the spec's "just now" in the
  edge case becomes ICU's "now", same meaning.
- **Time source**: `VaultsScreen` takes `now: () -> Long` (default the system clock) so UI tests are
  deterministic and the copy's opened line is computed against now when shown (FR-012).
- **Alternatives considered**: `DateUtils.getRelativeTimeSpanString` (second formatter with different
  wording for the same idea).

## R9. Wording

From Monica's `lang/en.json` and `lang/fr_FR.json`:

| Key | English | French |
|---|---|---|
| `vault_opened` | Opened %1$s | Ouvert %1$s |
| `vault_not_opened` | Not opened yet | Pas encore ouvert |
| `vault_nobody_yet` | Nobody in it yet | Personne dedans pour l’instant |
| `vault_more_faces` (plurals) | and %1$d more | et %1$d de plus |
| `vault_dates_this_month` | Dates this month | Dates ce mois-ci |
| `vault_dates_this_month_spoken` (plurals) | %1$d date this month / %1$d dates this month | %1$d date ce mois-ci / %1$d dates ce mois-ci |

The spoken plural is new (the web shows a number above a caption, which TalkBack would read as "2,
Dates this month"); it follows the web's words.
