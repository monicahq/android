---
description: "Task list for adding a reminder from a contact"
---

# Tasks: Add a Reminder from a Contact

**Input**: Design documents from `specs/010-add-contact-reminder/`

**Prerequisites**: [plan.md](plan.md), [spec.md](spec.md), [research.md](research.md),
[data-model.md](data-model.md), [contracts/add-reminder.md](contracts/add-reminder.md),
[quickstart.md](quickstart.md)

**Tests**: required by the constitution (Principle III): every view model, repository and non-UI
class gets JVM unit tests with fakes. There are no UI tests (Principle IV). Write each test task
before the implementation it covers, and see it fail.

**Organization**: tasks are grouped by user story, so each story can be implemented and tested on
its own.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: can run in parallel (different files, no dependency on an unfinished task)
- **[Story]**: the user story the task belongs to (US1, US2, US3)

## Path Conventions

`A` = `app/src/main/java/com/monicahq/android`, `T` = `app/src/test/java/com/monicahq/android`,
`R` = `app/src/main/res`.

---

## Phase 1: Setup

**Purpose**: the strings every story uses.

- [X] T001 Add the sheet's strings to `R/values/strings.xml` and `R/values-fr/strings.xml`, prefixed
  `reminder_add_`, with the English and French of research R8:
  - title ("Add a reminder": reuse `contact_add_reminder`);
  - "About %1$s";
  - the name label, "required" and the placeholder;
  - Date, "Choose a date", Repeat;
  - Once, Every week, Every month, Every year;
  - "Notification time: %1$s" and the "%1$s · %2$s" time-and-zone format;
  - Change, "Choose a time";
  - the four helper sentences;
  - Cancel, "Add reminder", "The reminder is added.";
  - the character count "%1$d / %2$d".

  Add a comment above each string saying where it shows. `StringResourcesParityTest` must pass.

---

## Phase 2: Foundational (blocking prerequisites)

**Purpose**: the types, the request and the form's view model skeleton that every story builds on.

**⚠️ CRITICAL**: no user story work can begin until this phase is complete.

- [X] T002 [P] Create `A/contact/AddReminder.kt` with these types:
  - `enum class Repeat(val cadence: String)`: data-model.md `Repeat`, with each value's `cadence`
    and the helper line string resource it maps to.
  - `data class NewReminder`: data-model.md `NewReminder.name`, `NewReminder.startsOn`,
    `NewReminder.repeat`, `NewReminder.time`, `NewReminder.timezone`.
  - `data class AddReminderUiState`: every field and default of data-model.md
    `AddReminderUiState`, with `canAdd` and `nameCountShown`.

  No view model yet.
- [X] T003 [P] In `A/auth/AuthStore.kt`, add `timezone: String? = null` to `SignedInUser`
  (data-model.md "SignedInUser change"). In `A/network/ApiClient.kt`, add `timezone` to the private
  `UserAttributes` and pass it in `me()` (research R3).
- [X] T004 [P] Write the time zone tests:
  - `T/network/ApiClientTest.kt`: `me()` reads `attributes.timezone`, and gives null when it is
    absent.
  - `T/auth/AuthStoreTest.kt`: a session stored without `timezone` (JSON written before this
    version) still reads back, with `timezone == null`.

  Make `FakeMonica`'s `/me` answer include a `timezone` (for example `Europe/Paris`). Depends on T003.
- [X] T005 In `T/FakeMonica.kt`, answer `POST /api/v1/vaults/{v}/contacts/{c}/reminders`:
  - record each request's body;
  - answer 201 with a reminder document by default;
  - add switches for a 422 with a given `message` and `errors`, a 404, and a failure (503 or
    offline), as the existing per-path failure switch does.

  After a 201, the contact's reminder occurrences fixture can be given the new date, so a reload
  shows it.

**Checkpoint**: the types compile, `/me` carries the time zone, and the fake instance accepts
reminders.

---

## Phase 3: User Story 1 - Add a reminder about a contact (Priority: P1) 🎯 MVP

**Goal**: Add in the Reminders card opens the "Add a reminder" sheet, which sends the reminder.
On success the sheet closes, "The reminder is added." shows, and the card and the facts line show
the instance's updated reminders.

**Independent Test**: spec, User Story 1. For Chandler with no reminders: Add, type a name, pick
the 10th of next month, choose Every month, then Add reminder. The card lists it with "Every month",
and the web app shows the same reminder.

### Tests for User Story 1

- [X] T006 [P] [US1] Extend `T/contact/ContactRepositoryTest.kt` for `addReminder`
  (contracts/add-reminder.md, "Request" and "Answers"). Check:
  - the path is `/api/v1/vaults/{v}/contacts/{c}/reminders`;
  - the body holds the trimmed `name`, `starts_on` as `yyyy-MM-dd`, the `cadence` of each `Repeat`,
    `interval` 1 and `time` as `HH:mm`;
  - `timezone` is sent when set and left out when null;
  - 201 gives `Success`, 422 gives `Invalid` with its fields, 404 gives `NotFound`, and offline or
    503 give `Failed`;
  - `FakeOfflineCopy.contacts` records no write.
- [X] T007 [P] [US1] Create `T/contact/AddReminderViewModelTest.kt`, the US1 part, with a fixed
  `today` and a fake `ContactRepository` built from `TestGraph`/`FakeMonica`. Check:
  - `open("Chandler Bing")` resets to every default of data-model.md `AddReminderUiState`, with
    `open = true`, `contactName` set, the signed-in user's `timezone` and `time` 09:00;
  - `canAdd` is false with a blank name (spaces only) or no date, and true with both;
  - `onNameChange` cuts at 255 code points, an emoji being one (data-model.md
    `AddReminderUiState.name`);
  - `onRepeatChange` changes `repeat`;
  - `add()` sends one `NewReminder` holding the form's values, and a second `add()` while
    `saving` sends nothing;
  - `Success` sets `added`, and `addedShown()` resets the form;
  - `close()` resets and closes, and is ignored while `saving`.
- [X] T008 [P] [US1] Extend `T/contact/ContactViewModelTest.kt`. `reminderAdded()` reloads
  `ContactPart.Reminders` without the part going through `Loading` (the earlier list stays until
  replaced). The new date then shows in `reminders`, and `message` is `ContactMessage.ReminderAdded`.
  When the reload fails with a copy, the existing stale rule applies.

### Implementation for User Story 1

- [X] T009 [US1] Add `suspend fun addReminder(vaultId, contactId, reminder: NewReminder):
  ApiResult<Unit>` to `A/contact/ContactRepository.kt`. Build the JSON body with
  `buildJsonObject`, as `VaultRepository.create` does (contracts/add-reminder.md). Post it with
  `ApiClient.post`, ignore the answer's body, and write nothing to the offline copy. Make T006 pass.
- [X] T010 [US1] Add `AddReminderViewModel` to `A/contact/AddReminder.kt`. It takes a
  `ContactRepository`, `vaultId`, `contactId`, the signed-in `timezone` and
  `today: () -> LocalDate`. It handles the events `open`, `onNameChange`, `onRepeatChange`, `add`,
  `close` and `addedShown` of data-model.md "Events and transitions", and the `Success`,
  `SessionEnded` and `Discarded` results. Add a
  `factory(vaultId, contactId)` that reads the time zone from `SessionManager.state`
  (`SessionState.SignedIn`) and uses `LocalDate::now`. Reuse `takeCharacters` from
  `A/vault/NewVaultViewModel.kt`. Make T007 pass.
- [X] T011 [US1] In `A/contact/ContactViewModel.kt`, add `ContactMessage.ReminderAdded` and
  `fun reminderAdded()` (data-model.md "ContactViewModel additions"). The reload must not reset the
  part to `Loading`. Make T008 pass.
- [X] T012 [US1] Create `A/contact/AddReminderSheet.kt`: a stateless `AddReminderSheet(state,
  onNameChange, onDateClick, onRepeatChange, onTimeClick, onAdd, onClose)` following the design's
  Android frame and contracts/add-reminder.md "UI contract", with research R4's components:
  - a `ModalBottomSheet` with `skipPartiallyExpanded`, whose `confirmValueChange` refuses to hide
    while `saving`;
  - a scrolling column holding:
    - the tinted reminder icon (decorative);
    - the heading (`semantics { heading() }`) and "About {name}";
    - the name `OutlinedTextField` with "required" and the count in `supportingText`, sentence
      capitalization and `ImeAction.Next`;
    - Date (read-only field and calendar `IconButton` "Choose a date") and Repeat
      (`ExposedDropdownMenuBox`) in a row that stacks when space is short;
    - a `HorizontalDivider`;
    - "Notification time: …" with a `TextButton` Change ("Choose a time");
    - the helper line of `state.repeat`;
  - Cancel (`TextButton`) and Add reminder (`Button`, enabled by `canAdd`, with a progress
    indicator while `saving`) at the end;
  - the date and time formatted with the phone's locale and 12/24 h setting (research R5).

  Add previews (light, dark, French): empty, filled, saving.
- [X] T013 [US1] In `A/contact/ContactOverviewScreen.kt`, replace the Reminders card's
  `InactiveButton` with an active outlined Add button (`onAddReminder`), at least 48 dp, whose
  accessible name is "Add a reminder". Thread `onAddReminder` through `ContactScreen` in
  `A/contact/ContactScreen.kt`.
- [X] T014 [US1] Wire the sheet in `ContactRoute` (`A/contact/ContactScreen.kt`):
  - get `AddReminderViewModel` with `viewModel(key = "addReminder", factory = …)`;
  - Add calls `open(header name)`;
  - show `AddReminderSheet` while `state.open`;
  - on `added`, call `contactViewModel.reminderAdded()` then `addedShown()`;
  - show `ContactMessage.ReminderAdded` in the existing snackbar as "The reminder is added.";
  - return focus to the Add button when the sheet closes (a `FocusRequester`).

**Checkpoint**: with the date set from a fixed value in a preview, the whole flow works end to end.
The date picker comes in US2. Everything above is unit tested.

---

## Phase 4: User Story 2 - Choose the date and the time with the phone's own pickers (Priority: P1)

**Goal**: the Date field opens the Material date picker (no past days), and Change opens the
Material time picker in the phone's 12 or 24 h format. Both show in the phone's locale.

**Independent Test**: spec, User Story 2. In the date picker, today is selected and yesterday greyed
out. After picking 18:30, the line reads "Notification time: 18:30 · Europe/Paris".

### Tests for User Story 2

- [X] T015 [P] [US2] Extend `T/contact/AddReminderViewModelTest.kt`. Check:
  - `onDateChange` sets `date` and clears `dateError`;
  - `onTimeChange` sets `time` and clears `timeError`;
  - `today` follows the injected clock at `open`;
  - a helper `isSelectable(utcMillis, today)` (in `AddReminder.kt`) accepts today and later and
    refuses yesterday;
  - `localDateFromPicker(utcMillis)` converts with UTC, so midnight UTC is the same calendar day for
    any phone zone (research R5).

### Implementation for User Story 2

- [X] T016 [US2] In `A/contact/AddReminder.kt`, add `onDateChange`, `onTimeChange`, `isSelectable`
  and `localDateFromPicker` (data-model.md `AddReminderUiState.date`, `AddReminderUiState.time`,
  `AddReminderUiState.today`). Make T015 pass.
- [X] T017 [US2] In `A/contact/AddReminderSheet.kt`, add the pickers:
  - Date: a `DatePickerDialog` with a `DatePicker` whose `SelectableDates` uses `isSelectable`.
    Confirm gives the day to `onDateChange`, and dismiss keeps the old value. It opens from the field
    (pressed through its `interactionSource`) and from the calendar `IconButton`.
  - Time: a `TimePicker` with `rememberTimePickerState(is24Hour =
    DateFormat.is24HourFormat(context))` in a dialog with confirm and cancel, and the
    display-mode toggle to `TimeInput`.

  Keep the dialogs' open state in `rememberSaveable` booleans inside the sheet: a UI-only state with
  no logic.

**Checkpoint**: US1 and US2 together are the complete happy path of the spec.

---

## Phase 5: User Story 3 - Fix what the instance refuses, or retry when it can't be reached (Priority: P2)

**Goal**: refusals show under the field the instance names, or above the buttons. A connection
error keeps everything typed and allows a retry.

**Independent Test**: spec, User Story 3. In airplane mode, Add reminder keeps the sheet and the
text and says the instance can't be reached. With the network back, one tap adds it once.

### Tests for User Story 3

- [X] T018 [P] [US3] Extend `T/contact/AddReminderViewModelTest.kt` (data-model.md "Results of
  `add()`"). Check:
  - `Invalid` with `name`, `starts_on` and `time` fills `nameError`, `dateError` and `timeError`;
  - with `interval` or `timezone`, it fills `generalError`;
  - with no field, `generalError` is the message;
  - `Failed(Unreachable)` sets `connectionError` and keeps every field;
  - `NotFound` gives `connectionError = ServerError`;
  - `SessionEnded` stops saving;
  - a new `add()` after an error clears the errors and sends again;
  - each error clears when its field changes;
  - the contact screen showing a stale copy changes nothing to sending.

### Implementation for User Story 3

- [X] T019 [US3] In `A/contact/AddReminder.kt`, handle `Invalid`, `Failed` and `NotFound` in
  `add()`, as `NewVaultViewModel.after()` does (research R6, R7). Make T018 pass.
- [X] T020 [US3] In `A/contact/AddReminderSheet.kt`:
  - show `nameError` on the name field (`isError`, `supportingText`);
  - show `dateError` on the Date field;
  - show `timeError` under the notification line, in the error colour with an icon, not colour
    alone;
  - show `generalError` or the connection error's existing `AuthError` text above the buttons, in
    a `liveRegion = LiveRegionMode.Polite`.

  Add previews for field errors and the connection error.

**Checkpoint**: all three stories work and are tested.

---

## Phase 6: Polish & Cross-Cutting Concerns

- [X] T021 [P] Run the `accessibility-reviewer` agent on the change and fix what it reports. Check
  at 200% font size and in landscape that the sheet scrolls, the buttons stay above the keyboard,
  and the Date/Repeat row stacks.
- [X] T022 [P] Update `docs/FEATURES.md` with the `feature-documentator` skill. In
  `docs/architecture.md`, add the rule that a write goes through a form view model and reloads the
  affected part on success, without writing the offline copy itself.
- [X] T023 Run the definition of done: `./gradlew spotlessApply lintDebug testDebugUnitTest
  koverVerifyDebug assembleDebug`, with no warning and coverage ≥ 80 %.
- [ ] T024 (Open: the emulator's app is signed out, and signing in needs the account's own
  credentials. It includes the review's checks that need TalkBack: reading order, focus back on
  Add, announced errors, real contrast, French at 200%.) Walk through [quickstart.md](quickstart.md) "By hand" on an emulator against the local
  Monica, including TalkBack and the Accessibility Scanner, and the web app showing the same
  reminder.

---

## Dependencies & Execution Order

### Phase Dependencies

- **Setup (Phase 1)**: none.
- **Foundational (Phase 2)**: after Setup. T004 depends on T003. T002, T003 and T005 are
  independent.
- **US1 (Phase 3)**: after Foundational. Tests T006–T008 come first. T009 → T010 (the view model
  uses the repository). T011 is independent of T009 and T010. T012 depends on T002. T013 → T014
  depend on T010–T012.
- **US2 (Phase 4)**: after US1's sheet (T012). T015 → T016 → T017.
- **US3 (Phase 5)**: after T010. T018 → T019 → T020. It can run alongside US2 except in
  `AddReminderSheet.kt` (T017 and T020 touch the same file: do them one after the other).
- **Polish (Phase 6)**: after all stories.

### Parallel Opportunities

- Phase 2: T002, T003 and T005 at once, then T004.
- US1 tests: T006, T007 and T008 at once (three different test files).
- US1 implementation: T009 and T011 at once (repository and contact view model). T012 can start
  as soon as T002 is done.
- US2 tests (T015) and US3 tests (T018) touch the same test file: write them one after the other.
- Polish: T021 and T022 at once.

### Parallel Example: User Story 1

```text
Task: "T006 [US1] addReminder tests in T/contact/ContactRepositoryTest.kt"
Task: "T007 [US1] AddReminderViewModel tests in T/contact/AddReminderViewModelTest.kt"
Task: "T008 [US1] reminderAdded tests in T/contact/ContactViewModelTest.kt"
```

## Implementation Strategy

### MVP First

1. Phases 1 and 2.
2. Phase 3 (US1), then Phase 4 (US2): both are P1, and a reminder needs a date, so the MVP is
   US1 + US2.
3. Stop and validate with quickstart steps 1–4.

### Incremental Delivery

1. Setup + Foundational: the types, `/me` time zone and fake endpoint.
2. US1 + US2: add a reminder, with its pickers (MVP, demo).
3. US3: refusals and offline (constitution, Principle VIII).
4. Polish: accessibility review, docs, definition of done, by-hand checks.
