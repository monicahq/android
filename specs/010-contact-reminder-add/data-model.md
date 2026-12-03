# Data Model: Add a Reminder From a Contact

Nothing is stored on the phone by this feature: no table, no migration. The types below live in
memory (and in the `SavedStateHandle` for the form).

## NewReminder (sent to the instance)

| Field | Type | Rule |
|-------|------|------|
| `name` | String | trimmed, not blank, at most 255 characters (code points) |
| `startsOn` | `LocalDate` | today or later, in `timeZone` |
| `cadence` | `ReminderCadence` | `Once`, `Weekly`, `Monthly`, `Yearly` → `once`, `weekly`, `monthly`, `yearly` |
| `interval` | Int | 1..99; sent only when `cadence != Once` |
| `time` | `LocalTime` | sent as `HH:mm` (24 h, `Locale.ROOT`) |
| `timeZone` | String | an IANA identifier, always sent |

`ReminderCadence` is a new enum in `contact/NewReminder.kt` with its `apiValue`. It is not the
`ReminderFilter` of 009 (that one filters dates).

## NewReminderUiState (the sheet)

| Field | Type | Meaning |
|-------|------|---------|
| `open` | Boolean | the sheet is shown |
| `contactName` | String | for "About {name}" |
| `name` | String | as typed, cut at 255 code points |
| `startsOn` | `LocalDate?` | null until picked |
| `cadence` | `ReminderCadence` | `Once` by default |
| `intervalText` | String | as typed, `"1"` by default |
| `time` | `LocalTime` | 09:00 by default |
| `timeZone` | String | the instance's zone for the person, else the phone's |
| `timeZoneChosen` | Boolean | the person picked a zone: a late `/me` answer does not replace it |
| `timeOpen` | Boolean | Change / Done |
| `saving` | Boolean | a request is running |
| `fieldErrors` | `Map<ReminderField, String>` | the instance's words, per field (`name`, `starts_on`, `interval`, `time`, `timezone`) |
| `generalError` | String? | a refusal naming no field of the form |
| `connectionError` | `AuthError?` | offline, unreachable, not allowed (403) |
| `contactGone` | Boolean | 404: the contact screen shows "not found" |
| `added` | Boolean | success, until `addedShown()` |

Derived (pure, tested):

- `interval: Int?` = `parseInterval(intervalText)`: a whole number in 1..99, else null.
- `canAdd` = `name.isNotBlank() && startsOn != null && (cadence == Once || interval != null) && !saving`.
- `firstSelectableDay` = `firstSelectableDay(timeZone, now)`: today in that zone.

### Transitions

```text
closed --open()--> open(empty form, zone = phone; then /me answer if !timeZoneChosen)
open --edit--> open (that field's error cleared)
open --add() [canAdd]--> saving
saving --201--> closed, added = true   (form reset)
saving --422--> open, fieldErrors / generalError
saving --Failed--> open, connectionError
saving --404--> closed, contactGone = true
saving --SessionEnded/Discarded--> closed (the app leaves the signed-in screens)
open --close()--> closed (form reset)           ; ignored while saving
```

Every field of the form is saved in the `SavedStateHandle` under its own key, so rotation and
process death restore the sheet as it was (FR-009). `saving` is not restored: a request lost with
the process is shown as not sent.

## Changes to existing types

- `ContactMessage.ReminderAdded`: a new case, shown as a snackbar and announced.
- `ContactViewModel.reminderAdded()`: reloads `ContactPart.Reminders` (which also feeds the facts
  card's count) and sets `ReminderAdded`.
- `ContactViewModel.contactGone()`: sets `header = HeaderState.NotFound` (the sheet's 404).
- `ContactRepository.addReminder(vaultId, contactId, NewReminder): ApiResult<Unit>` and
  `ContactRepository.ownTimeZone(): ApiResult<String>`.
