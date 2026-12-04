# Research: Contact Template Pages, Every Field Drawn by Type

Each decision below settles an unknown of [plan.md](plan.md). Sources: the Monica repository
(`../monica`, at `817dc7049`, "feat(api): read contact pages (#8120)") and this repository as built
by `specs/009-contact-page`.

## R1. What the pages answer gives today, and what is missing

**Finding**: `ContactPagesResource::field()` gives `id`, `key`, `label`, `type`, `is_required`,
`is_sensitive`, `is_hidden`, `value` (the web's wording, from `FieldValueFormatter::format()`),
`input` (`FieldValueInput::of()`: `value`, `label_id`, `label_wording`, `year_is_unknown`,
`month_is_unknown`), `file` (`id`, `name`, `url` to the **web** route `files.show`) and `rows`.
Sections drop every field whose type does not `storesValue()` (divider, heading, help).

Already enough: phone, email and url raw values (`input.value`, a string), the label pill of phone,
email and address (`input.label_wording`), a boolean (`input.value`, true, false or null), the text
of every simple type (`value`), the rows of a repeater.

Missing for the design:

| Need | Why `value`/`input` is not enough |
|------|-----------------------------------|
| Multiselect chips | `value` joins labels with a translated `", "` (a label may hold a comma); `input.value` gives ids only |
| Address lines | `value` joins lines with `", "`; `input.value` gives parts and a country code, not the lines the web draws |
| Reminder bell on a date | Not in the answer; the web asks `FieldReminderBlock::mark()` (named `ContactReminderBlock` when this was written) |
| Relation row | `input.value` is a bare uuid: contact or entity unknown, no name, initials or colour, no partial flag |
| File tile and picture | No MIME type, no size; `file.url` is a web route that refuses an API key |
| Heading, help, divider | Left out of `fields` |

**Decision**: add these to Monica (R2, R3) rather than parse the wording in the app.

**Rationale**: the constitution forbids working around a missing endpoint, and parsing translated
wording breaks on a comma in a label or a new locale.

**Alternatives rejected**: splitting `value` on `", "` (wrong on labels holding a comma, and the
separator is translated); building address lines from parts in the app (duplicates
`FieldValueFormatter::addressLines()`, country names need the instance's list); a second request per
relation (one request per field, against the rate limit of 60 a minute).

## R2. The shape of the additions to the pages answer

**Decision**: new keys **beside** the existing ones on each field object, `null` when they do not
apply, so every current client keeps working (FR-M-008). Full shape in
[contracts/monica-api.md](contracts/monica-api.md).

- `stores_value` (bool): false for divider, heading and help.
- `help_text` (string|null): the field's own help (`fields.help_text`). For a help field it is the
  text to show; the web shows it under any input too.
- `choices` (list of strings|null): multiselect only, the chosen items' labels by list position,
  as `FieldValueFormatter::choices()` orders them.
- `address_lines` (list of strings|null): address only, `FieldValueFormatter::addressLines()`.
- `reminder` (string|null): date and recurring date only, `FieldReminderBlock::mark()`, the
  sentence the web's tooltip shows.
- `record` (object|null): relation only: `{type: "contact"|"entity", id, name, initials,
  avatar_colour, is_partial, entity_type}`; contact keys `initials`, `avatar_colour`, `is_partial`
  are null for an entity, `entity_type` (its type's name) is null for a contact.
- `file` gains `mime_type`, `size` (bytes) and `content` (API address of the content route, R3).
- Divider, heading and help fields are listed among their section's fields and a repeater's
  row fields, in position order, with `value`, `input`, `file`, `rows` and the keys above null
  (except `help_text`).
- A field hidden for sensitivity (`is_hidden`) carries none of the new data (FR-M-009).

**Rationale**: the same keys at the same place for every type; a client that ignores them is
unchanged; the documentation describes each once.

**Alternatives rejected**: a `display` object per type (a second vocabulary for the same data);
putting layout fields in a separate list per section (loses their place among fields).

**Compatibility note**: today's doc says layout fields "are left out". Listing them is a change a
strict client could notice; the Android app built in 009 would show them as "Not recorded" fields.
Both are handled: the doc is rewritten (FR-M-011) and the app reads `stores_value` (R5) in the same
release. The iOS app is told in the Monica pull request.

## R3. Reading a contact file's content with an API key

**Finding**: only group files have an API content route (`GroupFileContentController`, streams the
file with its type, `Cache-Control: private, max-age=31536000, immutable`, `nosniff`, and
`File::contentDisposition()`). No MCP tool mirrors it. Field images have no smaller copy
(`CreateFile` writes `variants: null`; only the contact avatar has one).

**Decision**: `GET /api/v1/vaults/{vault}/contacts/{contact}/files/{file}/content`, route name
`api.v1.contacts.files.content.show`, controller `Api\ContactFileContentController::show`, a copy of
the group one scoped through the contact: the vault of the account, the contact of the vault, a file
held by an attached field value of that contact (top level or in a row). A file held by a sensitive
field is not found for a key without the sensitive fields scope (same check as
`ContactPagesController::reachesSensitiveFields()`). No MCP tool: it returns bytes, not JSON, and
the group route set the precedent (FR-M-010).

**Rationale**: smallest new surface, same headers and refusals as an existing, tested route.

**Alternatives rejected**: making the web route `files.show` accept tokens (mixes the two guards);
a thumbnail parameter (no variants exist for field files; the app downsamples, R7).

## R4. MCP and documentation

**Finding**: `GetContactPages` mirrors `api.v1.contacts.pages.show` through
`MirrorsAnApiCapability::answerThroughApi()`, so it returns the new keys with no code change.
`.claude/rules/mcp.md`: a mirroring tool gets no test of its own; the controller's feature test
proves the answer. The documentation is `resources/docs/api/06-contacts.php`
(`$contactPagesAttributes` and the endpoint entries).

**Decision**: update the `#[Description]` of `GetContactPages` to name `choices`, `address_lines`,
`reminder`, `record`, the file's `mime_type`, `size`, `content`, and the layout fields with
`stores_value: false`. Add each attribute to `$contactPagesAttributes`, rewrite the `fields` line
("A divider, a heading and a help text hold no value and are left out"), update the example answer,
and add an endpoint entry for the content route modelled on `group-files-content-show` in
`31-group-files.php`.

## R5. Reading the additions in the app

**Decision**: extend the private DTOs of `ContactRepository` (`FieldObject`, `FileObject`, new
`RecordObject`) and `FieldShown` with nullable, defaulted properties:

- `tag` (from `input.label_wording`), `raw` replacing `reach` and now kept for phone, email and url,
  `isTrue` (boolean `input.value`), `choices`, `addressLines`, `reminder`, `helpText`,
  `holdsValue` (from `stores_value`, default true), `record`, `file` (`FieldFile`: name, mimeType,
  size, contentUrl) replacing `fileName`.

The offline copy stores `ContactPages` as JSON (`contact_parts`). Defaults let a row written by the
009 version decode (kotlinx `ignoreUnknownKeys` is already on for reads; new fields have defaults),
so no database migration. `reach` becomes `raw` and `fileName` becomes `file`; an old row decodes them as null (quick actions
and file names missing until the next online read replaces it).

**Alternatives rejected**: a database migration to rewrite old rows (they are replaced within one
online open anyway); keeping `fileName` beside `file` (two sources for one name).

## R6. Choosing a drawing per field: one pure function

**Decision**: widen `FieldDisplay` in `ContactPageRules.kt` and keep `fieldDisplay(field)` as the
single decision, unit tested per type. Order of checks: hidden → layout (`!holdsValue`: Heading,
Help, Divider) → rows → picture (image/avatar with a file) → file → relation with record →
multiselect with choices → address with lines → link (phone/email/url with raw) → boolean with
`isTrue` → paragraph (textarea) → text → not recorded. Anything missing falls through to `Text` of
the instance's `value`, so an instance without the Monica changes draws as today (FR-003). The tag,
the reminder mark and the field label are read by the screen from `FieldShown` directly.

Pure helpers beside it, each tested: `linkUri(type, raw)` (`tel:`, `mailto:`, `https://` added when
no scheme, any scheme but http/https refused), `mapUri(lines)` (`geo:0,0?q=` + encoded joined
lines), `fileExtension(name)` (upper case, at most 4 letters, null without one), `rowCard(row)`
(first filled answer as title; the rest are the card's columns), `contactToOpen(record)` (its id when a
non-partial contact, else null).

**Rationale**: Principle IV: every decision outside the composable. One `when` the screen
switches on.

## R7. Pictures (image and avatar fields)

**Decision**: fetch through `ApiClient.getImage(contentUrl)` (same origin check, session token,
image `Accept`) with a second `AvatarRepository` instance, `pictures`, whose memory limit becomes a
constructor parameter (`maxEntries`, 30 for pictures, 200 kept for faces). Held in memory only, for
the session, never on disk (as faces, `specs/005-vaults-list-details` R4), so nothing new to erase.
The view model fetches the pictures of the selected template page through `PhotoFetcher` and keeps
them in `ContactUiState.pictures`. The screen decodes a thumbnail downsampled to its cell
(`BitmapFactory.Options.inSampleSize`) and the full-screen viewer at screen size.

The full-screen viewer is a full-screen `Dialog` (Compose `DialogProperties(usePlatformDefaultWidth
= false)`): dark background, name, close button, system back closes. Which picture is open is
`ContactUiState.openedPicture` (the picture's content address, found again on the pages), saved in
`SavedStateHandle` like the tab. The view model fetches the pictures itself when a template tab is
selected or the pages arrive; each picture field shows one thumbnail a third of the width (no grid
grouping consecutive fields).

**Alternatives rejected**: Coil (a library for one screen, Principle I; it would also need the
session's token and an erasable disk cache); keeping pictures in the offline copy (size, and the
copy holds no photo by design).

## R8. Opening a file

**Decision**: a new `ContactFiles` class (`contact/ContactFiles.kt`) downloads the content
(`ApiClient` gains `getBytes(url)`, same-origin, `Accept: */*`) into
`cacheDir/opened-files/<file id>/<name>`, replacing an earlier copy, and returns it; the screen hands
it to `Intent.ACTION_VIEW` with a `FileProvider` URI, its MIME type and
`FLAG_GRANT_READ_URI_PERMISSION`. A new `FileProvider` is declared in the manifest, exposing only
`opened-files/` (`res/xml/file_paths.xml`). `ActivityNotFoundException` → "No app on this phone can
open this file".

The folder is excluded from backups (cache is never backed up) and is erased in the one erasure
place: `RoomOfflineCopy.erase()` (session end and 30 days) also deletes `opened-files/`, so
Principle VIII's "erasure is done in one place" holds. It is also cleared at each new open of a file
older than a day, so files do not pile up during a long session.

**Alternatives rejected**: streaming a `content://` from memory (another app may read it after the
screen is gone); `DownloadManager` (writes to shared storage, outlives the session).

## R9. Links, addresses and relations

**Decision**: phone, email, url and address fields launch from the screen like the quick actions
(`context.startActivity` with `ACTION_VIEW`/`ACTION_DIAL`, catching `ActivityNotFoundException`
into the view model's existing message, with a new `noAppForField()` beside `noAppFor(action)`). Phone uses `ACTION_DIAL` (nothing is dialled). Address uses `geo:0,0?q=`, the
documented query form that every maps app handles. A relation to a contact navigates with the
existing `actions.onContact(id)`; anything else has no click.

## R10. Words and their translations

**Decision**: reuse the web's strings and `lang/fr_FR.json`: "Yes"/"Oui", "No"/"Non", "Not
recorded"/"Non renseigné" (already in the app). New strings for accessibility and messages, in
English and French: "Reminder set", "Open photo: %1$s", "Close photo", "Call %1$s", "Write to
%1$s", "Open %1$s", "Get directions to %1$s", "Open %1$s" (file), "Contact" (relation line), "%1$s ·
%2$s" (file line), "No app on this phone can open this file", "This file cannot be opened right
now", "Not available offline". The reminder sentence and file sizes come from the instance and
`android.text.format.Formatter.formatShortFileSize()` (locale aware).
