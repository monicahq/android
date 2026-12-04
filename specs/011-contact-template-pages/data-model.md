# Data Model: Contact Template Pages, Every Field Drawn by Type

Two sides: the additions to Monica's contact pages answer (server), and the app's types that read
and draw them. Wire shapes are in [contracts/monica-api.md](contracts/monica-api.md).

## Monica (server)

No table, column or migration. Everything is read from existing models:

| Answer key | Source |
|------------|--------|
| `stores_value` | `Field::type->storesValue()` |
| `help_text` | `fields.help_text` |
| `choices` | `ValueListItem` labels of `field_values.value_list_item_ids`, by `position` (as `FieldValueFormatter::choices()`) |
| `address_lines` | `FieldValueFormatter::addressLines(value_json, account_id)` |
| `reminder` | `FieldReminderBlock(user, record, field, reminder)->mark()`, reminders of the contact keyed by `field_id` (as `ContactViewModel::reminders()`) |
| `record` | `FieldValue::relatedContact` (`uuid`, `name`, `initials`, `avatar_colour`, `is_partial`) or `relatedEntity` (`uuid`, `name`, `entityType->name`) |
| `file.mime_type`, `file.size` | `files.mime_type`, `files.size_in_bytes` |
| `file.content` | `route('api.v1.contacts.files.content.show', [vault, contact, file])` |

Eager loads added to `ContactPagesResource::loadValues()`: `relatedEntity.entityType` (already),
the chosen items of multiselects, and the contact's reminders with their field id, so the answer
stays one query per kind, not per field.

**Content route lookup** (`ContactFileContentController::show`): account → vault (`addressedBy`) →
contact of the vault (`addressedBy`) → `FieldValue` of that contact, `attached()`, whose `file`'s
`uuid` matches and whose field type `holdsAFile()` → if `field.is_sensitive` and the key lacks the
sensitive fields scope: not found → the file on its disk, else not found.

## Android app

### `FieldShown` (in `contact/ContactPage.kt`, serializable, kept in the offline copy)

| Property | Type | From | Notes |
|----------|------|------|-------|
| `id`, `label`, `type`, `value`, `isHidden`, `rows` | unchanged | | |
| `holdsValue` | `Boolean = true` | `stores_value` | false for heading, help, divider |
| `helpText` | `String? = null` | `help_text` | |
| `tag` | `String? = null` | `input.label_wording` | phone, email, address label pill |
| `raw` | `String? = null` | `input.value` (string) | phone, email, url; replaces `reach` |
| `isTrue` | `Boolean? = null` | `input.value` (boolean) | boolean fields |
| `choices` | `List<String>? = null` | `choices` | |
| `addressLines` | `List<String>? = null` | `address_lines` | |
| `reminder` | `String? = null` | `reminder` | the instance's sentence; shown as a bell |
| `record` | `LinkedRecord? = null` | `record` | |
| `file` | `FieldFile? = null` | `file` | replaces `fileName` |

All new data is null when `isHidden`. A row written by the 009 version decodes with these defaults
(`ignoreUnknownKeys`, defaults), so no migration.

### `LinkedRecord`

`kind: RecordKind` (`Contact`, `Entity`, `Unknown` for a value the app does not know), `id`,
`name`, `initials: String?`, `avatarColour: String?`, `isPartial: Boolean = false`,
`entityType: String?`.

### `FieldFile`

`name`, `mimeType: String?`, `size: Long?`, `contentUrl: String?`. The `contentUrl` is an
instance address answered only to the session's token; the copy keeps it (it is not a photo, and
names a file the copy already names).

### `FieldDisplay` (in `contact/ContactPageRules.kt`, not kept)

```text
Text(text)                       text, select, radio, number, duration, date, recurring_date, unknown types
Paragraph(text)                  textarea
YesNo(isYes)                     boolean
Link(kind: Phone|Email|Url, text, uri)
Chips(choices)                   multiselect
Address(lines, uri)
Relation(record, contactToOpen: String?)
File(name, extension: String?, mimeType, size, contentUrl)
Picture(name, contentUrl)        image, avatar
Rows(rows)                       repeater
Heading(text) | Help(text) | Divider
Hidden | NotRecorded
```

`fieldDisplay(field)` picks one (order in research R6). A type whose new data is missing falls back
to `Text(value)` or `NotRecorded`.

### Pure functions (in `ContactPageRules.kt`, all unit tested)

- `fieldDisplay(field): FieldDisplay`
- `linkUri(type, raw): String?`: `tel:` / `mailto:` (percent-encoded, as `actionUri`), url with
  `https://` added when it has no scheme, null for any scheme other than http and https.
- `mapUri(lines): String`: `geo:0,0?q=` + encoded lines joined with ", ".
- `fileExtension(name): String?`
- `rowCard(row): RowCard(title: FieldShown?, others: List<FieldShown>)`: the first filled answer (title) and the rest.
- `contactToOpen(record): String?`
- `picturesOf(page): List<String>`: the content addresses of the visible picture fields of a page
  (rows included), for the fetcher.
- `filledCount` unchanged in meaning; layout fields are never counted.
- `reachableBy` reads `raw` instead of `reach`.

### `ContactUiState` additions (in `ContactViewModel.kt`)

| Property | Type | Notes |
|----------|------|-------|
| `pictures` | `Map<String, Avatar>` | fetched pictures by content address, memory only |
| `openedPicture` | `String?` | content address of the picture shown full screen; in `SavedStateHandle` |
| `openingFile` | `String?` | file id being downloaded (row shows progress, no double tap) |
| `fileToOpen` | `OpenedFile?` | one-shot: path and MIME type the screen hands to an app, then `fileHandled()` |
| `message` | existing | gains `NoAppForFile`, `NoAppForLink`, `FileUnavailable`, `NotAvailableOffline` |

Events: `openPicture(contentUrl)`, `closePicture()`, `openFile(file)`, `fileHandled()`,
`noAppForField()`. Pictures are fetched by the view model itself when a template tab is selected or
the pages arrive.

### `ContactFiles` (new, `contact/ContactFiles.kt`)

`suspend fun download(file: FieldFile, fileId: String): FileResult` → `Saved(path, mimeType)`,
`Offline`, `Failed`. Writes `cacheDir/opened-files/<fileId>/<name>`; deletes that folder's entries
older than a day first. `fun erase()` deletes the folder. `RoomOfflineCopy.erase()` deletes the same folder, handed to it as `erasedWith`.

### `AvatarRepository`

Gains `maxEntries: Int = MAX_ENTRIES` in its constructor. A second instance, `pictures`
(`maxEntries = 30`), is created in `MonicaApplication` for field pictures.

## State transitions

```text
Picture field: no bytes ──page shown──▶ fetching ──ok──▶ thumbnail
                                          └─fail/offline──▶ placeholder with name
thumbnail ──tap──▶ openedPicture = id (full screen) ──close/back──▶ null

File field: idle ──tap──▶ openingFile = id ──Saved──▶ fileToOpen ──screen launches──▶ fileHandled → idle
                                 ├─Offline──▶ message NotAvailableOffline → idle
                                 └─Failed───▶ message FileUnavailable → idle
             launch throws ActivityNotFound ──▶ noAppFor(File) → message NoAppForFile
```
