# Data Model: Edit and Delete a Contact

## Changed: `ContactHeader` (`contact/ContactPage.kt`, kept in the offline copy)

| Field | Type | From the API | Note |
|---|---|---|---|
| `name` | `ContactName?` | `prefix`, `first_name`, `middle_name`, `last_name`, `suffix`, `nickname`, `maiden_name` | null in copies written before this feature: the name section then needs a connection (research R10) |
| `structureVersionId` | `String?` | `structure_version_id` | the current template version, to tick it (R6) |
| `otherNameWays` | `Boolean` | `name_representations.size > 1` | adds the "changed on the web" line (R3) |

Existing fields used: `isMe`, `isPartial`, `isArchived`, `templateName`, `avatarUrl`, `initials`,
`avatarColour`. New fields have defaults, so older copies still decode.

## New: `ContactName`

| Field | Max length (typing) | API key |
|---|---|---|
| `prefix` | 50 | `prefix` |
| `firstName` | 255 | `first_name` |
| `middleName` | 255 | `middle_name` |
| `lastName` | 255 | `last_name` |
| `suffix` | 50 | `suffix` |
| `nickname` | 255 | `nickname` |
| `maidenName` | 255 | `maiden_name` |

Each is a `String` (empty when not set). `changesFrom(baseline): Map<String, String?>` keeps only
fields whose trimmed value differs; an empty value maps to `null` (cleared).

## New: `ContactEditUiState` (`contact/ContactEdit.kt`)

```
ContactEditUiState
├── contact: EditContactState      Loading | Ready(header, staleSince?) | NotFound | Failed(error)
├── name: NameSection              fields, baseline, saving, fieldErrors: Map<key,String>, error?, needsConnection
├── photo: PhotoSection            working: None|Uploading|Removing, message: PhotoMessage?
├── template: TemplateSection      Loading | Hidden | Failed(error) | Ready(choices, current, chosen?, preview: PreviewState, changing)
├── partial: PartialSection        Hidden | Ready(refusal: Refusal?, noRelationship, working, error?)
├── deletion: DeletionSection      refusal: Refusal?, deleting, error?
├── dialog: EditDialog             None | Discard | RemovePhoto | MakePartial | Delete
├── closed: Boolean                the screen asked to close (back to the contact)
├── deleted: String?               the deleted contact's name: SignedInApp opens People
└── edited: Boolean                something changed: the contact screen reloads (R8)
```

- `Refusal`: a fixed sentence from resources (Me, archived) or the instance's own words.
- `PhotoMessage`: `TooBig`, `WrongType`, `NoCameraApp`, `UploadsOff`, `Refused(text)`, `Failed(error)`.
- `PreviewState`: `None | Loading | Ready(groups, hiddenCount) | Refused(text) | Failed(error)`.

### Transitions (name)

`edit(field, text)` → fields change; `save()` → nothing changed: `closed = true`; else `saving` →
Success: header replaced, `edited = true`, `closed = true` | Invalid: `fieldErrors` from `fields`,
`message` otherwise | Failed: `error`, fields kept | NotFound: `contact = NotFound`.
`back()` → changed fields: `dialog = Discard`; else `closed = true`.

### Transitions (deletion)

`askDelete()` → `dialog = Delete` (only when no refusal) → `confirmDelete()` → `deleting` → Success or
NotFound: `deleted = name` | Invalid: refusal shown | Failed: `error`.

## New: `TemplateChoice`, `TemplateVersionChoice`

| Type | Fields |
|---|---|
| `TemplateChoice` | `id`, `name`, `versions: List<TemplateVersionChoice>` (newest first), `several: Boolean` |
| `TemplateVersionChoice` | `id` (structure version id), `number`, `publishedAt: Long?`, `isLatest`, `isCurrent` |

Built by `templateChoices(templates, versions, currentVersionId)`; the section is `Hidden` when no
version but the current one exists.

## New: `TemplatePreview`

`isChange`, `setAside`, `broughtBack` (label, section, count), `remindersStopped`,
`remindersRestarted` (label), `hiddenCount`. `previewGroups(preview)` → the web's four headings in
order, empty ones left out.

## New: `PickedPhoto` (`contact/PhotoSource.kt`)

`mediaType: String?`, `bytes: ByteArray?` (null when over 5 MB). `checkPhoto(picked)` →
`Ok(bytes, type)` | `WrongType` | `TooBig`.
