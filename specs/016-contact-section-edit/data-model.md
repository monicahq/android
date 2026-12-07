# Data Model: Edit a Section of a Contact's Page

All types live in `app/src/main/java/com/monicahq/android/contact/`. Reading types are
`@Serializable` because the offline copy keeps the pages as JSON; new attributes have defaults, so a
copy kept before this feature still reads (no Room migration).

## Reading: what `FieldShown` gains (ContactPage.kt)

| Attribute | Type | From the pages answer | Why |
|---|---|---|---|
| `isRequired` | `Boolean = false` | `is_required` | marks the field, checked before sending |
| `input` | `FieldInput? = null` | `input` | the stored value in the save's shape (baseline) |
| `offer` | `FieldOffer? = null` | `offer` (Story 0) | what the field can take; null on an instance without Story 0 |
| `reminderInput` | `ReminderInput? = null` | `reminder_input` (Story 0) | the active reminder of a date |

`FieldRow` gains nothing: its fields are `FieldShown` and carry the same.

### FieldInput

| Attribute | Type | Notes |
|---|---|---|
| `value` | `JsonElement?` | string, number, boolean, array of ids, address object, record id; kept raw, read by kind |
| `labelId` | `Long?` | `label_id` |
| `labelWording` | `String?` | `label_wording` |
| `yearIsUnknown` | `Boolean = false` | |
| `monthIsUnknown` | `Boolean = false` | kept and sent back unchanged |

### FieldOffer

| Attribute | Type | For |
|---|---|---|
| `items` | `List<OfferedItem> = []` | select, radio, multiselect, and labels of email, phone, address |
| `takesNewChoices` | `Boolean = false` | multiselect |
| `min`, `max` | `Double?` | number |
| `acceptedTypes` | `List<String> = []` | file, image (empty: any, image: `image/*`) |
| `maxFileSize` | `Long?` | file, image (bytes) |
| `uploadsAvailable` | `Boolean = true` | file, image |
| `relation` | `RelationTarget?` | relation |
| `minRows`, `maxRows` | `Int?` | repeater |
| `takesReminder` | `Boolean = false` | date, recurring date at the top of a section |
| `yearMayBeUnknown` | `Boolean = false` | recurring date |

`OfferedItem(id: Long, label: String, isActive: Boolean, takesWording: Boolean)`.
`RelationTarget(kind: RecordKind /* Contact or Entity */, entityTypeId: String?, entityTypeName: String?)`.
`ReminderInput(cadence: String, interval: Int, time: String /* HH:mm */, timezone: String?, name: String?)`.

## Editing (SectionEdit.kt, pure and tested)

### SectionDraft

| Attribute | Type | Notes |
|---|---|---|
| `sectionId` | `String` | |
| `title` | `String` | |
| `items` | `List<DraftItem>` | in template order |

`DraftItem` is sealed: `Layout(field: FieldShown)` for heading, help, divider; `ReadOnly(field,
reason)` for hidden, unknown type, avatar, or missing offer (reason: `Hidden`, `NotHere`, `OnTheWeb`);
`Editable(field: FieldShown, value: FieldDraft)`.

### FieldDraft (sealed, one per input kind)

| Kind | Holds | Types |
|---|---|---|
| `Text(text)` | `String` | text, textarea, url, email, phone without labels |
| `Labelled(text, labelId, wording)` | | email, phone with labels |
| `Number(text)` | `String` as typed, parsed on send | number |
| `Duration(hours, minutes)` | `String`, `String` | duration |
| `YesNo(answer)` | `Boolean?` | boolean |
| `Choice(itemId)` | `Long?` | select, radio |
| `Choices(itemIds, newChoices)` | `List<Long>`, `List<String>` | multiselect |
| `Address(parts, countryCode, countryName, labelId, wording)` | `Map<String,String>` … | address |
| `Date(date, yearUnknown, reminder)` | `LocalDate?`, `Boolean`, `ReminderDraft?` | date, recurring date |
| `Relation(record)` | `LinkedRecord?` | relation |
| `File(kept, picked, removed)` | `FieldFile?`, `PickedFile?`, `Boolean` | file, image |
| `Rows(rows)` | `List<RowDraft>` (`id: String?`, `items: List<DraftItem>`) | repeater |

`ReminderDraft(on: Boolean, cadence: Cadence, interval: Int, time: LocalTime)`;
`PickedFile(uri: String, name: String, mediaType: String, size: Long)` (bytes read at send time).

Each kind has `baseline` (built from `FieldShown.input` and `reminderInput`) and is compared to it by
value: `FieldDraft.isChanged`.

### SectionChanges (what is sent)

| Attribute | Type | Body key |
|---|---|---|
| `fields` | `Map<String, JsonElement>` | `fields` (JsonNull empties) |
| `labels` | `Map<String, Long?>` | `labels` |
| `labelWordings` | `Map<String, String?>` | `label_wordings` |
| `yearIsUnknown` | `Map<String, Boolean>` | `year_is_unknown` |
| `newChoices` | `Map<String, List<String>>` | `new_choices` |
| `reminders` | `Map<String, ReminderInput?>` | `reminders` (null removes) |
| `files` | `Map<String, PickedFile>` | multipart parts under their bracketed key |

`isEmpty` → close without a request.

### Validation

`checkDraft(draft): Map<FieldPath, CheckMessage>`; `FieldPath(fieldId, row: Int?, childId: String?)`.
`CheckMessage` is sealed (`Required`, `NotANumber`, `OutOfRange(min, max)`, `DurationTooLong`,
`NotAnEmail`, `NotAWebAddress`, `FileTooLarge(max)`, `FileKindRefused`, `TooManyRows(max)`,
`TooFewRows(min)`, `Instance(text)`), turned into text by the screen from string resources.

## Screen state (SectionEditViewModel.kt)

```text
SectionEditUiState
├── loading: Boolean                 # reading the kept section
├── draft: SectionDraft?             # null when the section cannot be found
├── gone: Boolean                    # section or contact no longer exists
├── errors: Map<FieldPath, CheckMessage>
├── sectionError: String?            # the instance's message on `fields`, or connection error
├── focusFirstError: Int             # increments to move focus (consumed by the screen)
├── saving: Boolean
├── saved: Boolean                   # → report CONTACT_EDITED and close
├── askDiscard: Boolean
├── picker: Picker?                  # Country(fieldPath, query, countries), Record(fieldPath, query, results), none
```

### Transitions

```text
open → loading → (draft | gone)
edit events → draft updated, its field's error cleared, saved to SavedStateHandle
save → checkDraft ≠ ∅ → errors, focusFirstError++
     → changes empty → saved
     → saving → Success → saved
               → Invalid → errors from instance, sectionError, focusFirstError++
               → NotFound → gone
               → Failed (offline…) → sectionError = connection message, draft kept
close → changed? askDiscard : closed;  discard → closed
```
