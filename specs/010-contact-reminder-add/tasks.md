---
description: "Tasks for adding a reminder from a contact"
---

# Tasks: Add a Reminder From a Contact

**Input**: Design documents from `specs/010-contact-reminder-add/`

**Prerequisites**: [plan.md](plan.md), [spec.md](spec.md), [research.md](research.md),
[data-model.md](data-model.md), [contracts/add-reminder.md](contracts/add-reminder.md),
[quickstart.md](quickstart.md)

**Tests**: Required by the constitution (Principles III and IV): every state and journey is covered by
JVM unit tests with `FakeMonica` / `TestGraph`. No UI tests.

**Organization**: Tasks are grouped by user story so each can be built and checked on its own.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: can run in parallel (different files, no dependency on an unfinished task)
- **[Story]**: the user story of spec.md (US1…US4)

Paths are relative to the repository root. `contact/` means
`app/src/main/java/com/monicahq/android/contact/` and `test/contact/` means
`app/src/test/java/com/monicahq/android/contact/`.

---

## Phase 1: Setup

**Purpose**: Strings every story uses.

- [X] T001 Add the sheet's base strings in English to `app/src/main/res/values/strings.xml` and in French to `app/src/main/res/values-fr/strings.xml`: `reminder_add_title`, `reminder_about`, `reminder_name_label`, `reminder_name_hint`, `reminder_required`, `reminder_date`, `reminder_pick_date`, `reminder_repeat`, `reminder_once`, `reminder_weekly`, `reminder_monthly`, `reminder_yearly`, `reminder_notification_time`, `reminder_change`, `reminder_done`, `reminder_time`, `reminder_time_zone`, `reminder_helper`, `reminder_cancel`, `reminder_add`, `reminder_added`, `reminder_adding`. Copy the web's English and its `../monica/lang/fr_FR.json` French (research.md R10); translate by hand only what the web lacks, and list those in a comment for the PR

---

## Phase 2: Foundational

**Purpose**: The request, the repository functions and the pure helpers every story builds on.

**⚠️ CRITICAL**: No story can start before this phase is done.

- [X] T002 Create `contact/NewReminder.kt` with `ReminderCadence` (Once, Weekly, Monthly, Yearly + `apiValue`), `NewReminder` (fields per data-model.md `NewReminder.name`, `NewReminder.startsOn`, `NewReminder.cadence`, `NewReminder.interval`, `NewReminder.time`, `NewReminder.timeZone`), `ReminderField` (name, starts_on, interval, time, timezone, with `fromApi`), and `NewReminder.toJson()` building the body of contracts/add-reminder.md (trimmed name, `interval` left out for Once, `yyyy-MM-dd` and `HH:mm` with `Locale.ROOT`, `timezone` always sent), with KDoc
- [X] T003 [P] Write `test/contact/NewReminderTest.kt` for T002: body for once (no interval) and monthly ×3, name trimmed, ASCII digits under an Arabic default locale, `ReminderField.fromApi` for each key and an unknown one
- [X] T004 Add `addReminder(vaultId, contactId, NewReminder): ApiResult<Unit>` (`POST /api/v1/vaults/{v}/contacts/{c}/reminders`, 201 body not read) and `ownTimeZone(): ApiResult<String>` (`GET /api/v1/me`, reads only `data.attributes.timezone`) to `contact/ContactRepository.kt`, without touching the offline copy (research.md R1, R2, R9)
- [X] T005 [P] Extend `test/contact/ContactRepositoryTest.kt` against `FakeMonica`: the POST's path, method and JSON body; 201 → `Success`; 422 with fields → `Invalid` with each field's message; 404 → `NotFound`; offline → `Failed`; nothing written to the offline copy; `ownTimeZone()` success, missing field and failure

**Checkpoint**: the app can send a reminder and read the person's zone; tests green.

---

## Phase 3: User Story 1 - Add a one-time reminder (Priority: P1) 🎯 MVP

**Goal**: Add on the Reminders block opens the sheet; text + date + Add reminder adds a once
reminder at 09:00 in the person's zone; the block reloads and says "Reminder added".

**Independent Test**: on a contact with no reminders, add "Call about the flat" for next Monday,
Once: the instance holds it, the block lists it under All and Upcoming, the sheet is closed.

### Tests for User Story 1

- [X] T006 [P] [US1] Write `test/contact/NewReminderViewModelTest.kt` (US1 part) with `MainDispatcherRule`, `TestGraph`/`FakeMonica` and a fixed clock: `open()` gives an empty form with data-model.md `NewReminderUiState.cadence` Once, `NewReminderUiState.time` 09:00, `NewReminderUiState.timeZone` from `/me` (phone zone before and on failure); `canAdd` false without name, with blank name, without date, true with both; name cut at 255 code points (data-model.md `NewReminderUiState.name`); `add()` sends once and sets `added` and closes; second `add()` while saving sends nothing; `close()` resets, ignored while saving; every field restored from a `SavedStateHandle` after recreation, `saving` not restored
- [X] T007 [P] [US1] Extend `test/contact/ContactViewModelTest.kt`: `reminderAdded()` reloads `ContactPart.Reminders` from the instance (the new date shows) and sets `ContactMessage.ReminderAdded`; `messageShown()` clears it; journey test chaining open → fill → add → reload against `FakeMonica`
- [X] T008 [P] [US1] Add to `test/contact/NewReminderTest.kt`: `firstSelectableDay(zone, now)` returns today in that zone, including across midnight between UTC and Pacific/Kiritimati / Pacific/Pago_Pago (research.md R4)

### Implementation for User Story 1

- [X] T009 [US1] Add `firstSelectableDay(zoneId: String, nowMillis: Long): LocalDate` to `contact/NewReminder.kt`, falling back to UTC for an unknown zone
- [X] T010 [US1] Create `contact/NewReminderViewModel.kt`: `NewReminderUiState` per data-model.md (fields, `canAdd`, transitions), `NewReminderViewModel(vaultId, contactId, contactName, repository, saved, clock, systemZone)` with `open()`, `close()`, `onNameChange`, `onDateChange`, `add()`, `addedShown()`, each field saved under its own `SavedStateHandle` key, and a `factory(...)` like `NewVaultViewModel.factory`; reuse `takeCharacters` from `vault/NewVaultViewModel.kt`
- [X] T011 [US1] In `contact/ContactViewModel.kt` add `ContactMessage.ReminderAdded`, `reminderAdded()` (calls `retry(ContactPart.Reminders)` and sets the message)
- [X] T012 [US1] Create `contact/NewReminderSheet.kt` (stateless; `*Sheet.kt` is Kover/Sonar-excluded): `ModalBottomSheet(skipPartiallyExpanded = true, confirmValueChange = { it != Hidden || !saving })` with handle, tinted reminder icon (`ic_reminder`, Amber as on the block), heading "Add a reminder" (`semantics { heading() }`, pane title), "About {name}", the name `OutlinedTextField` (label + "required" in words, hint, focus on open, IME Next), the read-only Date field opening `DatePickerDialog` with `SelectableDates` from `firstSelectableDay`, Repeat placeholder showing Once, the "Notification time: 09:00 · zone" line, the helper line, Cancel and Add reminder (`enabled = canAdd`, progress while saving); scrolls (`verticalScroll`, `imePadding`); Date and Repeat side by side in a `FlowRow` so they stack at large font
- [X] T013 [US1] In `contact/ContactOverviewScreen.kt` replace the reminders `InactiveButton` with an active `OutlinedButton` "Add" (accessible name "Add a reminder", ≥ 48 dp, `FocusRequester` passed in) shown only when the header is loaded and `!isArchived`; nothing otherwise (research.md R8); add `onAddReminder` to `ContactActions`
- [X] T014 [US1] In `contact/ContactScreen.kt` (`ContactRoute`): get `NewReminderViewModel` with `viewModel(key = "new-reminder-$vaultId-$contactId", factory = …)`, show `NewReminderSheet` when `open`, on `added` call `contactViewModel.reminderAdded()` then `addedShown()`, return focus to Add when the sheet closes, and show `ReminderAdded` in the existing `Message` snackbar path (announced)
- [X] T015 [US1] Add `@Preview`s (light, dark, French) of the sheet empty, filled, and saving in `contact/NewReminderSheet.kt`

**Checkpoint**: US1 works end to end; tests green.

---

## Phase 4: User Story 2 - Make it repeat (Priority: P1)

**Goal**: Repeat menu (Once, Weekly, Monthly, Yearly) and the "Every [n] …" line.

**Independent Test**: add "Anniversary with Monica", Yearly, every 1 year: the instance holds a yearly
reminder; the block shows "Every year".

### Tests for User Story 2

- [X] T016 [P] [US2] Add to `test/contact/NewReminderTest.kt`: `parseInterval` ("1", "99" valid; "0", "100", "", "-1", "1.5", " 3 " handled as data-model.md `NewReminderUiState.intervalText` says), `splitAround(phrase, marker)` for English and French phrases and a phrase without the marker
- [X] T017 [P] [US2] Add to `test/contact/NewReminderViewModelTest.kt`: `onCadenceChange`, `onIntervalChange`; `canAdd` false with an invalid interval unless Once; the body sends `interval` for Monthly ×3 and leaves it out after going back to Once; cadence and interval restored from `SavedStateHandle`

### Implementation for User Story 2

- [X] T018 [US2] Add `parseInterval(text): Int?` and `splitAround(phrase, marker): Pair<String, String>` to `contact/NewReminder.kt` (research.md R5), and `onCadenceChange` / `onIntervalChange` to `contact/NewReminderViewModel.kt`, using data-model.md `NewReminderUiState.intervalText` and `NewReminder.interval`
- [X] T019 [P] [US2] Add plurals `reminder_every_weeks`, `reminder_every_months`, `reminder_every_years` (English and French from `fr_FR.json`, word order per language, with the number as `%1$s`) and `reminder_every_label` to both `strings.xml`
- [X] T020 [US2] In `contact/NewReminderSheet.kt` replace the Repeat placeholder with an `ExposedDropdownMenuBox` (read-only anchor, announced as a menu with its value) and add the "Every [n] …" row shown only when not Once: words before, a numeric `OutlinedTextField` (`KeyboardType.Number`, accessible label = the whole phrase, error when invalid), words after; add a preview with Monthly ×3 in French

**Checkpoint**: US1 + US2 cover every reminder the web can add with the default time.

---

## Phase 5: User Story 3 - Choose when to be notified (Priority: P2)

**Goal**: Change / Done reveals a time picker and a searchable time zone menu.

**Independent Test**: change to 18:30, America/New_York, add: the instance holds 18:30 New York.

### Tests for User Story 3

- [X] T021 [P] [US3] Add to `test/contact/NewReminderTest.kt`: `timeZoneChoices(ids)` keeps the area-prefixed IDs and `UTC`, drops `Etc/…`, `SystemV/…`, `US/…`, `EST`, sorts, and `matching(query)` filters case- and accent-insensitively with spaces for underscores (research.md R3)
- [X] T022 [P] [US3] Add to `test/contact/NewReminderViewModelTest.kt`: `toggleTime()` flips `timeOpen`; `onTimeChange` and `onTimeZoneChange` update the body (data-model.md `NewReminderUiState.time`, `NewReminderUiState.timeZone`) and set `timeZoneChosen`; a `/me` answer arriving after a choice leaves the choice; restored from `SavedStateHandle`

### Implementation for User Story 3

- [X] T023 [US3] Add `timeZoneChoices(ids: Set<String>): List<String>` and `matching(choices, query)` to `contact/NewReminder.kt`, and `toggleTime`, `onTimeChange`, `onTimeZoneChange` to `contact/NewReminderViewModel.kt`
- [X] T024 [US3] In `contact/NewReminderSheet.kt`: the Change / Done `TextButton` (`stateDescription` expanded/collapsed), a Time field opening `TimePickerDialog` + `TimePicker` (`is24Hour` from `DateFormat.is24HourFormat`), the time shown in the person's locale, and an editable `ExposedDropdownMenuBox` (`PrimaryEditable`) filtering `timeZoneChoices(ZoneId.getAvailableZoneIds())`; the line shows the chosen time and zone ID; preview with the controls open

**Checkpoint**: every field of the web form is on the phone.

---

## Phase 6: User Story 4 - Understand a refusal (Priority: P2)

**Goal**: refusals and connection errors keep the form and say why, at the right field.

**Independent Test**: offline, fill and add: the sheet stays with the text and says the instance
cannot be reached; online again, Add reminder succeeds.

### Tests for User Story 4

- [X] T025 [P] [US4] Add to `test/contact/NewReminderViewModelTest.kt`: 422 with `name`, `starts_on`, `interval`, `time`, `timezone` → data-model.md `NewReminderUiState.fieldErrors` per field and form kept; 422 naming no field (or an unknown one) → `generalError`; editing a field clears its error; `Failed` (offline, 403) → `connectionError`, form kept, `add()` possible again; 404 → closed and `contactGone`; `SessionEnded` / `Discarded` → closed without error
- [X] T026 [P] [US4] Extend `test/contact/ContactViewModelTest.kt`: `contactGone()` sets `HeaderState.NotFound`

### Implementation for User Story 4

- [X] T027 [US4] In `contact/NewReminderViewModel.kt` map each `ApiResult` of `add()` per the table of contracts/add-reminder.md, clearing a field's error when it is edited
- [X] T028 [US4] In `contact/ContactViewModel.kt` add `contactGone()`; in `contact/ContactScreen.kt` call it and `NewReminderViewModel.contactGoneShown()` when the sheet reports `contactGone`
- [X] T029 [US4] In `contact/NewReminderSheet.kt` show `fieldErrors` as each field's `supportingText` with `isError` and `semantics { error(...) }`, `generalError` and the `connectionError` text (reuse the app's existing `AuthError` messages) above the buttons as a live region; preview with errors

**Checkpoint**: all four stories done.

---

## Phase 7: Polish & Cross-Cutting Concerns

- [X] T030 [P] Run `StringResourcesParityTest` and fix any missing key or placeholder in `app/src/main/res/values-fr/strings.xml`
- [X] T031 Review with the `accessibility-reviewer` agent the changes to `contact/NewReminderSheet.kt`, `contact/ContactOverviewScreen.kt`, `contact/ContactScreen.kt`; fix its findings
- [X] T032 [P] Add "Contact: add a reminder from the Reminders block (once or repeating, with its time and time zone)" to `docs/FEATURES.md` following the `feature-documentator` skill, and remove "adding" from the "shown, disabled" line for reminders
- [X] T033 Run `./gradlew spotlessApply lintDebug testDebugUnitTest koverVerifyDebug assembleDebug` and fix everything until green
- [ ] T034 Check by hand on an emulator following `specs/010-contact-reminder-add/quickstart.md` (TalkBack, Accessibility Scanner, largest font, French, offline, rotation), and note how TalkBack was checked for the PR

---

## Dependencies & Execution Order

### Phase dependencies

- Setup (T001) → Foundational (T002–T005) → US1 (T006–T015) → US2, US3, US4 → Polish.
- US2, US3 and US4 each depend on US1 (the sheet and ViewModel exist) but not on each other. They
  touch the same files (`NewReminderSheet.kt`, `NewReminderViewModel.kt`, `NewReminder.kt`), so build
  them one after the other: US2, US3, then US4.

### Within each story

- Tests first, failing; then the pure helpers in `NewReminder.kt`; then the ViewModel; then the sheet.

### Parallel opportunities

- T003 ∥ T005 (different test files) once T002 and T004 exist.
- In US1: T006 ∥ T007 ∥ T008 (three test files).
- In US2: T016 ∥ T017 ∥ T019. In US3: T021 ∥ T022. In US4: T025 ∥ T026.
- Polish: T030 ∥ T032.

### Parallel example: User Story 1

```text
T006 NewReminderViewModelTest (US1 part)
T007 ContactViewModelTest additions
T008 NewReminderTest firstSelectableDay
```

## Implementation Strategy

### MVP first

1. Phase 1 and 2.
2. US1: a once reminder at 09:00 in the person's zone. Stop and check by hand: this alone already
   turns on Add.

### Incremental delivery

3. US2 (repeat), US3 (time and zone), US4 (refusals). Each one is tested and previewed before the next.
4. Polish, then one pull request for the whole feature (the stories share the sheet).
