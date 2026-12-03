# Implementation Plan: Add a Reminder from a Contact

**Branch**: `2026-12-03-add-contact-reminder` | **Date**: 2026-12-03 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `specs/010-add-contact-reminder/spec.md`

## Summary

The Reminders card's **Add** button on a contact's Overview becomes active. It opens a Material
modal bottom sheet, "Add a reminder", about that contact. The sheet holds:

- the name of the reminder;
- a date chosen in the Material date picker, with no past days;
- Repeat: Once, Every week, Every month or Every year;
- the notification time: 09:00 by default, changed in the Material time picker, shown with the
  person's Monica time zone.

"Add reminder" sends `POST /vaults/{v}/contacts/{c}/reminders`, an endpoint that already exists. On
success, the sheet closes, "The reminder is added." shows, and the Reminders part reloads from the
instance. Refusals show under the field the instance names. Without a connection, the sheet keeps
everything typed and says so.

The form is a new `AddReminderViewModel`, modelled on `NewVaultViewModel`. The sheet is a stateless
`AddReminderSheet.kt`. `ContactRepository` gains `addReminder`, and `SignedInUser` gains `timezone`.

## Technical Context

**Language/Version**: Kotlin (AGP 9 built-in), JDK 21

**Primary Dependencies**: Jetpack Compose + Material 3 from the existing BOM `2026.11.01`
(`ModalBottomSheet`, `DatePickerDialog`/`DatePicker`, `TimePicker`, `ExposedDropdownMenuBox`,
`OutlinedTextField`). Lifecycle ViewModel, kotlinx.coroutines/Flow, kotlinx.serialization, and OkHttp
via `ApiClient.post`. `java.time` (minSdk 28). No new dependency.

**Storage**: none new. The refreshed Reminders part goes to the existing `contact_parts` copy.

**Testing**: JUnit on the JVM with `kotlinx-coroutines-test`, `FakeMonica` (MockWebServer),
`FakeOfflineCopy` and `TestGraph`. Kover ≥ 80 %. No UI tests.

**Target Platform**: Android, minSdk 28, targetSdk 37

**Project Type**: mobile app (single `app` module)

**Performance Goals**: the sheet opens instantly (no request). One `POST`, then the Reminders part's
usual 2 `GET`s.

**Constraints**:

- Writes reach the instance first, and nothing is queued offline (Principle VIII exception: an
  action that writes).
- The instance decides validity (research R6).
- 60 requests per minute per user.
- Only this Add button becomes active.

**Scale/Scope**: one sheet, 2 new main files, about 6 changed files, about 25 strings in 2
languages.

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| Principle | How this plan meets it | Status |
|---|---|---|
| Product context | It is the web's "Add a reminder" on the contact page, with the same endpoint, words and defaults (09:00, the person's own zone, once/weekly/monthly/yearly). It uses the public API only, and the endpoint exists. The web's "Every so many" is left out, as the design does (spec, Assumptions) | ✅ |
| I. Simple | No library, no new table, no client-side copy of server rules. The page refreshes by reloading one part (R2). One view model and one sheet, following `NewVaultViewModel`/`NewVaultScreen` | ✅ |
| II. Official practices | `AddReminderViewModel` exposes one `StateFlow<AddReminderUiState>`, with events as functions (UDF). The sheet composable is stateless. `ContactRepository` stays the single source. Material components from the platform's guidance (R4). Strings in resources, no `!!`, and injected clock | ✅ |
| III. Unit tested | `AddReminderViewModelTest`: every event and result in [data-model.md](data-model.md). `ContactRepositoryTest`: request shape, answers, nothing cached. `ContactViewModelTest`: `reminderAdded()`. Session tests: `timezone` parsed and old sessions decoded | ✅ |
| IV. Thin UI, no UI tests | Decisions live in the view model, and the sheet only draws its state. Previews in light, dark and French: empty, filled, saving, field errors, connection error, large font. Checked by hand with [quickstart.md](quickstart.md) | ✅ |
| V. Native only | Compose and Material 3 pickers and sheet | ✅ |
| VI. Multilingual | Web strings with their `fr_FR.json` translations, and the design's new lines in both languages. The helper line is four full sentences (R8). Dates and times use the phone's locale and 12/24 h setting | ✅ |
| VII. Accessible | The title is a heading. Fields have visible labels, "required" and errors announced (`isError`, error semantics). The date and time have labelled buttons ("Choose a date", "Choose a time"), and the pickers offer text input. Targets are 48 dp. Errors are in a polite live region. Focus goes back to Add on close. Contrast comes from theme roles. The sheet scrolls at 200 % font. `accessibility-reviewer` and Accessibility Scanner run before the PR | ✅ |
| VIII. Readable offline | The sheet shows no instance data beyond the contact's name already on screen. Writing uses the named exception "any action that writes": online only, keeps what was typed when unreachable, and writes the copy only through the reload after success | ✅ |

No violation, so Complexity Tracking stays empty.

**Post-design re-check**: unchanged. The shared changes are:

- `SignedInUser` gains a field with a default (stored sessions still decode);
- `ContactMessage` gains a case;
- `InactiveButton` is no longer used by the Reminders card. It stays for the other blocks.

## Project Structure

### Documentation (this feature)

```text
specs/010-add-contact-reminder/
├── plan.md               # This file
├── research.md           # Phase 0: R1–R8
├── data-model.md         # Phase 1: Repeat, NewReminder, UI state, events
├── quickstart.md         # Phase 1: automated and by-hand checks
├── contracts/
│   └── add-reminder.md   # Request, answers, repository, UI contract
└── tasks.md              # Phase 2 (/speckit-tasks)
```

### Source Code (repository root)

`A` = `app/src/main/java/com/monicahq/android`, `T` = `app/src/test/java/com/monicahq/android`,
`R` = `app/src/main/res`.

```text
A/contact/
├── AddReminder.kt             # Repeat, NewReminder, AddReminderUiState, AddReminderViewModel + factory (new)
├── AddReminderSheet.kt        # ModalBottomSheet, fields, pickers, previews (new, excluded from coverage as *Sheet.kt)
├── ContactRepository.kt       # addReminder(vaultId, contactId, NewReminder)
├── ContactViewModel.kt        # ContactMessage.ReminderAdded, reminderAdded()
├── ContactScreen.kt           # ContactRoute: second view model, sheet, snackbar text for ReminderAdded
└── ContactOverviewScreen.kt   # Reminders card: active outlined Add → onAddReminder

A/auth/AuthStore.kt            # SignedInUser.timezone: String? = null
A/network/ApiClient.kt         # UserAttributes.timezone, passed into SignedInUser
R/values/strings.xml, R/values-fr/strings.xml   # reminder_add_* strings (research R8)

T/contact/AddReminderViewModelTest.kt   (new)
T/contact/ContactRepositoryTest.kt      # addReminder
T/contact/ContactViewModelTest.kt       # reminderAdded
T/FakeMonica.kt                         # POST …/reminders: records the body, answers 201/422/404
T/auth/…                                # /me timezone, old session decoding
```

**Structure Decision**: the feature joins the `contact` package, next to the screen it extends. The
form logic goes in `AddReminder.kt` (measured by coverage), and the composables in
`AddReminderSheet.kt`, named `*Sheet.kt` as the Kover and Sonar rules expect for composable-only
files. It reuses `takeCharacters` from `vault/NewVaultViewModel.kt` and the existing `AuthError`
messages, without copying them.

## Documentation to update

- `docs/FEATURES.md` (feature-documentator skill): add a reminder from a contact.
- `docs/architecture.md`: note that writes go through a form view model that reloads the affected
  part on success, and never write the offline copy directly.

## API additions to request from Monica

None.
