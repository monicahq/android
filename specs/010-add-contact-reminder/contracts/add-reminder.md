# Contract: Add a Reminder from a Contact

## Request

`POST /api/v1/vaults/{vaultId}/contacts/{contactId}/reminders` through `ApiClient.post`, which
already renews access once on a 401 (nothing reached the instance's logic, so nothing is created
twice).

```json
{
  "name": "Ask how the new job is going",
  "starts_on": "2027-01-10",
  "cadence": "monthly",
  "interval": 1,
  "time": "09:00",
  "timezone": "Europe/Paris"
}
```

- `name` is trimmed.
- `timezone` is left out when the app does not know it.
- `interval` is sent as 1 for every cadence. The instance ignores it for `once`.

Reference: `resources/docs/api/20-reminders.php`, id `reminders-create`, in the Monica repo.

## Answers

| Answer | `ApiResult` | Shown |
|---|---|---|
| 201 with the reminder | `Success(Unit)` (the body is not used) | Sheet closes, "The reminder is added.", Reminders part reloaded |
| 422 `{message, errors: {field: [..]}}` | `Invalid` | `name`, `starts_on` and `time` under their field. Anything else above the buttons |
| 403 | `Failed(NotAllowed)` | "You're not allowed to do this." in the sheet |
| 404 (vault or contact gone) | `NotFound` | Server error in the sheet |
| No network, timeout, 5xx, 503 | `Failed(…)` | The matching `AuthError` text in the sheet, form kept |
| 401 twice / renewal refused | `SessionEnded` | The app goes back to sign-in, as for every request |

## Repository

```kotlin
// ContactRepository
suspend fun addReminder(vaultId: String, contactId: String, reminder: NewReminder): ApiResult<Unit>
```

It writes nothing to the offline copy. The reload after success does that (research R2).

## UI contract (Android frame of the design)

- The Reminders card's Add button is an outlined `TextButton` labelled "Add", with the accessible
  name "Add a reminder", at least 48 dp. It opens the sheet.
- The sheet contains, in order:
  - the drag handle;
  - the reminder icon in a tinted square (decorative);
  - the "Add a reminder" heading;
  - "About {name}";
  - the name field, marked required;
  - Date (required) and Repeat side by side (stacked when the width or the font size leaves no room);
  - a divider;
  - "Notification time: 09:00 · {zone}" with the Change button;
  - the helper line;
  - the general error or connection error, when there is one;
  - Cancel and Add reminder, aligned to the end.
- Closing: Cancel, scrim, swipe down and system back. Not while sending.
- Focus moves into the sheet when it opens, and back to the Add button when it closes.
