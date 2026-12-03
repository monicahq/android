# Research: Add a Reminder From a Contact

All decisions below resolve the Technical Context of [plan.md](plan.md). Nothing is left open.

## R1. The endpoint, and what it refuses

**Decision**: `POST /api/v1/vaults/{vault}/contacts/{contact}/reminders` with
`{name, starts_on, cadence, interval?, time, timezone}` (see [contracts/add-reminder.md](contracts/add-reminder.md)).
The app always sends `timezone`, and sends `interval` only when the cadence is not `once`.

**Rationale**: `ContactReminderController::create` validates `name` (max 255), `starts_on`
(`Y-m-d`), `cadence` (once, weekly, monthly, yearly), `interval` (1 to `Reminder::MAXIMUM_INTERVAL`,
99), `time` (`H:i`), `timezone` (Laravel `timezone` rule). `CreateManualReminder` then refuses, each
time as a 422 on a named field: an archived contact (no field, so `starts_on`), an empty name, a
start in the past (`starts_on`), a once reminder dated today whose hour has passed (`time`), an
unknown time zone (`timezone`). It generates the reminder's dates in the same request
(`GenerateReminderOccurrences`), so reloading `GET .../reminder-occurrences` right after shows it.
Sending the shown zone, rather than leaving it out, means what the person saw is what the instance
holds (SC-002), even when the default came from the phone.

**Alternatives considered**: leaving `timezone` out when unchanged (the instance then uses the
person's own zone): simpler body, but the line could show the phone's zone while the instance stores
another one, when `/me` could not be read.

## R2. The person's own time zone

**Decision**: When the sheet opens, the ViewModel asks `ContactRepository.ownTimeZone()`, which reads
`data.attributes.timezone` from `GET /api/v1/me`. Until it answers, and when it fails, the phone's
zone (`ZoneId.systemDefault().id`) is shown. An answer arriving after the person picked a zone
themselves does not override their choice.

**Rationale**: The web proposes `$user->timezone`. The app already calls `/me` at sign-in but keeps
only id, name and email in the stored `SignedInUser`. Adding the zone there would persist a value
that goes stale when the person changes it on the web, and stays empty for sessions opened before
this release. One small GET when the sheet opens is fresh, and adding the reminder needs the network
anyway.

**Alternatives considered**: a `timezone` field on `SignedInUser` (stale, migration of the stored
session); reading the zone from the reminder occurrences (not given there).

## R3. Choosing a time zone

**Decision**: An editable Material 3 exposed dropdown (`ExposedDropdownMenuBox`, anchor
`PrimaryEditable`) that filters, as the person types, a list built by a pure function
`timeZoneChoices(ids: Set<String>)` from `ZoneId.getAvailableZoneIds()`: only IDs under the IANA
areas PHP lists (Africa, America, Antarctica, Arctic, Asia, Atlantic, Australia, Europe, Indian,
Pacific) plus `UTC`, sorted. Each choice shows the identifier with underscores as spaces
("America/New York"); the identifier is what is sent and shown on the "Notification time" line, as
the web shows it. A zone the instance does not know comes back as a 422 on `timezone` and shows
under the field (Story 4).

**Rationale**: The API offers no list of zones. PHP's `DateTimeZone::listIdentifiers()` (what the
`timezone` rule checks) holds the canonical IANA names under those areas; the filter drops Java's
`Etc/`, `SystemV/`, `US/`, three-letter and other legacy aliases, which PHP refuses. A few backward
links under the areas (e.g. `Asia/Calcutta`) may remain: the instance's refusal covers them rather
than a hand-kept list. The editable dropdown is the platform's own pattern for choosing among many
options, reachable by keyboard and TalkBack.

**Alternatives considered**: a hand-written copy of PHP's list (goes stale, has to be maintained);
ICU's `TimeZone.getAvailableIDs(CANONICAL_LOCATION, …)` (CLDR canonical names such as
`Asia/Calcutta`, which PHP refuses); a separate full-screen picker (more code, no gain).

## R4. Date and time pickers

**Decision**: Material 3 `DatePickerDialog` + `DatePicker` with `SelectableDates` that refuses days
before "today in the chosen zone" (`firstSelectableDay(zone, now)`, pure, tested), and Material 3
`TimePickerDialog` + `TimePicker` with `is24Hour` from `DateFormat.is24HourFormat(context)`. The
Date field is a read-only `OutlinedTextField` showing the date in the person's locale
(`DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)`), opening the picker on tap, on Enter and
from its trailing calendar icon.

**Rationale**: The platform's pickers are accessible, localized and what "les normes d'Android"
mean. Bounding the calendar avoids the most common refusal; the instance still decides (it reads
"today" in the reminder's zone, which is why the bound uses the chosen zone).

**Alternatives considered**: a typed date field (error-prone, locale-dependent parsing).

## R5. The "Every [n] months" line

**Decision**: When the cadence is not Once, a row shows the words before the number, a small number
field, and the words after it. The words come from one plural resource per cadence
(`reminder_every_weeks`, `_months`, `_years`), formatted with a marker in place of the number and
split around it by a pure function `splitAround(phrase, marker)`. The number field's accessible
label is the whole phrase ("Every 3 months"). The number is kept as typed text; it is valid when it
is a whole number from 1 to 99 (`parseInterval`), and Add reminder stays disabled otherwise.

**Rationale**: The web does exactly this (`intervalWordings()`, `parts(cadence).before/after`), and
the French word order differs ("Tous les 3 mois", "Toutes les 3 semaines"), so the number's place
must come from the translation. Plurals keep "1 month / 3 months" correct in each language.

**Alternatives considered**: a stepper (−/+) with a fixed English order; a menu of 1 to 99.

## R6. Where the form lives, and surviving rotation

**Decision**: A new `NewReminderViewModel`, scoped to the contact's navigation entry
(`viewModel(key = "new-reminder-$vaultId-$contactId")`), holds the sheet: open or not, the fields,
errors, saving, and an `added` flag. Every field is written to its `SavedStateHandle`, so rotation
and process death keep the sheet open with what was typed (FR-009). On success the contact screen
calls `ContactViewModel.reminderAdded()`, which reloads `ContactPart.Reminders` and sets a
`ContactMessage.ReminderAdded` shown as a snackbar, then `NewReminderViewModel.addedShown()`.

**Rationale**: Mirrors `NewVaultViewModel` (the app's one write form), keeps `ContactViewModel` about
reading, and gives the form its own tests. A sheet is part of the contact screen, so it shares its
navigation entry instead of getting a route.

**Alternatives considered**: the form inside `ContactViewModel` (it grows by half, mixes reading and
writing); a destination of its own (a sheet is not a screen in this app: see `AccountSheet`,
`InstanceSheet`).

## R7. Closing, double taps, focus

**Decision**: The `ModalBottomSheet` uses `skipPartiallyExpanded = true` and
`confirmValueChange = { it != Hidden || !saving }`; Cancel and the system back call `close()`, which
is ignored while saving and otherwise resets the form (FR-008). `add()` returns at once when
`!canAdd` or `saving` (one request per tap, SC-003). When the sheet closes, focus goes back to the
Add button through a `FocusRequester`. When it opens, the name field requests focus and the keyboard
shows.

**Rationale**: The design and the web drop what was typed on Cancel. Blocking only while saving
avoids a reminder being added "behind" a closed sheet with no feedback.

**Alternatives considered**: a discard confirmation as in New vault (the design and the web have
none; the form is short).

## R8. Archived contacts and the Add button

**Decision**: `RemindersBlock` gets an active `OutlinedButton` "Add" (accessible name "Add a
reminder") when the header is loaded and `!isArchived`; nothing when archived; nothing while the
header is loading or failed. It is the only write control turned on: the others keep
`InactiveButton` / `enabled = false`.

**Rationale**: `ContactDeadlinesBlock::canAdd()` on the web is `! $contact->is_archived`, and the
instance refuses it anyway (R1).

## R9. Offline

**Decision**: No change to the offline copy. Offline, `ApiClient.post` answers
`ApiResult.Failed(AuthError.Offline/…)`; the sheet stays with what was typed and shows the
connection error above the buttons, with Add reminder available again. The Reminders block is
refreshed only from the instance's answer after a success.

**Rationale**: Constitution VIII: writes reach the instance first, nothing is queued.

## R10. Strings

**Decision**: Reuse the web's English text and its `lang/fr_FR.json` translations:

| Key | English | French |
|-----|---------|--------|
| `reminder_add_title` | Add a reminder | Ajouter un rappel |
| `reminder_about` | About %1$s | À propos de %1$s |
| `reminder_name_label` | What should we remind you about? | Que faut-il vous rappeler ? |
| `reminder_name_hint` | Ask how the new job is going | Lui demander comment se passe son nouveau travail |
| `reminder_required` | required | obligatoire |
| `reminder_date` | Date | Date |
| `reminder_repeat` | Repeat | Répéter |
| `reminder_once` / `_weekly` / `_monthly` / `_yearly` | Once / Weekly / Monthly / Yearly | from `fr_FR.json` |
| `reminder_every_weeks` (plurals) … | Every %1$s week / weeks … | from `fr_FR.json` |
| `reminder_notification_time` | Notification time: | Heure de notification : |
| `reminder_change` / `reminder_done` | Change / Done | Modifier / Terminé |
| `reminder_time` / `reminder_time_zone` | Time / Time zone | from `fr_FR.json` |
| `reminder_helper` | We’ll notify you on this date. No advance notifications. | Nous vous prévenons à cette date. Aucune notification à l’avance. |
| `reminder_cancel` / `reminder_add` | Cancel / Add reminder | Annuler / Ajouter le rappel |
| `reminder_added` | Reminder added | from `fr_FR.json` if present, else "Rappel ajouté" |

The exact French of the lines marked "from `fr_FR.json`" is copied during implementation; any web
string missing there is translated by hand and noted in the pull request.
