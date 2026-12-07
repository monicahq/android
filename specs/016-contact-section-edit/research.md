# Research: Edit a Section of a Contact's Page

## R1. What the instance already does, and what it lacks

- **Decision**: save through the existing `PUT /vaults/{vault}/contacts/{contact}/sections/{section}`
  (`POST` with `_method=PUT` as multipart when a file is sent). Fill the editor from the existing
  `GET …/pages` answer, whose `input` already gives each value in the shape the save takes back.
  Add to Monica, in the same pages answer, an `offer` object per field and the settings of a date's
  reminder (Story 0, [contracts/monica-api.md](contracts/monica-api.md)).
- **Rationale**: the constitution makes the API the only path and requires extending it first. The
  save already covers every type, files, new choices and reminders; only reading what a field offers
  is missing. Putting the offer in the pages answer costs no request: the contact screen has just read
  it, so the editor opens at once.
- **Alternatives**:
  - A separate `GET …/sections/{section}/form` endpoint: one more request per opening and a second
    shape of the same fields. Rejected.
  - Reading the template version (`GET /templates/{t}/versions/{v}`) and value lists
    (`GET /value-lists`): these are settings endpoints, reachable only to people allowed to manage
    templates, and they would duplicate the instance's rules about which items are offered
    (switched off, held by the contact). Rejected.
  - Reading the reminder settings from `GET …/reminders`: a reminder names its field by key and
    label, not by id, and keys are only unique inside a section. Rejected for one more attribute on
    the field.

## R2. What Monica's code says about each type

Read in `app/Enums/FieldTypeEnum.php`, `app/Helpers/FieldValueRules.php`,
`app/Actions/SetFieldValues.php` and `resources/views/components/field-input.blade.php`:

- `hasAnInput()`: text, textarea, number, boolean, url, email, phone, select, multiselect, radio,
  date, recurring date, duration, relation, file, image, address, repeater (18 types). **Avatar is not
  among them**: the save refuses it; the editor shows it read only (spec corrected).
- `canDriveAReminder()`: date and recurring date, and only at the top of a section (`reminders` keys
  are the top-level date ids).
- `mayHaveAnUnknownPart()`: recurring date only: the web shows "I do not know the year" for it
  alone. A plain date has no unknown-year box (spec corrected).
- Labels: email, phone, address use a label list when `value_list_id` is set; the item whose key is
  the open key (`takesATypedWording()`) takes a wording typed beside it (`label_wordings`).
- Choices: `exists … where is_active` – a switched off item cannot be sent; one already held stays
  held when the field is left out (FR-M-001 marks it).
- New choices: every multiple choice with a list takes `new_choices`; a wording naming a switched off
  item is refused (`ValueListItemIsStopped`, 422).
- Number: `numeric`, bounded by `options.min`/`options.max` unless inverted, else by the column.
- Duration: integer minutes, 1 to `Duration::LONGEST_IN_MINUTES`.
- Files: `max:` the instance's `monica.max_file_size_in_kilobytes`; `image` for an image;
  `options.accepted_mime_types` when set; `UploadsAreUnavailable` when the account's uploads are off.
- Relation: a contact of the vault, or an entity of the vault, of `relation_entity_type_id` when set.
- Repeater: `repeat_min`/`repeat_max`; rows sent as `{id, values, labels, label_wordings}` in order.
- Address: parts `po_box, extended, street, city, region, postal_code, country` (or `country_name`);
  `country` takes a code from `GET /countries` or `keep`.

## R3. The container: a full-screen dialog destination

- **Decision**: a Navigation Compose `dialog<ContactSectionEditDestination>` with
  `DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)`, drawing a
  Material 3 `Scaffold` with a `TopAppBar` (close icon, "Edit {section}", Save text button) – the
  Material 3 full-screen dialog. Route: `(vaultId, contactId, sectionId)`.
- **Rationale**: the spec's clarification; a destination gives its own `ViewModel` and
  `SavedStateHandle` (rotation and process death, FR-009), system back handling, and a result to the
  contact screen through the previous entry's `SavedStateHandle`, the pattern of 014
  (`CONTACT_EDITED`). A `dialog` destination keeps the contact screen underneath, so closing returns
  to the same tab and scroll position.
- **Alternatives**: a `ModalBottomSheet` like "Add a reminder" (a section can hold a dozen fields and
  repeating rows; sheets fight nested scrolling and the keyboard); editing inline in the card as the
  web does (the keyboard and pickers inside a scrolling tab list are fragile, and the state would have
  to live in `ContactViewModel`, already large). Rejected.

## R4. One view model, a draft per field

- **Decision**: `SectionEditViewModel` reads the section from the kept pages
  (`ContactRepository.cachedPart(Pages)`, replaced by the instance a moment ago) and builds a
  `SectionDraft`: per field, a `FieldDraft` (sealed by kind: text, number, duration, yes/no, choice,
  choices, labelled text, address, date, relation, file, rows, read-only) holding the stored input
  (baseline) and the typed input. Events are plain functions (`onText(fieldId, text)`,
  `onPick(fieldId, itemId)`, `addRow(fieldId)`, …). One `StateFlow<SectionEditUiState>`.
- **Changes sent**: a pure `SectionDraft.changes()` returns only fields whose typed input differs from
  the baseline, in the save's shape (`fields`, `labels`, `label_wordings`, `year_is_unknown`,
  `new_choices`, `reminders`, files). A repeater counts as changed when any row differs, is added,
  removed or moved, and is then sent whole with its row ids (the API keeps a row by id). Nothing
  changed: close without a request.
- **Rationale**: Principle IV (every decision in a tested pure function or the view model); SC-005
  (an untouched field is never sent).
- **Process death**: the typed inputs (not the baseline, which is re-read from the copy) are saved in
  `SavedStateHandle` as one JSON string after each change; picked files are saved by URI only.

## R5. Checks before sending

- **Decision**: a pure `checkDraft(draft)` gives per-field messages for what the offer lets the app
  know: required and empty, number outside its bounds or not a number, duration of 0 or too long,
  url or email not shaped as one (Android's `Patterns`), file too large or of a kind not accepted, more
  rows than allowed. Everything else is left to the instance (422 mapped to fields).
- **Rationale**: FR-007; the instance remains the judge (Product context). Messages reuse the web's
  validation wording from `lang/en.json` / `lang/fr_FR.json` where they exist ("The :attribute field is
  required." becomes the field's name filled in).

## R6. Mapping the instance's refusals to fields

- **Decision**: 422 keys are `fields.{id}`, `fields.{id}.{part}` (address), `fields.{id}.{n}.values.{child}`
  (rows), `labels.{id}`, `label_wordings.{id}`, `reminders.{id}…`, `new_choices.{id}.{n}`, and
  `fields` for the whole section. A pure `errorsByField(invalid)` maps each key to the top-level field
  id (and the row and child for repeaters); `fields` alone becomes the section message. Focus moves to
  the first field in template order holding an error.

## R7. Pickers

- Date: Material 3 `DatePickerDialog`, UTC millis as `AddReminderSheet` does
  (`pickerMillis`/`localDateFromPicker` reused). Time: Material 3 `TimePicker` in a dialog, as in
  "Add a reminder".
- Select: `ExposedDropdownMenuBox` (read-only field). Radio: `selectable` rows in a `selectableGroup`.
  Multiselect: `FilterChip`s in a `FlowRow`, plus a text field and "Add" for a new choice. Yes/No:
  `SingleChoiceSegmentedButtonRow`; tapping the picked button again unpicks it.
- Label: an `ExposedDropdownMenuBox` beside the text, and a text field for the wording when the open
  label is picked.
- Country: a searchable list in a dialog over `GET /countries` (read once per editor, not kept:
  write preparation, the Principle VIII exception for writes).
- Relation: a search dialog over the existing `GET /vaults/{vault}/search` with `group=people` or
  `group=entity-type-{id}`; `SearchRepository` gains `findForField(vaultId, text, group)`; results are
  not kept (server search exception).
- Files: `ActivityResultContracts.PickVisualMedia(ImageOnly)` for an image,
  `ActivityResultContracts.OpenDocument(acceptedTypes or */*)` for a file. No permission.
  `PhotoSource.read` is generalised to `read(uri, limit)` returning type, name, size and bytes.

## R8. After a save

- **Decision**: `ContactRepository.saveSection` sends the save; on success it keeps the returned
  header (`keepHeader`, as 014) and the editor reports `CONTACT_EDITED` to the contact entry, whose
  existing `ContactViewModel.edited()` re-reads the header and every part, the pages included, from the
  instance and replaces the copy (FR-005). The section shows its stored values until the answer
  replaces them.
- **Alternatives**: read only the pages in the repository after the save (would duplicate `edited()`),
  or patch the copy locally from what was sent (re-implements the instance's formatting). Rejected.
- A 404 (contact deleted, section no longer in the template) sets the editor's "no longer exists"
  state; closing it reports `CONTACT_EDITED` so the contact screen reloads.

## R9. Multipart with nested keys

- **Decision**: when the changes hold a file, `ApiClient.postForm(path, parts)` sends a
  `multipart/form-data` `POST` with `_method=PUT`, flattening the JSON body into bracketed keys
  (`fields[118]`, `fields[120][0][values][7]`, `labels[118]`, booleans as `1`/`0`, null as an empty
  string), and each file as a part. Without a file, a JSON `PUT`. A pure `formParts(changes)` does the
  flattening and is tested.
- **Rationale**: PHP reads uploaded files only on `POST` (documented on the endpoint). Sending JSON when
  possible keeps nulls and types exact.
- **Empty string vs null in forms**: Laravel's `ConvertEmptyStringsToNull` turns `""` into null, so
  "emptied" survives the form encoding; a file sent empty (`fields[id]` as an empty string) removes it,
  as documented.

## R10. Offline and edit availability

- **Decision**: the pencil is active when the pages part is `Loaded` with `staleSince == null` (read
  from the instance during this visit); otherwise inactive, with the stale notice already on screen
  extended by "Editing needs a connection." The editor never queues anything. A save failing to reach
  the instance keeps the draft and shows the connection error.
- **Rationale**: Principle VIII (writes reach the instance first; the exception for writes is named in
  the spec's edge cases).

## R11. Instances without Story 0

- **Decision**: a field with `offer == null` on a type that needs it (select, radio, multiselect,
  labelled email/phone/address, relation, file, image, repeater, and the reminder of a date) is drawn
  read only in the editor, with one line "Edit this field on the web for now." (new string); the
  others stay editable. A section where nothing is editable shows no pencil.
- **Rationale**: FR-015; the app never guesses the offered items.
