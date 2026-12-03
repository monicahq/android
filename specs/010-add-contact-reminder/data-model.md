# Data Model: Add a Reminder from a Contact

Nothing new is stored on the phone. The offline copy only receives the refreshed Reminders part,
as it already does (research R2).

## Repeat

`enum class Repeat(val cadence: String)`, one value per choice of the design:

| Value | Label (en / fr) | `cadence` sent | Helper line |
|---|---|---|---|
| `Once` (default) | Once / Une fois | `once` | "We’ll notify you on this date. No advance notifications." |
| `Weekly` | Every week / Toutes les semaines | `weekly` | "…, then every week. …" |
| `Monthly` | Every month / Tous les mois | `monthly` | "…, then every month. …" |
| `Yearly` | Every year / Tous les ans | `yearly` | "…, then every year. …" |

`interval` is always 1 (spec, Assumptions).

## NewReminder (what is sent)

```kotlin
data class NewReminder(
    val name: String,        // trimmed, 1..255 characters (code points)
    val startsOn: LocalDate, // sent as yyyy-MM-dd
    val repeat: Repeat,
    val time: LocalTime,     // sent as HH:mm
    val timezone: String?,   // left out of the request when null (research R3)
)
```

## AddReminderUiState

| Field | Type | Default | Meaning |
|---|---|---|---|
| `open` | Boolean | false | The sheet is shown |
| `contactName` | String | "" | For "About %1$s", given when the sheet opens |
| `name` | String | "" | Cut at 255 code points (`takeCharacters`) |
| `date` | LocalDate? | null | Chosen in the date picker |
| `repeat` | Repeat | Once | |
| `time` | LocalTime | 09:00 | Chosen in the time picker |
| `timezone` | String? | the signed-in user's | Shown after the time, sent as is |
| `today` | LocalDate | from the view model's clock | First selectable day of the picker |
| `saving` | Boolean | false | The request is in flight |
| `nameError` / `dateError` / `timeError` | String? | null | The instance's words for `name`, `starts_on`, `time` |
| `generalError` | String? | null | Any other refusal, or one naming no field |
| `connectionError` | AuthError? | null | Unreachable, timeout, server error |
| `added` | Boolean | false | Accepted: the route closes the sheet and tells the contact screen, then calls `addedShown()` |

The state also has derived values:

- `canAdd` is `name.isNotBlank() && date != null && !saving`;
- `nameCountShown` is true when the name holds 230 characters or more, to show "n / 255".

### Events and transitions

| Event | Effect |
|---|---|
| `open(contactName)` | Reset to defaults with `open = true` and the given name, `today` taken from the clock |
| `onNameChange(text)` | `name = text.takeCharacters(255)`, `nameError = null`, `generalError = null` |
| `onDateChange(date)` | `date`, `dateError = null` |
| `onRepeatChange(repeat)` | `repeat`; ignored while `saving` |
| `onTimeChange(time)` | `time`, `timeError = null` |
| `add()` | Only if `canAdd`. Sets `saving` and clears the errors, sends, then applies the result below |
| `close()` | Ignored while `saving`. Otherwise resets to defaults (`open = false`) |
| `addedShown()` | Resets to defaults |

Results of `add()` (as in `NewVaultViewModel.after`):

| Result | New state |
|---|---|
| `Success` | `saving = false`, `added = true` |
| `Invalid(message, fields)` | `saving = false`. `name`, `starts_on` and `time` go to their field errors. Any other field, or `message` when no field is named, goes to `generalError` |
| `Failed(error)` | `saving = false`, `connectionError = error` |
| `NotFound` | `saving = false`, `connectionError = ServerError` |
| `SessionEnded`, `Discarded` | `saving = false`. The app leaves the signed-in screens |

## ContactViewModel additions

- `ContactMessage.ReminderAdded`, which the snackbar shows as "The reminder is added.".
- `fun reminderAdded()` reloads `ContactPart.Reminders` without first setting it to `Loading` (the
  list on screen stays until replaced), then sets `message = ReminderAdded`. If the reload fails,
  the existing rules apply: the copy is shown as not up to date, or the block's error.

## SignedInUser change

`timezone: String? = null`, parsed from `GET /api/v1/me` → `data.attributes.timezone`. The default
keeps stored sessions readable (research R3).
