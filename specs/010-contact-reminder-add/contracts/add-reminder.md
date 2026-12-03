# Contract: Adding a reminder about a contact

Source: Monica `resources/docs/api/20-reminders.php` ("Add a reminder"),
`app/Http/Controllers/Api/ContactReminderController.php::create`,
`app/Actions/CreateManualReminder.php`.

## Request

```http
POST /api/v1/vaults/{vault}/contacts/{contact}/reminders
Authorization: Bearer <token>
Accept: application/json
Content-Type: application/json

{
  "name": "Ask how the new job is going",
  "starts_on": "2026-12-08",
  "cadence": "monthly",
  "interval": 3,
  "time": "09:00",
  "timezone": "Europe/Paris"
}
```

- `interval` is left out when `cadence` is `once`.
- `time` is `HH:mm`, 24 hours, ASCII digits whatever the phone's locale.
- `starts_on` is `yyyy-MM-dd`, ASCII digits.

## Answers the app handles

| Status | `ApiResult` | What the sheet does |
|--------|-------------|---------------------|
| 201 | `Success` | closes; the contact reloads its reminders and says "Reminder added" |
| 422 | `Invalid(message, fields)` | each message under its field (`name`, `starts_on`, `interval`, `time`, `timezone`); one naming no field of the form, or none, above the buttons |
| 404 | `NotFound` | closes; the contact screen shows "not found" |
| 403 | `Failed(NotAllowed)` | says the instance refused the change, keeps the form |
| offline, 5xx, 3xx | `Failed(…)` | says the instance cannot be reached / failed, keeps the form |
| 401 twice | `SessionEnded` | the usual sign-out flow |

The body of the 201 is not read: the Reminders block reloads
`GET .../contacts/{contact}/reminder-occurrences`, where the new dates already are (generated in the
same request).

## The person's time zone

```http
GET /api/v1/me
```

Only `data.attributes.timezone` (an IANA identifier, up to 64 characters) is read. Any failure leaves
the phone's zone shown.

## Refusals the instance gives (English)

- "This contact is archived, so a reminder about them would never be sent." (`starts_on`)
- "Say what the reminder is about." (`name`)
- "A reminder cannot start in the past." (`starts_on`)
- "A reminder cannot come back that many times over." (`interval`)
- "This is not a time of day." (`time`)
- "This is not a time zone the application knows." (`timezone`)
- "The time for this reminder has already passed today." (`time`)

They arrive in the account's language and are shown as they are.
