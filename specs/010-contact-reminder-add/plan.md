# Implementation Plan: Add a Reminder From a Contact

**Branch**: `2026-12-03-contact-reminder-add` | **Date**: 2026-12-03 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `specs/010-contact-reminder-add/spec.md`

## Summary

The **Add** button of the Reminders block on a contact's Overview becomes active, for contacts that
are not archived. It opens a Material 3 modal bottom sheet matching the design's Android frame. The
sheet asks for:

- what to be reminded about;
- the date (platform date picker, no day before today);
- Repeat (Once, Weekly, Monthly, Yearly), with the web's "Every [n] months" line;
- the notification time: 09:00 in the person's own Monica time zone by default, which **Change**
  lets the person replace (platform time picker, searchable time zone menu).

**Add reminder** sends `POST /vaults/{v}/contacts/{c}/reminders`. On success the sheet closes, the
Reminders part reloads from the instance and a snackbar says "Reminder added". On a refusal, the
sheet stays with what was typed and shows the instance's message under the field it names.

The form gets its own `NewReminderViewModel`, as `NewVaultViewModel` does. It is saved in a
`SavedStateHandle` and shares the contact's navigation entry. Nothing is stored on the phone.

## Technical Context

**Language/Version**: Kotlin (AGP 9 built-in), JDK 21

**Primary Dependencies**: Jetpack Compose + Material 3 (`ModalBottomSheet`, `DatePickerDialog`,
`TimePickerDialog`, `ExposedDropdownMenuBox`, `SnackbarHost`), Lifecycle ViewModel +
`SavedStateHandle`, kotlinx.coroutines, kotlinx.serialization, OkHttp via `ApiClient.post`,
`java.time`. No new dependency.

**Storage**: none. The offline copy is untouched; the Reminders part is refreshed from the instance
after a success, through the existing path.

**Testing**: JUnit on the JVM, `kotlinx-coroutines-test`, `MainDispatcherRule`, `FakeMonica`,
`TestGraph`. Kover ≥ 80 %. No UI tests.

**Target Platform**: Android, minSdk 28, targetSdk 37

**Project Type**: mobile app (single `app` module)

**Performance Goals**: the sheet opens at once (no request blocks it; `/me` fills the zone when it
answers); adding takes one request.

**Constraints**: writes online only (Principle VIII); WCAG 2.2 AA; English and French; one request per
tap.

**Scale/Scope**: one sheet, one ViewModel, two repository functions, about 25 strings.

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| Principle | Check | Status |
|-----------|-------|--------|
| Product context | Same words and behaviour as the web form (`_reminders.blade.php`), only the public API (`POST .../reminders`, `GET /me`). Design/web differences settled for the web (spec, Assumptions). | ✅ |
| I. Simplicity | No new library or module. Two functions on `ContactRepository`, no new repository. One ViewModel for the form, like `NewVaultViewModel`. Pure helpers in one file. | ✅ |
| II. Android practices | `NewReminderViewModel` exposes one `StateFlow<NewReminderUiState>`. `NewReminderSheet` is stateless. The pickers, menu and sheet are the platform's Material 3 components. Strings are resources. No `!!`. | ✅ |
| III. Unit tested | ViewModel (every state and transition), repository (FakeMonica), pure helpers, `ContactViewModel` additions, journey test. | ✅ |
| IV. Thin UI, no UI tests | Every decision is in the ViewModel or `NewReminder.kt`. Previews in light, dark and French; checked by hand. | ✅ |
| V. Native only | Compose + Material 3. | ✅ |
| VI. Multilingual | English and French, from the web's `lang/fr_FR.json`. Plurals for "Every n …". Dates and times in the person's locale; the request uses ASCII digits. | ✅ |
| VII. Accessible | Dialog with its title, heading, labelled fields with "required" in words, errors tied to fields, menu role, Change expanded/collapsed, targets ≥ 48 dp, focus back to Add, sheet scrolls at the largest font. Reviewed by `accessibility-reviewer`. | ✅ |
| VIII. Offline | Uses the exception "any action that writes". Nothing queued or written to the copy. Offline, the form is kept and says the instance cannot be reached. | ✅ (exception named) |

No violation: Complexity Tracking stays empty.

**Post-design re-check**: unchanged. The design adds no table, no library, no abstraction with a
single consumer.

## Project Structure

### Documentation (this feature)

```text
specs/010-contact-reminder-add/
├── plan.md
├── research.md
├── data-model.md
├── quickstart.md
├── contracts/add-reminder.md
└── tasks.md             # /speckit-tasks
```

### Source Code (repository root)

```text
app/src/main/java/com/monicahq/android/contact/
├── NewReminder.kt              # NEW: ReminderCadence, NewReminder, ReminderField, parseInterval,
│                               #      splitAround, timeZoneChoices, firstSelectableDay, request body
├── NewReminderViewModel.kt     # NEW: NewReminderUiState + ViewModel (SavedStateHandle)
├── NewReminderSheet.kt         # NEW: the sheet, pickers, zone menu, previews (Kover-excluded *Sheet.kt)
├── ContactRepository.kt        # + addReminder(), ownTimeZone()
├── ContactViewModel.kt         # + reminderAdded(), contactGone(), ContactMessage.ReminderAdded
├── ContactScreen.kt            # ContactRoute hosts the sheet; snackbar for ReminderAdded
└── ContactOverviewScreen.kt    # RemindersBlock: active Add (hidden when archived), focus requester

app/src/main/res/values/strings.xml, values-fr/strings.xml   # new reminder_* strings and plurals

app/src/test/java/com/monicahq/android/contact/
├── NewReminderTest.kt          # NEW
├── NewReminderViewModelTest.kt # NEW
├── ContactRepositoryTest.kt    # + POST and /me cases
└── ContactViewModelTest.kt     # + reminderAdded, contactGone

docs/FEATURES.md                # "Contact: add a reminder from the Reminders block"
```

**Structure Decision**: Everything stays in the existing `contact` package of the single `app`
module, beside the contact screen it belongs to.

## Complexity Tracking

None.
