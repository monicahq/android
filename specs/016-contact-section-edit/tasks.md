---

description: "Task list for editing a section of a contact's page"
---

# Tasks: Edit a Section of a Contact's Page

**Input**: Design documents from `specs/016-contact-section-edit/`

**Prerequisites**: plan.md, spec.md, research.md, data-model.md, contracts/monica-api.md, contracts/screen.md, quickstart.md

**Tests**: Required by the constitution (Principle III): every repository call, every view model state
and event, every pure function. Tests come before the code they cover in each phase. No UI tests
(Principle IV). Story 0 is covered by Monica's own feature tests.

**Organization**: by user story, in the spec's order: US0 the Monica API (prerequisite), US1 text,
numbers and choices, US2 reaching the contact and dates (P1), US3 repeating rows (P2), US4 relations,
files and photos (P3).

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies on incomplete tasks)
- **[Story]**: US0 to US4

---

## Phase 1: Setup

- [X] T001 [P] Add the English strings of contracts/screen.md ("Strings") to app/src/main/res/values/strings.xml, taking the web's wording from `../monica/lang/en.json` ("Edit", "Save this section", "Cancel", "I do not know the year", "Add a row", "Uploads are unavailable on this account for now."…), plus the app's own: "Edit %s", "Discard changes?", "Keep editing", "Editing needs a connection.", "Edit this field on the web for now.", "This section no longer exists.", "Row %1$d of %2$s", "Remove row %d", and the check messages of data-model.md `CheckMessage`
- [X] T002 [P] Add the French of every string of T001 to app/src/main/res/values-fr/strings.xml, from `../monica/lang/fr_FR.json` where the web has it (StringResourcesParityTest must pass)
- [X] T003 [P] Add the pencil vector app/src/main/res/drawable/ic_edit.xml (Material "edit" outline, 24 dp, `?attr/colorControlNormal` tint as the other icons)

---

## Phase 2: User Story 0 - The Monica API says what each field offers (Priority: P1, prerequisite)

**Goal**: the pages answer gives each field its `offer` and a date its `reminder_input`
(contracts/monica-api.md §1). Done in `../monica` on its own dated branch and pull request, following
Monica's CLAUDE.md, Spec Kit and definition of done.

**Independent Test**: spec Story 0, Independent Test; `php artisan test --filter=ContactPages`.

- [X] T004 [US0] In `../monica`, create a dated branch from an up-to-date `main` and a short Monica spec for "contact pages say what each field offers", pointing at specs/016-contact-section-edit/contracts/monica-api.md
- [X] T005 [P] [US0] Write failing feature tests in `../monica/tests/Feature/Api/` for the pages answer: `offer.items` of a select, radio and multiselect in list order, an inactive item only when held (`is_active: false`); `takes_new_choices`; label items of email/phone/address with `takes_wording` on the open item; number `min`/`max`; file and image `accepted_mime_types`, `max_file_size`, `uploads_available` (flag off); `relation` to contact, to an entity type, to any entity; repeater `rows_min`/`rows_max` and child offers; `takes_reminder` only at the top level; `year_may_be_unknown` on a recurring date; `reminder_input` present with an active reminder and null without; a hidden sensitive field with neither; a divider/heading/help with `offer: null`
- [X] T006 [US0] Add `offer` and `reminder_input` per field in `../monica/app/Http/Resources/ContactPagesResource.php` (and the rows' child fields), eager-loading value list items and the reminder to avoid one query per field
- [X] T007 [P] [US0] Write a failing test that the MCP tool reading contact pages answers as the endpoint and names the new data, then update its description in `../monica/app/Mcp/`
- [X] T008 [P] [US0] Document every new attribute in `$contactPagesAttributes` and one sentence in the body of "Get the pages of a contact" in `../monica/resources/docs/api/06-contacts.php`
- [X] T009 [US0] Run Monica's definition of done and open its pull request (Conventional Commits, no mention of an assistant)

**Checkpoint**: an instance on this branch sends offers; the app stories can be checked by hand against it.

---

## Phase 3: Foundational (Blocking Prerequisites)

**Purpose**: the app reads the new attributes, the pencil opens an editor that loads the section, closes with discard, and saves nothing when nothing changed.

- [X] T010 [P] Write failing tests in app/src/test/java/com/monicahq/android/contact/ContactRepositoryTest.kt that reading the pages maps data-model.md `FieldShown.isRequired`, `FieldShown.input` (`FieldInput.value`, `FieldInput.labelId`, `FieldInput.labelWording`, `FieldInput.yearIsUnknown`, `FieldInput.monthIsUnknown`), `FieldShown.offer` (every attribute of data-model.md `FieldOffer`, `OfferedItem`, `RelationTarget`) and `FieldShown.reminderInput` (data-model.md `ReminderInput`), inside rows too; that an answer without them gives the defaults; and that a copy kept before this feature still decodes
- [X] T011 Add `FieldInput`, `FieldOffer`, `OfferedItem`, `RelationTarget`, `ReminderInput` and the four `FieldShown` attributes with defaults to app/src/main/java/com/monicahq/android/contact/ContactPage.kt (data-model.md "Reading"), and parse them from `FieldObject` in app/src/main/java/com/monicahq/android/contact/ContactRepository.kt
- [X] T012 [P] Extend app/src/test/java/com/monicahq/android/FakeMonica.kt: page fixtures with `is_required`, `input`, `offer`, `reminder_input` for every type of the quickstart contact; a `PUT …/sections/{section}` route recording the JSON body and a `POST` route recording multipart parts (with `_method`), answering 200 with the contact, overridable with 404/422/500; `GET /countries`; search with `group`
- [X] T013 [P] Write failing tests in app/src/test/java/com/monicahq/android/contact/SectionEditTest.kt for `sectionIsEditable` (heading/help/divider only → false; a hidden-only section → false; avatar only → false) and `sectionDraft(section)`: items in template order, `DraftItem.Layout` for heading/help/divider, `DraftItem.ReadOnly` with reason `Hidden`, `NotHere` (avatar, unknown type), `OnTheWeb` (offer missing where needed, research R11); and that `SectionDraft.changes()` is empty for an untouched draft
- [X] T014 Create app/src/main/java/com/monicahq/android/contact/SectionEdit.kt with data-model.md `SectionDraft`, `DraftItem`, the `FieldDraft` sealed type (kinds filled by later stories; `Text` now), `SectionChanges`, `FieldPath`, `CheckMessage`, `sectionIsEditable`, `sectionDraft`, and `SectionEditUiState` (data-model.md "Screen state")
- [X] T015 [P] Write failing tests in app/src/test/java/com/monicahq/android/contact/SectionEditViewModelTest.kt: opening reads the kept pages → ready draft; a section absent from the copy → `gone`; close without changes → closed; close with changes → `askDiscard`, keep editing, discard; save with no change → `saved` with no request; typed values restored from a `SavedStateHandle` holding a draft (research R4)
- [X] T016 Create app/src/main/java/com/monicahq/android/contact/SectionEditViewModel.kt (factory as `ContactEditViewModel`, `SavedStateHandle`, injected dispatcher): load from `ContactRepository.cachedPart(ContactPart.Pages)`, `close()`, `keepEditing()`, `discard()`, `save()` (empty changes path only), draft persisted to the handle after each change
- [X] T017 Create app/src/main/java/com/monicahq/android/contact/SectionEditScreen.kt: `SectionEditRoute` + stateless `SectionEditScreen` (Scaffold, top bar with Close, "Edit %s" heading, Save with progress; `LazyColumn` with `imePadding`; section error notice; Layout and ReadOnly items drawn; discard and "no longer exists" dialogs) and previews light and dark (contracts/screen.md "Editor")
- [X] T018 Add `ContactSectionEditDestination` as a `dialog<>` with full-width `DialogProperties` in app/src/main/java/com/monicahq/android/SignedInApp.kt; `saved` or a closed `gone` editor sets the previous entry's `CONTACT_EDITED`, then `popBackStack()` (research R3, R8)
- [X] T019 [P] Write failing tests in app/src/test/java/com/monicahq/android/contact/ContactViewModelTest.kt that section editing is available only when the pages part is loaded from the instance (`staleSince == null`), and unavailable on a copy (research R10)
- [X] T020 Add the pencil `IconButton` (48 dp, "Edit %s") to each editable section's `BlockHeader` in app/src/main/java/com/monicahq/android/contact/ContactPageScreen.kt, `onEditSection` in `ContactActions` and the "Editing needs a connection." line in the stale notice in app/src/main/java/com/monicahq/android/contact/ContactScreen.kt, wired to the destination in app/src/main/java/com/monicahq/android/SignedInApp.kt

**Checkpoint**: the pencil opens the editor, which shows the section's layout fields and closes; nothing is written.

---

## Phase 4: User Story 1 - Edit a section's text, numbers and choices (Priority: P1) 🎯 MVP

**Goal**: text, textarea, number, duration, yes/no, select, radio and multiselect (with new choices) edited and saved in one call, checked before sending, refusals on their fields.

**Independent Test**: spec US1, Independent Test; quickstart by-hand rows 1 to 5.

### Tests for User Story 1

- [X] T021 [P] [US1] Write failing tests in app/src/test/java/com/monicahq/android/contact/SectionEditTest.kt for the baseline and `changes()` of data-model.md `FieldDraft` kinds `Text`, `Number`, `Duration`, `YesNo`, `Choice`, `Choices`: untouched → absent; changed → sent in the save's shape; emptied → `JsonNull`; duration hours/minutes → minutes; yes/no unpicked → null; new choice wordings → `SectionChanges.newChoices` and the field sent with its ids
- [X] T022 [P] [US1] Write failing tests in app/src/test/java/com/monicahq/android/contact/SectionEditTest.kt for `checkDraft` (data-model.md `CheckMessage`): required and empty; not a number; outside `FieldOffer.min`/`FieldOffer.max`; duration 0 or too long; and for `errorsByField` mapping 422 keys `fields`, `fields.{id}`, `new_choices.{id}.{n}` (research R6)
- [X] T023 [P] [US1] Write failing tests in app/src/test/java/com/monicahq/android/contact/ContactRepositoryTest.kt for `saveSection` with a JSON body: the request body equals `SectionChanges` (contracts/monica-api.md §2); 200 keeps the header; 404 → `NotFound`; 422 → `Invalid` with fields; offline → `Failed`
- [X] T024 [P] [US1] Write failing tests in app/src/test/java/com/monicahq/android/contact/SectionEditViewModelTest.kt: each US1 event updates the draft and clears that field's error; save with check errors → errors, `focusFirstError` incremented, no request; save → `saving` then `saved`; 422 → errors on fields and `sectionError`, draft kept; 404 → `gone`; offline → connection `sectionError`, draft kept; Save ignored while saving; switched-off held item can be unpicked, not re-picked

### Implementation for User Story 1

- [X] T025 [US1] Implement the `Text`, `Number`, `Duration`, `YesNo`, `Choice`, `Choices` kinds of data-model.md `FieldDraft` (baselines from `FieldShown.input`, `changes()`), `checkDraft` and `errorsByField` in app/src/main/java/com/monicahq/android/contact/SectionEdit.kt
- [X] T026 [US1] Implement `saveSection(vaultId, contactId, sectionId, changes)` (JSON `PUT`, `keepHeader`) in app/src/main/java/com/monicahq/android/contact/ContactRepository.kt
- [X] T027 [US1] Implement the US1 events (`onText`, `onYesNo`, `onPick`, `onToggle`, `onNewChoice`, `onAddNewChoice`, `onRemoveNewChoice`) and the full `save()` flow in app/src/main/java/com/monicahq/android/contact/SectionEditViewModel.kt
- [X] T028 [US1] Draw the US1 inputs in app/src/main/java/com/monicahq/android/contact/SectionEditScreen.kt (spec "Inputs by type"; research R7): `OutlinedTextField` single and multi-line, number keyboard with bounds in supporting text, hours and minutes, Yes/No `SingleChoiceSegmentedButtonRow` (tap again unpicks), `ExposedDropdownMenuBox`, radio rows in a `selectableGroup`, `FilterChip`s in a `FlowRow` with "Add a choice"; label with " (required)", error in supporting text, `FocusRequester` per field path; previews per input in light and dark

**Checkpoint**: MVP – sections of text and choices can be edited from the phone; a pull request can stop here.

---

## Phase 5: User Story 2 - Edit how to reach the contact and dates (Priority: P1)

**Goal**: email, phone, url with keyboards and labels; address parts with a searchable country; date and recurring date with the system picker, unknown year and reminder.

**Independent Test**: spec US2, Independent Test; quickstart row 6.

### Tests for User Story 2

- [X] T029 [P] [US2] Write failing tests in app/src/test/java/com/monicahq/android/contact/SectionEditTest.kt for the `Labelled`, `Address` and `Date` kinds of data-model.md `FieldDraft`: label change → `SectionChanges.labels`; open label wording (data-model.md `OfferedItem.takesWording`) → `SectionChanges.labelWordings`; address parts and country code or name → one address object; date → `YYYY-MM-DD`; unknown year (only when data-model.md `FieldOffer.yearMayBeUnknown`) → `SectionChanges.yearIsUnknown`; reminder on/changed → `SectionChanges.reminders` object, off → null, untouched → absent (only when data-model.md `FieldOffer.takesReminder`); checks for email and url shape; 422 keys `labels.{id}`, `label_wordings.{id}`, `fields.{id}.{part}`, `reminders.{id}.*`
- [X] T030 [P] [US2] Write failing tests in app/src/test/java/com/monicahq/android/contact/ContactRepositoryTest.kt for `countries()` (`GET /countries`, nothing kept)
- [X] T031 [P] [US2] Write failing tests in app/src/test/java/com/monicahq/android/contact/SectionEditViewModelTest.kt: label and wording events; address part events; country picker opens, loads once, filters by name, picks; date picked and cleared; unknown year; reminder switch, cadence, interval, time

### Implementation for User Story 2

- [X] T032 [US2] Implement the `Labelled`, `Address`, `Date` kinds (with `ReminderDraft`) and their checks and error keys in app/src/main/java/com/monicahq/android/contact/SectionEdit.kt
- [X] T033 [US2] Implement `countries()` in app/src/main/java/com/monicahq/android/contact/ContactRepository.kt
- [X] T034 [US2] Implement the US2 events and the country `Picker` in app/src/main/java/com/monicahq/android/contact/SectionEditViewModel.kt
- [X] T035 [US2] Draw the US2 inputs in app/src/main/java/com/monicahq/android/contact/SectionEditScreen.kt: email/phone/url keyboards, label menu and wording field, address part fields and country search dialog, read-only date field opening `DatePickerDialog` (reuse `pickerMillis`/`localDateFromPicker`), clear button, "I do not know the year", "Remind me" switch with cadence, interval and `TimePicker` dialog; previews

**Checkpoint**: P1 complete.

---

## Phase 6: User Story 3 - Edit repeating rows (Priority: P2)

**Goal**: a repeater's rows edited, added, removed within its bounds, sent whole and in order with their ids.

**Independent Test**: spec US3, Independent Test; quickstart row 7.

### Tests for User Story 3

- [X] T036 [P] [US3] Write failing tests in app/src/test/java/com/monicahq/android/contact/SectionEditTest.kt for the `Rows` kind (data-model.md `FieldDraft`, `RowDraft`): rows from the baseline with their ids; any child change, add, remove → the whole field sent as `[{id?, values, labels, label_wordings}]` in order; untouched → absent; `checkDraft` with data-model.md `FieldOffer.minRows`/`FieldOffer.maxRows`; child checks with a `FieldPath` holding row and child; 422 keys `fields.{id}.{n}.values.{child}`
- [X] T037 [P] [US3] Write failing tests in app/src/test/java/com/monicahq/android/contact/SectionEditViewModelTest.kt: add row (refused at the maximum), remove row, child events inside a row, errors on a row's child focused

### Implementation for User Story 3

- [X] T038 [US3] Implement the `Rows` kind, its changes, checks and error paths in app/src/main/java/com/monicahq/android/contact/SectionEdit.kt
- [X] T039 [US3] Implement `addRow`, `removeRow` and row-scoped events in app/src/main/java/com/monicahq/android/contact/SectionEditViewModel.kt
- [X] T040 [US3] Draw rows in app/src/main/java/com/monicahq/android/contact/SectionEditScreen.kt: one card per row ("Row %1$d of %2$s"), its child inputs, "Remove row %d" with a polite announcement, "Add a row" inactive with its reason at the maximum; previews

**Checkpoint**: repeating rows edit like the web.

---

## Phase 7: User Story 4 - Link a person or a record, attach a file or a photo (Priority: P3)

**Goal**: relation set by a vault search, file and image replaced or removed, sent as multipart.

**Independent Test**: spec US4, Independent Test; quickstart row 8.

### Tests for User Story 4

- [X] T041 [P] [US4] Write failing tests in app/src/test/java/com/monicahq/android/network/ApiClientTest.kt for `postForm` (multipart text parts and file parts, `_method=PUT`, retried once after a renewal)
- [X] T042 [P] [US4] Write failing tests in app/src/test/java/com/monicahq/android/contact/SectionEditTest.kt for the `Relation` and `File` kinds (data-model.md `FieldDraft`, `PickedFile`) and `formParts(changes)`: relation picked → record id, cleared → null; file picked → `SectionChanges.files`, removed → empty string part, kept → absent; bracketed keys for nested rows, booleans `1`/`0`, null as empty (research R9); checks with data-model.md `FieldOffer.maxFileSize`, `FieldOffer.acceptedTypes`, `FieldOffer.uploadsAvailable`
- [X] T043 [P] [US4] Write failing tests in app/src/test/java/com/monicahq/android/search/SearchRepositoryTest.kt for `findForField(vaultId, text, group)` (`group=people`, `group=entity-type-{id}`, no group keeping `entity-type-*` groups; nothing kept)
- [X] T044 [P] [US4] Write failing tests in app/src/test/java/com/monicahq/android/contact/ContactRepositoryTest.kt that `saveSection` with files sends a multipart `POST` with `_method=PUT` and the expected parts
- [X] T045 [P] [US4] Write failing tests in app/src/test/java/com/monicahq/android/contact/SectionEditViewModelTest.kt: record search opens, searches, picks, clears; file and image picked through a fake `PhotoSource` (type, name, size; refused before sending when too large or of a kind not accepted); remove; uploads unavailable → no Replace; picked URIs restored after process death, an unreadable one asks to pick again

### Implementation for User Story 4

- [X] T046 [US4] Add `postForm(path, parts)` to app/src/main/java/com/monicahq/android/network/ApiClient.kt
- [X] T047 [US4] Generalise `PhotoSource.read(uri, limit)` to any kind and give the display name in app/src/main/java/com/monicahq/android/contact/PhotoSource.kt, keeping the photo flow of 014 working (its tests stay green)
- [X] T048 [US4] Implement the `Relation` and `File` kinds, their checks and `formParts` in app/src/main/java/com/monicahq/android/contact/SectionEdit.kt
- [X] T049 [US4] Make `saveSection` send `postForm` when `SectionChanges.files` is not empty in app/src/main/java/com/monicahq/android/contact/ContactRepository.kt
- [X] T050 [US4] Add `findForField` to app/src/main/java/com/monicahq/android/search/SearchRepository.kt and pass `SearchRepository` and `PhotoSource` to the view model factory (app/src/main/java/com/monicahq/android/MonicaApplication.kt if wiring is needed)
- [X] T051 [US4] Implement the record `Picker`, `pickFile`, `removeFile` in app/src/main/java/com/monicahq/android/contact/SectionEditViewModel.kt
- [X] T052 [US4] Draw the relation row (Change, Clear) and the search dialog, the file row and image thumbnail with Replace (`OpenDocument` with accepted types, `PickVisualMedia(ImageOnly)`) and Remove, and the uploads-unavailable line in app/src/main/java/com/monicahq/android/contact/SectionEditScreen.kt; previews

**Checkpoint**: every type that takes a value in a section is editable.

---

## Phase 8: Polish & Cross-Cutting Concerns

- [X] T053 Run `./gradlew spotlessApply lintDebug testDebugUnitTest koverVerifyDebug assembleDebug` and fix what it reports
- [X] T054 Run the `accessibility-reviewer` agent on the change and fix its findings
- [ ] T055 Walk through specs/016-contact-section-edit/quickstart.md on an emulator against the Story 0 instance: every row, TalkBack, largest font, dark theme, French, Accessibility Scanner
- [X] T056 [P] Add the feature to docs/FEATURES.md with the `feature-documentator` skill

---

## Dependencies & Execution Order

- Setup (T001–T003) has no dependency.
- US0 (T004–T009) is in another repository: it can run in parallel with the app's foundation, but the
  by-hand checks of US1–US4 need it; app unit tests do not (FakeMonica sends offers).
- Foundation (T010–T020) blocks every app story.
- US1 → US2 → US3 → US4 share `SectionEdit.kt`, `SectionEditViewModel.kt` and `SectionEditScreen.kt`:
  their implementation runs in priority order; within a story the test tasks marked [P] run together.
- US3 needs the kinds of US1 and US2 for its child fields; US4 depends only on the foundation and US1's
  `saveSection`.
- Polish after the stories delivered.

## Parallel Opportunities

- T001 ‖ T002 ‖ T003 ‖ T004–T009 (Monica) ‖ T010 ‖ T012 ‖ T013 ‖ T015 ‖ T019.
- Tests of a story together, e.g. US1: T021 ‖ T022 ‖ T023 ‖ T024 (different cases or files).
- US4: T041 ApiClientTest ‖ T042 SectionEditTest ‖ T043 SearchRepositoryTest ‖ T044 ContactRepositoryTest ‖ T045 SectionEditViewModelTest.

```text
# Example: US1 tests together
T021 SectionEditTest (drafts) ‖ T022 SectionEditTest (checks) ‖ T023 ContactRepositoryTest ‖ T024 SectionEditViewModelTest
```

## Implementation Strategy

1. **Monica first**: US0 pull request opened and merged before the app's pull request (FR-015 keeps the
   app safe on older instances anyway).
2. **MVP**: Setup, foundation, US1: text and choice sections editable.
3. **P1 increment**: US2: phones, emails, addresses, dates and reminders.
4. **P2**: US3 rows. **P3**: US4 relations and files.
5. Polish, then the pull request (or one per increment).
