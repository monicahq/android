---

description: "Task list for editing and deleting a contact"
---

# Tasks: Edit and Delete a Contact

**Input**: Design documents from `specs/014-contact-edit/`

**Prerequisites**: plan.md, spec.md, research.md, data-model.md, contracts/api.md, contracts/screen.md, quickstart.md

**Tests**: Required by the constitution (Principle III): every repository call, every view model state
and event, every pure function. Tests come before the code they cover in each phase. No UI tests.

**Organization**: by user story, in the spec's priority order: US1 name, US2 deletion (P1), US3 photo,
US4 partial (P2), US5 template (P3).

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies on incomplete tasks)
- **[Story]**: US1 to US5

---

## Phase 1: Setup

- [X] T001 [P] Add every English string of the screen, sections and dialogs to app/src/main/res/values/strings.xml, taking the web's wording from `../monica/lang/en.json` (contracts/screen.md lists them), plus the new ones: "Discard your changes?", "The photo must be a JPEG, PNG or WebP image.", "No app on this phone can take a photo.", the "other ways of writing the name are changed on the web" line, the "sensitive answers or reminders not listed" plural and "Take a photo"
- [X] T002 [P] Add the French of every string of T001 to app/src/main/res/values-fr/strings.xml, from `../monica/lang/fr_FR.json` where the web has it (StringResourcesParityTest must pass)

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: the screen exists, opens from Edit, reads the contact with its name parts, and can delete over HTTP.

- [X] T003 [P] Write failing tests for `ApiClient.delete` (204 → `Success(Unit)`, 404, 422, 401 renewal once) and `ApiClient.deleteFor` in app/src/test/java/com/monicahq/android/network/ApiClientTest.kt
- [X] T004 Add `delete(path)` and `deleteFor(path, parse)` to app/src/main/java/com/monicahq/android/network/ApiClient.kt (contracts/api.md, "ApiClient additions"); `send` accepts a null body for DELETE
- [X] T005 [P] Write failing tests in app/src/test/java/com/monicahq/android/contact/ContactRepositoryTest.kt that reading a contact maps the name parts, `structure_version_id` and `name_representations` (data-model.md `ContactHeader.name`, `ContactHeader.structureVersionId`, `ContactHeader.otherNameWays`), and that a copy written without them still decodes with `name == null`
- [X] T006 Add `ContactName` (data-model.md `ContactName`) and the three new `ContactHeader` fields with defaults to app/src/main/java/com/monicahq/android/contact/ContactPage.kt, and map them from `ContactAttributes` in `toHeader` in app/src/main/java/com/monicahq/android/contact/ContactRepository.kt
- [X] T007 [P] Extend the fake instance in app/src/test/java/com/monicahq/android/FakeMonica.kt: contact fixtures carry name parts, `structure_version_id`, `name_representations`, `is_me`, `is_archived`; routes for `PUT …/name`, `DELETE …/contacts/{c}`, `POST`/`DELETE …/avatar` (multipart), `PUT …/partial`, `GET /templates`, `GET /templates/{t}/versions`, `GET …/template-preview`, `PUT …/template`, each recording the request and overridable as the existing routes
- [X] T008 Create app/src/main/java/com/monicahq/android/contact/ContactEdit.kt with `ContactEditUiState` and its section types, `EditDialog`, `Refusal` (data-model.md, "ContactEditUiState"), section by section empty for now
- [X] T009 Write failing tests for opening the screen in app/src/test/java/com/monicahq/android/contact/ContactEditViewModelTest.kt: Loading → Ready from the instance; Ready from the copy with `staleSince` offline; NotFound; Failed with Try again; the copy shown first then replaced
- [X] T010 Create app/src/main/java/com/monicahq/android/contact/ContactEditViewModel.kt (factory as `ContactViewModel`, `SavedStateHandle`, injected dispatcher) loading the header with `ContactRepository.cachedPart`/`part(ContactPart.Contact)`, and `tryAgain()`
- [X] T011 Create app/src/main/java/com/monicahq/android/contact/ContactEditScreen.kt: `ContactEditRoute` + stateless `ContactEditScreen` (top bar with back and the "Edit contact" heading, description, stale notice, loading / not found / failed states, a scrolling column for the sections), previews light and dark (contracts/screen.md)
- [X] T012 Add `ContactEditDestination` and its `composable` in app/src/main/java/com/monicahq/android/SignedInApp.kt; wire `closed` → `popBackStack()` and `edited` → previous entry's `savedStateHandle["contact_edited"]` (research R8)
- [X] T013 Write failing tests in app/src/test/java/com/monicahq/android/contact/ContactViewModelTest.kt that `edited()` reloads the header and the pages and shows the new name
- [X] T014 Make the Edit button active with an `onEdit` action in app/src/main/java/com/monicahq/android/contact/ContactScreen.kt, add `edited()` to app/src/main/java/com/monicahq/android/contact/ContactViewModel.kt, and in `ContactRoute` collect `contact_edited` from the entry's `SavedStateHandle`, call `edited()` and clear it; wire `onEdit` to `ContactEditDestination` in app/src/main/java/com/monicahq/android/SignedInApp.kt

**Checkpoint**: Edit opens an empty edit screen that reads the contact online and offline; back returns.

---

## Phase 3: User Story 1 - Correct a contact's name (Priority: P1) 🎯 MVP

**Goal**: the seven name fields, saved by sending only what changed, with the instance's errors and the discard dialog.

**Independent Test**: quickstart rows 1 to 4.

### Tests for User Story 1

- [X] T015 [P] [US1] Write failing tests for `ContactName.changesFrom` (only changed keys, trimmed, emptied → null, nothing changed → empty) and for the typing caps of data-model.md `ContactName.prefix`, `ContactName.suffix` (50) and `ContactName.firstName`, `ContactName.middleName`, `ContactName.lastName`, `ContactName.nickname`, `ContactName.maidenName` (255) in app/src/test/java/com/monicahq/android/contact/ContactEditTest.kt
- [X] T016 [P] [US1] Write failing tests for `ContactRepository.updateName` in app/src/test/java/com/monicahq/android/contact/ContactRepositoryTest.kt: body holds only the given keys (nulls kept), success replaces the header in the copy and says `ContactChanges.changed`, 404 removes the copy, 422 returns the fields, offline fails
- [X] T017 [P] [US1] Write failing tests in app/src/test/java/com/monicahq/android/contact/ContactEditViewModelTest.kt: fields filled from the header; `edit`; save with no change closes without a request; save sends, shows saving, then `edited` and `closed`; 422 puts each message on its field and keeps the text; offline keeps the text and says so; double save sends once; back with changes opens Discard, Keep editing keeps, Discard closes; `needsConnection` when the header has no name parts; the other-ways line when `otherNameWays`

### Implementation for User Story 1

- [X] T018 [US1] Implement `ContactName.changesFrom` and the caps per data-model.md `ContactName` in app/src/main/java/com/monicahq/android/contact/ContactEdit.kt
- [X] T019 [US1] Implement `ContactRepository.updateName(vaultId, contactId, changes)` (contracts/api.md "Change a name") in app/src/main/java/com/monicahq/android/contact/ContactRepository.kt
- [X] T020 [US1] Implement the name section in app/src/main/java/com/monicahq/android/contact/ContactEditViewModel.kt: `edit(field, text)`, `save()`, `back()`, `discard()`, `keepEditing()`, error mapping by API key (research R3, R9)
- [X] T021 [US1] Draw the "Change the name" section and the Discard dialog in app/src/main/java/com/monicahq/android/contact/ContactEditScreen.kt: heading, seven labelled fields with Nickname help, errors tied to fields and announced, focus to the first field in error, Cancel and "Save the name" with progress, `BackHandler` to `back()`; previews of filled, saving, errors, offline

**Checkpoint**: a name can be corrected from the phone.

---

## Phase 4: User Story 2 - Delete a contact (Priority: P1)

**Goal**: the "Delete contact" section, its confirmation, and landing on People with the web's message.

**Independent Test**: quickstart rows 5 and 6.

### Tests for User Story 2

- [X] T022 [P] [US2] Write failing tests for `ContactRepository.delete` in app/src/test/java/com/monicahq/android/contact/ContactRepositoryTest.kt: 204 and 404 remove every part of the contact from the copy and say `changed`, 422 returns the instance's message, offline changes nothing
- [X] T023 [P] [US2] Write failing tests in app/src/test/java/com/monicahq/android/contact/ContactEditViewModelTest.kt: refusal for the Me contact (data-model.md `Refusal`), `askDelete` opens the dialog, Cancel closes it, confirm shows deleting then sets `deleted` to the name, 422 shows the instance's words, offline says so, double confirm sends once
- [X] T024 [P] [US2] Write failing tests in app/src/test/java/com/monicahq/android/contact/PeopleViewModelTest.kt: a `deletedName` shows ":name is deleted." once, not again after the message is shown or the screen is recreated

### Implementation for User Story 2

- [X] T025 [US2] Implement `ContactRepository.delete(vaultId, contactId)` (contracts/api.md "Delete", research R5) in app/src/main/java/com/monicahq/android/contact/ContactRepository.kt
- [X] T026 [US2] Implement the deletion section in app/src/main/java/com/monicahq/android/contact/ContactEditViewModel.kt: `askDelete()`, `confirmDelete()`, `dismissDialog()`
- [X] T027 [US2] Draw the "Delete contact" section and the Delete dialog in app/src/main/java/com/monicahq/android/contact/ContactEditScreen.kt (button in the error colour with the word "Delete", inactive and read with its reason for the Me contact); previews
- [X] T028 [US2] Add `deletedName: String? = null` to `PeopleDestination`, navigate on `deleted` with `showVault(vaultId)` then `PeopleDestination(vaultId, deletedName)` in app/src/main/java/com/monicahq/android/SignedInApp.kt, and show the message once from app/src/main/java/com/monicahq/android/contact/PeopleViewModel.kt and app/src/main/java/com/monicahq/android/contact/PeopleScreen.kt

**Checkpoint**: P1 done: mergeable on its own.

---

## Phase 5: User Story 3 - Give a contact a photo, or take it off (Priority: P2)

**Goal**: choose or take a photo, check it, send it, remove it, and see the new face everywhere.

**Independent Test**: quickstart rows 7 to 10.

### Tests for User Story 3

- [X] T029 [P] [US3] Write failing tests for `ApiClient.postFile` (multipart field, type and name; retried once after 401) in app/src/test/java/com/monicahq/android/network/ApiClientTest.kt
- [X] T030 [P] [US3] Write failing tests for `checkPhoto` (data-model.md `PickedPhoto.mediaType`, `PickedPhoto.bytes`: JPEG/PNG/WebP accepted, other types refused, null bytes = over 5 MB) in app/src/test/java/com/monicahq/android/contact/ContactEditTest.kt
- [X] T031 [P] [US3] Write failing tests for `ContactRepository.putPhoto` and `removePhoto` in app/src/test/java/com/monicahq/android/contact/ContactRepositoryTest.kt: success replaces the header and forgets the cached face; 422 returns the instance's words; 404 while the contact still reads → uploads off; 404 otherwise → not found
- [X] T032 [P] [US3] Write a failing test for `AvatarRepository.forget(url)` in app/src/test/java/com/monicahq/android/contact/AvatarRepositoryTest.kt
- [X] T033 [P] [US3] Write failing tests in app/src/test/java/com/monicahq/android/contact/ContactEditViewModelTest.kt with a fake `PhotoSource`: picked photo uploads and sets `edited`; too big and wrong type refused without a request; no camera app message; uploads off message; remove asks then removes; offline keeps the face and says so; the camera file is deleted after the upload and when the view model is cleared

### Implementation for User Story 3

- [X] T034 [US3] Add `postFile(...)` with OkHttp `MultipartBody` to app/src/main/java/com/monicahq/android/network/ApiClient.kt (contracts/api.md)
- [X] T035 [US3] Add `forget(url)` to app/src/main/java/com/monicahq/android/contact/AvatarRepository.kt
- [X] T036 [US3] Create app/src/main/java/com/monicahq/android/contact/PhotoSource.kt: `PickedPhoto`, `checkPhoto`, the `PhotoSource` interface (`read(uri)`, `cameraUri()`, `deleteCamera()`) and its `ContentResolver` implementation reading at most 5 MB + 1 byte (research R4); register the camera file under the existing `opened-files/` path in app/src/main/res/xml/file_paths.xml and wire it in app/src/main/java/com/monicahq/android/MonicaApplication.kt
- [X] T037 [US3] Implement `putPhoto` and `removePhoto` (contracts/api.md "Put a picture", "Remove a picture") in app/src/main/java/com/monicahq/android/contact/ContactRepository.kt
- [X] T038 [US3] Implement the photo section in app/src/main/java/com/monicahq/android/contact/ContactEditViewModel.kt: `photoPicked(uri)`, `photoTaken(ok)`, `noCameraApp()`, `askRemovePhoto()`, `confirmRemovePhoto()`
- [X] T039 [US3] Draw the Photo section and the Remove dialog in app/src/main/java/com/monicahq/android/contact/ContactEditScreen.kt with `rememberLauncherForActivityResult(PickVisualMedia(ImageOnly))` and `TakePicture` (catching `ActivityNotFoundException`), face 72 dp, progress announced, messages; previews

**Checkpoint**: photos work.

---

## Phase 6: User Story 4 - Make a contact partial (Priority: P2)

**Goal**: the web's partial section with its confirmation and refusals.

**Independent Test**: quickstart rows 11 and 12.

### Tests for User Story 4

- [X] T040 [P] [US4] Write failing tests for `ContactRepository.setPartial` in app/src/test/java/com/monicahq/android/contact/ContactRepositoryTest.kt (body `{"partial":true}`, header replaced, `changed`, 422 message)
- [X] T041 [P] [US4] Write failing tests in app/src/test/java/com/monicahq/android/contact/ContactEditViewModelTest.kt: hidden for a partial contact; refusals for Me and archived (data-model.md `Refusal`); the dialog's "no relationship" line only when the relationships part is empty; confirm makes the contact partial, hides the section, sets `edited`; 422 and offline messages

### Implementation for User Story 4

- [X] T042 [US4] Implement `setPartial(vaultId, contactId)` (contracts/api.md "Make partial") in app/src/main/java/com/monicahq/android/contact/ContactRepository.kt
- [X] T043 [US4] Implement the partial section in app/src/main/java/com/monicahq/android/contact/ContactEditViewModel.kt, reading the relationships part for the dialog line (research R7)
- [X] T044 [US4] Draw the partial section and its dialog in app/src/main/java/com/monicahq/android/contact/ContactEditScreen.kt (title, lead, three lines with decorative icons, button inactive with its reason); previews

**Checkpoint**: P2 done.

---

## Phase 7: User Story 5 - Move a contact to another template (Priority: P3)

**Goal**: list the template choices, preview a change, apply it.

**Independent Test**: quickstart rows 13 and 14.

### Tests for User Story 5

- [X] T045 [P] [US5] Write failing tests in app/src/test/java/com/monicahq/android/contact/TemplateRepositoryTest.kt: every page of templates read, only active contact templates with a published version kept, in `position` order; published versions only, newest first; one failure fails the whole list
- [X] T046 [P] [US5] Write failing tests for `templateChoices` and `previewGroups` in app/src/test/java/com/monicahq/android/contact/ContactEditTest.kt: hidden when only the current version exists; current ticked from `ContactHeader.structureVersionId` (data-model.md); "Latest" and month hints only when several (data-model.md `TemplateVersionChoice.isLatest`, `TemplateVersionChoice.publishedAt`); deleted template wording when `templateName` is null; empty groups left out; hidden count line
- [X] T047 [P] [US5] Write failing tests for `ContactRepository.previewTemplate` and `changeTemplate` in app/src/test/java/com/monicahq/android/contact/ContactRepositoryTest.kt (query and body with and without a version; 422 message on `template`)
- [X] T048 [P] [US5] Write failing tests in app/src/test/java/com/monicahq/android/contact/ContactEditViewModelTest.kt: section Loading → Ready or Hidden or Failed with Try again; choosing shows the preview; a refused preview keeps "Change template" inactive; Cancel clears it; Change template applies, reloads the section, sets `edited`; Read more toggles; offline message

### Implementation for User Story 5

- [X] T049 [US5] Create app/src/main/java/com/monicahq/android/contact/TemplateRepository.kt (contracts/api.md "List templates", "List versions"; research R6) and wire it in app/src/main/java/com/monicahq/android/MonicaApplication.kt
- [X] T050 [US5] Implement `templateChoices` and `previewGroups` (data-model.md `TemplateChoice`, `TemplatePreview`) in app/src/main/java/com/monicahq/android/contact/ContactEdit.kt
- [X] T051 [US5] Implement `previewTemplate` and `changeTemplate` in app/src/main/java/com/monicahq/android/contact/ContactRepository.kt
- [X] T052 [US5] Implement the template section in app/src/main/java/com/monicahq/android/contact/ContactEditViewModel.kt: load with the screen, `chooseTemplate(template, version)`, `cancelTemplate()`, `changeTemplate()`, `toggleConsequences()`
- [X] T053 [US5] Draw the Template section in app/src/main/java/com/monicahq/android/contact/ContactEditScreen.kt: label and current name, the choice list with radio semantics (current checked, version hints), Read more / Show less with the five consequences, the preview card ("No data will be lost.", groups, hidden count) with Change template and Cancel; previews

**Checkpoint**: the whole web edit page is on the phone.

---

## Phase 8: Polish & Cross-Cutting Concerns

- [X] T054 Run `./gradlew spotlessApply lintDebug testDebugUnitTest koverVerifyDebug assembleDebug` and fix what it reports
- [X] T055 Run the `accessibility-reviewer` agent on the change and fix its findings
- [X] T056 Walk through specs/014-contact-edit/quickstart.md on an emulator: the 14 rows, TalkBack, largest font, dark theme, keyboard, Accessibility Scanner
- [X] T057 [P] Add the feature to docs/FEATURES.md with the `feature-documentator` skill

---

## Dependencies & Execution Order

- Setup (T001–T002) and the foundation (T003–T014) block every story.
- US1 → US2 share `ContactEditViewModel.kt` and `ContactEditScreen.kt`, so their implementation runs in
  sequence; their tests can be written in parallel.
- US3, US4, US5 each depend only on the foundation, but touch the same two files; do them in priority
  order: US3, US4, then US5.
- Polish after the stories delivered.

## Parallel Opportunities

- T001 ‖ T002 ‖ T003 ‖ T005 ‖ T007 (different files).
- Within a story, every test task marked [P] runs together (different test files or independent cases).
- T029–T033 (US3 tests) ‖ T040–T041 (US4 tests) ‖ T045–T048 (US5 tests) once the foundation is done.

```text
# Example: US3 tests together
T029 ApiClientTest ‖ T030 ContactEditTest ‖ T031 ContactRepositoryTest ‖ T032 AvatarRepositoryTest ‖ T033 ContactEditViewModelTest
```

## Implementation Strategy

1. **MVP**: Setup, foundation, US1: names can be corrected.
2. **P1 increment**: US2, deletion: a first pull request can stop here.
3. **P2**: US3 photo, US4 partial.
4. **P3**: US5 template.
5. Polish, then the pull request (or one per increment if preferred).
