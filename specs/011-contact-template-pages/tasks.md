---
description: "Tasks for drawing every template field by type, with the Monica API, MCP and docs changes"
---

# Tasks: Contact Template Pages, Every Field Drawn by Type

**Input**: Design documents from `specs/011-contact-template-pages/`

**Prerequisites**: plan.md, spec.md, research.md, data-model.md, contracts/monica-api.md,
contracts/android.md, quickstart.md

**Tests**: Required by both constitutions. Android follows principles III and IV: JVM unit tests
against `FakeMonica`, `FakeOfflineCopy` and `TestGraph`, written before or with the code, and no UI
tests (only the erasure of `RoomOfflineCopy` runs on a device, as it does today). Monica uses PHPUnit feature tests per its `.claude/rules/testing.md`.

**Organization**: US0 is the Monica side (P1, prerequisite). US1 and US2 are P1, US3 and US4 are
P2, US5 is P3. The Android work can be built against `FakeMonica` while US0 is under review, but it
ships after the Monica pull request is merged.

`A` = `app/src/main/java/com/monicahq/android`, `T` = `app/src/test/java/com/monicahq/android`,
`D` = `app/src/androidTest/java/com/monicahq/android`, `R` = `app/src/main/res`, `W` = the Monica repository at `../monica`.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: can run in parallel (different files, no dependency on an unfinished task)
- **[Story]**: the user story the task belongs to (US0–US5)

---

## Phase 1: Setup

**Purpose**: Monica's branch, and the app's strings in both languages.

- [X] T001 In `W`, update `main` and create the branch `2026-12-04-contact-pages-field-details` (Monica's commit and branch rules; never commit to `main`). Read `W/.claude/CLAUDE.md`, `W/.claude/rules/mcp.md`, `W/.claude/rules/testing.md`, `W/.claude/rules/code-style.md` and the `api-writer` and `api-docs-writer` skills in `W/.claude/skills/` before writing code.
- [X] T002 [P] Add the strings of research R10 to `R/values/strings.xml` and `R/values-fr/strings.xml`, prefixed `contact_field_`. Take "Yes"/"Oui" and "No"/"Non" from `W/lang/en.json` and `W/lang/fr_FR.json`. Add new strings in both languages: "Reminder set", "Open photo: %1$s", "Close photo", "Call %1$s", "Write to %1$s", "Open %1$s", "Get directions to %1$s", "Open the file %1$s", "Contact" (relation line), "%1$s · %2$s" (file line), "No app on this phone can open this", "This file cannot be opened right now", "Not available offline", and "Photo not available" (placeholder). `StringResourcesParityTest` must pass.

---

## Phase 2: Foundational (blocking prerequisites)

**Purpose**: the widened field model and its parsing. Every Android story reads these.

- [X] T003 In `A/contact/ContactPage.kt`, widen `FieldShown` as data-model.md "FieldShown" says. Add `holdsValue`, `helpText`, `tag`, `raw` (replaces `reach`), `isTrue`, `choices`, `addressLines`, `reminder`, `record` and `file` (replaces `fileName`), each with the default given there. Add `LinkedRecord` with `RecordKind` and `FieldFile` per data-model.md "LinkedRecord" and "FieldFile". Update the KDoc. Fix every use of `reach` and `fileName`: `reachableBy` reads `raw` (data-model.md "Pure functions"), and `filledCount` counts `file` and never counts a field with `holdsValue = false`. Also update the preview data in `A/contact/ContactPageScreen.kt`.
- [X] T004 In `A/contact/ContactRepository.kt`, parse the new keys of contracts/monica-api.md §1 into `FieldShown` (research R5):
  - `FieldObject` gains `stores_value`, `help_text`, `choices`, `address_lines`, `reminder`, `record` (new private `RecordObject`) and the whole `input` (string value → `raw` for phone, email and url only; boolean value → `isTrue` for boolean only; `label_wording` → `tag`);
  - `FileObject` gains `id`, `mime_type`, `size` and `content`;
  - an unknown `record.type` maps to `RecordKind.Unknown`;
  - when `isHidden`, every new property stays null;
  - every key stays optional, so an instance without the Monica changes parses as today.
- [X] T005 [P] In `T/FakeMonica.kt`, add a pages fixture holding one field of each type with the new keys (the design's Chandler data). Also add a variant without the new keys (an old instance) and the `GET …/contacts/{c}/files/{f}/content` answer: bytes with a MIME type, plus switches for 404 and offline. Record each request.
- [X] T006 Extend `T/contact/ContactRepositoryTest.kt`:
  - each new key parses into its `FieldShown` property;
  - `raw` is kept for phone, email and url and dropped for other types;
  - `isTrue` is read only from a boolean;
  - a hidden field carries none of the new data;
  - `record` with `type` contact, entity and an unknown value;
  - a file's MIME type, size and content address;
  - the old-instance fixture parses as before;
  - a `ContactPages` JSON written by the 009 version (with `reach` and `fileName`) still decodes from `FakeOfflineCopy`.

  Depends on T004 and T005.

**Checkpoint**: the app reads every field's new data and still reads old instances and old copies.

---

## Phase 3: User Story 0 - The Monica API says how to draw each field (Priority: P1, prerequisite)

**Goal**: the pages answer carries what each type needs, contact files are readable with an API key, and MCP and the docs say so.

**Independent Test**: spec Story 0. Read the pages of a contact holding every type through the API and through MCP, fetch its PDF with the same key, and read the docs page (quickstart §1).

### Tests for User Story 0

- [X] T007 [P] [US0] In `W/tests/Feature/Controllers/Api/ContactPagesControllerTest.php`, add tests (failing first). Cover:
  - multiselect `choices` in list order;
  - `address_lines`;
  - `reminder` with an active reminder, an inactive one, and none;
  - `record` for a contact, a partial contact and an entity, with its type's name;
  - `file.mime_type`, `file.size` and `file.content` (the API address);
  - divider, heading and help listed in position with `stores_value: false` and `help_text`, at the top level and inside a repeater's row;
  - a sensitive field without the scope carrying none of the new keys;
  - `stores_value: true` and null new keys on a plain text field.

  Update `$jsonStructure`, and follow `W/.claude/rules/testing.md`.
- [X] T008 [P] [US0] Create `W/tests/Feature/Controllers/Api/ContactFileContentControllerTest.php`, modelled on `GroupFileContentControllerTest.php`. Cover:
  - `200` with `Content-Type`, `Content-Disposition`, `Cache-Control` and `nosniff`;
  - `404` for another account, another vault, another contact's file, a group file's uuid and a detached value;
  - a sensitive field's file: `404` without the sensitive fields scope, `200` with it;
  - a file missing on its disk;
  - `401` without a token.

### Implementation for User Story 0

- [X] T009 [US0] In `W/app/Http/Resources/ContactPagesResource.php`, add the keys of contracts/monica-api.md §1, using the sources in data-model.md "Monica (server)":
  - `stores_value` and `help_text` on every field;
  - `choices`, `address_lines`, `reminder` and `record` (`type`, `id`, `name`, `initials`, `avatar_colour`, `is_partial`, `entity_type`);
  - the file's `mime_type`, `size` and `content`.

  Stop filtering out layout fields in `section()` and `rowsOf()`; they come back with null value data. Every new key except `stores_value` and `help_text` is null when `is_hidden`. Eager-load the chosen value list items, `relatedEntity.entityType` and the contact's reminders keyed by `field_id`, so there is no query per field. Read `ContactReminderBlock::mark()` and `FieldValueFormatter::addressLines()` rather than copying them. Depends on T007.
- [X] T010 [US0] Create `W/app/Http/Controllers/Api/ContactFileContentController.php` (`show(Request $request, string $vault, string $contact, string $file): StreamedResponse`) per contracts/monica-api.md §2 and the lookup in data-model.md "Content route lookup". Copy the headers of `GroupFileContentController`. Refuse a sensitive field's file to a key without `ApiKeyScopeEnum::SensitiveFields`, as `ContactPagesController::reachesSensitiveFields()` does. Register `Route::match(['GET', 'QUERY'], 'vaults/{vault}/contacts/{contact}/files/{file}/content', …)->middleware('flag:file-upload')->name('contacts.files.content.show')` in `W/routes/api.php`, beside the other contact routes, with its import in order. Depends on T008.
- [X] T011 [P] [US0] In `W/app/Mcp/Tools/GetContactPages.php`, rewrite the `#[Description]` to name `stores_value`, `help_text`, `choices`, `address_lines`, `reminder`, `record` and the file's `mime_type`, `size` and `content`. It must also say that divider, heading and help fields are listed with `stores_value: false`. No code change and no test file (`W/.claude/rules/mcp.md`). `McpCatalogueTest` must still pass.
- [X] T012 [P] [US0] In `W/resources/docs/api/06-contacts.php`:
  - add each new attribute to `$contactPagesAttributes`, both `fields[]` and `fields[].file`;
  - rewrite the `pages[].sections[].fields` line, which says layout fields are left out;
  - update the example answer with a multiselect, an address, a relation and a file;
  - add the endpoint entry "Read the content of a contact's file" (address, `file-upload` flag, sensitive scope, answers 200, 401 and 404, example request), modelled on `group-files-content-show` in `W/resources/docs/api/31-group-files.php`.

  Follow the `api-docs-writer` skill.
- [ ] T013 [US0] Run Monica's `definition-of-done` skill in `W` (formatting, static analysis, the full test suite, its features list and changelog). Commit with Conventional Commits, push, and open the Monica pull request. The description must say that clients now receive layout fields with `stores_value: false`, so the iOS app is aware. Depends on T009–T012.

**Checkpoint**: Monica pull request open and green. The quickstart §1 checks pass on a local instance.

---

## Phase 4: User Story 1 - Read every simple field the way it is meant (Priority: P1) 🎯 MVP

**Goal**: text, choices, numbers and dates (with the reminder bell), textarea, booleans and multiselect chips draw as the design shows. Empty fields say "Not recorded", and unknown types fall back to text.

**Independent Test**: spec Story 1 against the `FakeMonica` fixture, then by hand (quickstart §3, step 1).

### Tests for User Story 1

- [X] T014 [P] [US1] In `T/contact/ContactPageRulesTest.kt`, cover `fieldDisplay` for:
  - text, select, radio, number, duration, date and recurring date → `Text`;
  - textarea → `Paragraph`;
  - boolean true and false → `YesNo`, unanswered → `NotRecorded`;
  - multiselect with choices → `Chips`, without choices (old instance) → `Text` of `value`;
  - an unknown type → `Text`;
  - hidden → `Hidden`;
  - empty → `NotRecorded`;
  - the check order of research R6.

  Also check that `filledCount` ignores layout fields.

### Implementation for User Story 1

- [X] T015 [US1] In `A/contact/ContactPageRules.kt`, widen `FieldDisplay` to the variants of data-model.md "FieldDisplay". Implement `fieldDisplay(field)` with the check order of research R6 for every variant. The variants drawn by later stories can already be returned here; they are tested in their stories. Depends on T003.
- [X] T016 [US1] In `A/contact/ContactPageScreen.kt`, rewrite `FieldView` to switch on `FieldDisplay`:
  - the field's name (labelMedium, muted);
  - `Text` in bodyLarge, wrapping;
  - `Paragraph` with its line breaks;
  - `YesNo` with the strong "Yes"/"No" strings;
  - `Chips` as outlined chips in a `FlowRow`, not clickable;
  - the reminder bell (`R.drawable` alarm icon, `contentDescription` "Reminder set") after a `Text` value when `field.reminder != null`;
  - `NotRecorded` and `Hidden` as today.

  Merge each field into one TalkBack item (name, pill, value, bell). Keep the section card, title and separators as 009 built them. Do not draw any type annotation (FR-002). Add previews in light, dark and French for a section holding every US1 type and one from an old instance. Depends on T015.

**Checkpoint**: P1 simple fields shippable on their own, and correct on old instances.

---

## Phase 5: User Story 2 - Reach the person from their page (Priority: P1)

**Goal**: phone, email, url and address fields are links that open the dialer, mail, browser or maps app. Label pills show beside the field's name.

**Independent Test**: spec Story 2 (quickstart §3, step 2).

### Tests for User Story 2

- [X] T017 [P] [US2] In `T/contact/ContactPageRulesTest.kt`, cover:
  - `fieldDisplay` → `Link` for phone, email and url with `raw`, and → `Text` without `raw`;
  - `Address` with lines, and `Text` of `value` without lines;
  - `linkUri`: `tel:` and `mailto:` encoding as `actionUri` does; `https://` added to "chandlerbing.example.com"; `http://` kept; `javascript:`, `intent:` and `file:` refused → null; blank → null;
  - `mapUri` encoding of lines holding commas, accents and `#`;
  - `reachableBy` still finding the first phone and email through `raw`.
- [X] T018 [P] [US2] In `T/contact/ContactViewModelTest.kt`, check that `noAppFor(kind)` sets the "No app on this phone can open this" message for a link and an address, as it does for the quick actions, and that the message clears.

### Implementation for User Story 2

- [X] T019 [US2] In `A/contact/ContactPageRules.kt`, implement `linkUri(type, raw)` and `mapUri(lines)` (data-model.md "Pure functions", research R9), reusing the private `encode`. Give `FieldDisplay.Link` and `FieldDisplay.Address` their `uri` through them; `Link` falls back to `Text` when `linkUri` refuses. Generalise `noAppFor` in `A/contact/ContactViewModel.kt` to a kind (quick action, link, file) with one message string. Depends on T015.
- [X] T020 [US2] In `A/contact/ContactPageScreen.kt`:
  - draw `Link` as underlined text with a 36 dp round icon (phone, mail or link) in a row of at least 48 dp, clickable with the action label ("Call %1$s", "Write to %1$s", "Open %1$s");
  - draw `Address` as its lines with a round place icon, clickable ("Get directions to %1$s");
  - draw `field.tag` as an outlined pill beside the field's name, shortened with an ellipsis but read whole.

  Long values break anywhere. Add the `ContactActions` callback `onOpenUri(kind, uri)`. In `A/contact/ContactScreen.kt`, launch it as contracts/android.md "Intents" says (`ACTION_DIAL` for phone, `ACTION_SENDTO` for email, `ACTION_VIEW` for url and geo), catching `ActivityNotFoundException` into `noAppFor`. Add previews. Depends on T019.

**Checkpoint**: one tap calls, writes to, or finds the contact.

---

## Phase 6: User Story 3 - See linked people and records (Priority: P2)

**Goal**: relation fields show a face or record icon, a name and a line. A contact opens their page.

**Independent Test**: spec Story 3 (quickstart §3, step 3).

### Tests for User Story 3

- [X] T021 [P] [US3] In `T/contact/ContactPageRulesTest.kt`, cover:
  - `fieldDisplay` → `Relation` for a contact, a partial contact, an entity and an unknown record type, and → `Text` without `record` (old instance);
  - `contactToOpen`: the id for a non-partial contact, null for a partial contact, an entity or an unknown record.

### Implementation for User Story 3

- [X] T022 [US3] In `A/contact/ContactPageRules.kt`, implement `contactToOpen(record)` and give `FieldDisplay.Relation` its `contactToOpen` (data-model.md `LinkedRecord.kind`, `LinkedRecord.isPartial`). Depends on T015.
- [X] T023 [US3] In `A/contact/ContactPageScreen.kt`, draw `Relation`:
  - a contact: `vault.FaceCircle` with its initials on `faceColour(record.avatarColour)`;
  - another record: a rounded-square icon (organisation drawable);
  - the name in strong text, and below it "Contact" or `record.entityType`;
  - a chevron, a 48 dp row and a click calling `actions.onContact(id)` only when `contactToOpen` is not null;
  - with nothing to open, no chevron and no click role.

  Add previews. Depends on T022.

**Checkpoint**: relations navigate inside the vault.

---

## Phase 7: User Story 4 - See files and photos (Priority: P2)

**Goal**: a file field shows a tile, its name, kind and size, and opens in an app of the phone. An image or avatar field shows a thumbnail that opens full screen.

**Independent Test**: spec Story 4 (quickstart §3, steps 4–6).

### Tests for User Story 4

- [X] T024 [P] [US4] In `T/contact/ContactPageRulesTest.kt`, cover:
  - `fieldDisplay` → `Picture` for image and avatar with a `contentUrl`, → `File` for file, and → `File` with only a name for an old instance;
  - `fileExtension`: "lease.pdf" → "PDF", "archive.tar.gz" → "GZ", "README" → null, a 6-letter extension → null;
  - `picturesOf(page)`: visible picture addresses including rows, hidden ones and other pages excluded.
- [X] T025 [P] [US4] Create `T/contact/ContactFilesTest.kt` (temporary folder, test dispatcher, `FakeMonica` content route). Cover:
  - download writes `opened-files/<id>/<name>` and returns `Saved` with the MIME type;
  - a second download replaces it;
  - entries older than a day are deleted first (fake clock);
  - offline → `Offline`, and a 404 → `Failed`;
  - a name holding `../` stays inside its folder;
  - `erase()` empties the folder.
- [X] T026 [P] [US4] In `T/contact/AvatarRepositoryTest.kt`, check that `maxEntries` bounds the memory and that the default stays `MAX_ENTRIES`.
- [X] T027 [US4] In `T/contact/ContactViewModelTest.kt`, cover:
  - showing a template page fetches its pictures once into `pictures`, and showing Overview fetches none;
  - `openPicture` / `closePicture` set and clear `openedPicture`, and it is restored from `SavedStateHandle`;
  - `openFile`: `openingFile` set, then `fileToOpen` on `Saved` and cleared by `fileHandled()`;
  - `Offline` → "Not available offline", and `Failed` → "This file cannot be opened right now";
  - a second tap while one opens is ignored;
  - a session ended clears `pictures`.

  Depends on T025.
- [X] T028 [P] [US4] Extend `D/offline/OfflineDatabaseTest.kt` (device, where `RoomOfflineCopy.erase()` is tested): put a file under `opened-files/` and check that `erase()` removes it. Run with `./gradlew connectedDebugAndroidTest` when a device is available.

### Implementation for User Story 4

- [X] T029 [P] [US4] In `A/network/ApiClient.kt`, add `internal suspend fun getBytes(url: String): ApiResult<ByteArray>`, same-origin checked like `getImage`, with `Accept: */*`. In `A/contact/AvatarRepository.kt`, add the constructor parameter `maxEntries: Int = MAX_ENTRIES` (data-model.md "AvatarRepository").
- [X] T030 [US4] Create `A/contact/ContactFiles.kt` per data-model.md "ContactFiles" and research R8. It takes `SessionManager`, the cache folder, an injected dispatcher and a clock. File names are sanitised to stay inside their folder. Implement `erase()`. In `A/MonicaApplication.kt`, create `pictures = AvatarRepository(sessions, maxEntries = 30)` and `contactFiles`, and expose them in `T/TestGraph.kt`. Depends on T029.
- [X] T031 [US4] In `A/offline/RoomOfflineCopy.kt`, call `contactFiles.erase()` from `erase()`, the one erasure place (session end and 30 days, research R8). Pass it through the constructor from `A/MonicaApplication.kt`. Depends on T030.
- [X] T032 [US4] In `A/contact/ContactPageRules.kt`, implement `fileExtension(name)` and `picturesOf(page)`. In `A/contact/ContactViewModel.kt`, add `pictures`, `openedPicture`, `openingFile`, `fileToOpen` and the messages (data-model.md "ContactUiState additions"), and the events `onPageShown`, `openPicture`, `closePicture`, `openFile` and `fileHandled`. Pictures are fetched through a `PhotoFetcher` on `pictures`, and `openedPicture` is kept in `SavedStateHandle`. Depends on T030 and T015.
- [X] T033 [US4] Declare the `FileProvider` in `app/src/main/AndroidManifest.xml` (authority `${applicationId}.files`, not exported, `grantUriPermissions`) and create `R/xml/file_paths.xml` exposing only `opened-files/` (contracts/android.md "FileProvider").
- [X] T034 [US4] In `A/contact/ContactPageScreen.kt`:
  - draw `File` as a 36×42 dp tile carrying `extension`, the name, the line "%1$s · %2$s" (extension, `Formatter.formatShortFileSize`) and a chevron, clickable "Open the file %1$s" with progress while `openingFile`;
  - draw `Picture` as square thumbnails in a three-column grid for consecutive picture fields, decoded downsampled (`inSampleSize`) from `pictures`, with a placeholder and the name when missing, clickable "Open photo: %1$s".

  Add the full-screen viewer (a `Dialog` with `usePlatformDefaultWidth = false`, dark background, name, "Close photo" button, closed by back). In `A/contact/ContactScreen.kt`, call `onPageShown` when a template tab is selected. Launch `fileToOpen` with `ACTION_VIEW` on the `FileProvider` URI with `FLAG_GRANT_READ_URI_PERMISSION`, call `fileHandled()`, and catch `ActivityNotFoundException` into `noAppFor`. Add previews for the file row, the thumbnails, the placeholder and the viewer. Depends on T032 and T033.

**Checkpoint**: files open in the phone's apps and photos open full screen. Nothing outlives the session.

---

## Phase 8: User Story 5 - Read repeating rows and the section's layout (Priority: P3)

**Goal**: repeater rows as titled cards with two columns, and heading, help and divider fields drawn in place.

**Independent Test**: spec Story 5 (quickstart §3, step 1, "Health" and "Ways to connect").

### Tests for User Story 5

- [X] T035 [P] [US5] In `T/contact/ContactPageRulesTest.kt`, cover:
  - `rowTitle`: the first filled answer is the title, the first answer empty → the next filled one, all empty → no title;
  - `fieldDisplay` → `Heading` (label), `Help` (`helpText`, else label) and `Divider` when `holdsValue` is false;
  - layout fields inside a row;
  - a repeater inside a repeater keeps its `Rows`.

### Implementation for User Story 5

- [X] T036 [US5] In `A/contact/ContactPageRules.kt`, implement `rowCard(row)` (written `rowTitle` here first) (data-model.md "Pure functions"). Depends on T015.
- [X] T037 [US5] In `A/contact/ContactPageScreen.kt`:
  - replace `RowView` with a bordered card: the title in strong text, then the other answers in two columns (small label above value; textarea and address take a full row), one column when `LocalDensity.current.fontScale >= 1.5`, each answer drawn through the same `FieldView` value drawing;
  - draw `Heading` as a sub-heading with `semantics { heading() }`;
  - draw `Help` as a muted line with an info icon (decorative);
  - draw `Divider` as a `HorizontalDivider` hidden from TalkBack.

  Add previews of the Vaccines repeater and of a section holding a heading, a help and a divider. Depends on T036.

**Checkpoint**: every one of the 22 types draws as the spec's table says.

---

## Phase 9: Polish & Cross-Cutting Concerns

- [X] T038 [P] Run the `accessibility-reviewer` agent on the changed files of `A/contact/` and `R/`, and fix its findings. Check with Accessibility Scanner and TalkBack on an emulator (quickstart §3, step 7) and note how it was checked for the pull request.
- [X] T039 [P] Update `docs/FEATURES.md` with the `feature-documentator` skill: fields drawn by type, calling and directions from a field, relations opening contacts, files and photos opening. Update `docs/architecture.md`: `opened-files/` erased with the offline copy, the `FileProvider`, and pictures in memory only.
- [ ] T040 Run quickstart §3 by hand on an emulator against a local Monica with the T013 branch, and against an instance without it (step 8).
- [ ] T041 Run the `definition-of-done` skill: `./gradlew spotlessApply lintDebug testDebugUnitTest koverVerifyDebug assembleDebug`, all green, coverage ≥ 80 %. Commit (Conventional Commits, `commits` skill) and open the Android pull request, linking the Monica pull request it depends on.

---

## Dependencies & Execution Order

- **Setup (T001–T002)**: no dependency. T001 is for Monica, T002 for Android.
- **Foundational (T003–T006)**: blocks every Android story (US1–US5). It does not need US0 to be merged, because it works against `FakeMonica`.
- **US0 (T007–T013)**: Monica only. It runs in parallel with Phase 2 and the Android stories, and must be merged before the Android pull request ships (T041).
- **US1 (T014–T016)**: after Phase 2. T015 (`fieldDisplay`) is used by every later story.
- **US2 (T017–T020)**: after T015.
- **US3 (T021–T023)**: after T015. Independent of US2.
- **US4 (T024–T034)**: after T015. Its plumbing (T029–T031, T033) can start right after Phase 2.
- **US5 (T035–T037)**: after T015 and T016 (`FieldView` reuse).
- **Polish (T038–T041)**: after the stories being shipped.

US2, US3, US4 and US5 all edit `A/contact/ContactPageRules.kt` and `A/contact/ContactPageScreen.kt`. Their tasks are parallel in design but are merged one after the other.

## Parallel Examples

```text
# While Monica's pull request is under review:
T007, T008 (Monica tests)   ‖  T003 → T004 → T006 (Android parsing)   ‖  T005 (FakeMonica)
T011, T012 (MCP description, docs) after T009/T010 are written

# US4 plumbing in parallel with US2/US3 screen work:
T025, T026, T028 (tests)  ‖  T029 → T030 → T031  ‖  T033 (manifest)
```

## Implementation Strategy

1. **MVP**: Phase 1, Phase 2, US0 and US1. Simple fields draw right on an updated instance and as before on an old one.
2. Add US2 next: the largest gain on a phone (call, write, directions).
3. Add US3 and US4, then US5.
4. Ship the Android pull request only after the Monica pull request (T013) is merged.
