# Research: Add a Reminder from a Contact

Decisions taken while planning `specs/010-add-contact-reminder`. Each one resolves a question the
spec leaves to the plan.

## R1. Where the form lives: its own view model

**Decision**: a new `AddReminderViewModel` with one `StateFlow<AddReminderUiState>`. It holds whether
the sheet is open, the form, the sending state and the errors. It is created in `ContactRoute` with
`viewModel(key = "addReminder", factory = …)`, scoped to the contact's back stack entry.
`ContactViewModel` gains only `reminderAdded()`.

**Rationale**: `NewVaultViewModel` already models a form like this: fields, `saving`, the instance's
field errors, a general error and a connection error. It has tests to copy. Keeping the form out of
`ContactViewModel` (284 lines, already six parts) keeps both small and tested on their own. A view
model survives rotation, so typed text stays (FR-010). Closing the sheet resets the form, so no
draft outlives it (spec, Assumptions).

**Alternatives considered**: putting the form in `ContactUiState` makes one large state and mixes
reading with writing. `rememberSaveable` in the sheet puts logic in a composable and goes untested
(Principle IV).

## R2. Refreshing the page after the addition

**Decision**: on success, the route calls `contactViewModel.reminderAdded()`. That reloads the
Reminders part through the existing `retry(ContactPart.Reminders)` path, but without showing it as
loading: the list on screen stays until the answer replaces it. It also sets
`ContactMessage.ReminderAdded`, shown in the screen's existing snackbar. The facts card's
"Reminders" line reads the same part, so it follows.

**Rationale**: the server is the source of truth. Its answer to `reminder-occurrences` decides which
dates exist and in which category (overdue, today, upcoming). Rebuilding that on the phone would
copy server rules. The refreshed part is written to the offline copy as any load is, so nothing is
written to the copy before the instance accepted the reminder (FR-009).

**Alternatives considered**: inserting the created reminder's first date by hand duplicates the
category rules and time zone handling. Reloading the whole screen makes every block blink.

## R3. The time zone shown and sent

**Decision**: `SignedInUser` gains `timezone: String? = null`, read from `attributes.timezone` of
`GET /api/v1/me` at sign-in. The sheet shows it after the time ("09:00 · Europe/Paris") and sends it
as `timezone`. When it is null (a session made before this version), the sheet shows the time alone
and leaves `timezone` out, so the instance uses the person's own zone.

**Rationale**: the API documents that a missing `timezone` means "your own", which is the zone the
web form defaults to. Showing the phone's zone could be wrong for someone whose Monica zone differs.
The field has a default, so stored sessions still decode, and nothing new is requested.

**Alternatives considered**: calling `/me` each time the sheet opens adds a request and a loading
state for one label. Using the phone's `ZoneId.systemDefault()` can disagree with the account.

## R4. Material components (the Android norms the request asks for)

**Decision**: these components, all in the Compose BOM already used (`2026.11.01`), with no new
dependency:

- `ModalBottomSheet` with `skipPartiallyExpanded = true` and the default drag handle, as
  `InstanceSheet` and `AccountSheet` do. `confirmValueChange` refuses to hide the sheet while
  sending, so a request in flight is never orphaned. Content goes in a `verticalScroll` column, and
  the buttons stay reachable above the keyboard.
- `OutlinedTextField` for the name, with `supportingText` for "required", the error and the
  character count near 255 (`takeCharacters`, as for vault names). It uses `KeyboardCapitalization.
  Sentences` and `ImeAction.Next`.
- The date: a read-only `OutlinedTextField` that opens a `DatePickerDialog` with a `DatePicker`.
  `SelectableDates` refuses days before today. A trailing calendar `IconButton` labelled "Choose a
  date" is the explicit target for TalkBack and keyboards. The picker's own text input mode stays
  available.
- Repeat: `ExposedDropdownMenuBox` with a read-only field
  (`ExposedDropdownMenuAnchorType.PrimaryNotEditable`) and four `DropdownMenuItem`s.
- The time: a `TimePicker` in a dialog, `is24Hour = DateFormat.is24HourFormat(context)`, with the
  display-mode toggle to `TimeInput` for those who prefer typing.
- Buttons: `TextButton` Cancel and `Button` "Add reminder", which shows a small progress indicator
  while sending.

**Rationale**: these are the platform's own patterns for a short creation form in context. They come
with TalkBack, keyboard and large-font behaviour that we would otherwise rebuild.

**Alternatives considered**: a full-screen dialog (Material's pattern for long forms) does not match
the design and is heavier for four fields. A plain `Dialog` hides the contact the reminder is about.

## R5. Dates and times as values

**Decision**: the form keeps `date: LocalDate?` and `time: LocalTime` (default 09:00), and sends them
as `yyyy-MM-dd` and `HH:mm`. The date picker's UTC milliseconds are converted with `ZoneOffset.UTC`.
"Today" for `SelectableDates` comes from a `today: () -> LocalDate` the view model is given, so tests
fix it. On screen, the date and time are formatted with the phone's locale
(`DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)`, `DateFormat.getTimeFormat`).

**Rationale**: `java.time` is available from API 26 (minSdk 28). The picker works in UTC midnights,
so converting with UTC avoids an off-by-one day east or west of Greenwich.

## R6. What the app checks, and what the instance decides

**Decision**: the app only blocks what it can see. "Add reminder" stays inactive while the trimmed
name or the date is empty, and the picker refuses past days. Everything else is the instance's
answer. "Today, once, at an hour already passed", an archived contact and the length limits come
back as 422. `ApiResult.Invalid.fields` maps `name` to the name field, `starts_on` to the date and
`time` to the time line. Any other field (`interval`, `timezone`) or a refusal naming none
("This contact is archived…") becomes the general error above the buttons. The view model maps
results like `NewVaultViewModel.after()`.

**Rationale**: the server is the source of truth, and the user's time zone may differ from the
phone's, so a local "time has passed" check could be wrong. The instance already says why, in the
person's language.

## R7. Errors while sending

**Decision**: `ApiResult.Failed(error)` sets `connectionError` and shows it inside the sheet, above
the buttons, with the app's existing `AuthError` wording ("Can't reach this instance…", "The
instance took too long…"). `NotFound` (the contact went away) shows as a server error. `SessionEnded`
and `Discarded` stop sending and leave the app to go back to sign-in. Everything typed stays, and
"Add reminder" sends again.

**Rationale**: a snackbar on the contact screen sits under the modal sheet and its scrim, where it is
hard to see and to reach. An error text in the sheet is announced through a live region. Principle
VIII: "offline, it keeps what the person typed and says the instance cannot be reached".

## R8. Wording

**Decision**: these strings come from the web, with its French: "Add a reminder" (existing
`contact_add_reminder`), "Add reminder" / "Ajouter le rappel", "Once" / "Une fois", "Cancel" /
"Annuler", "Date", and "The reminder is added." / "Le rappel est ajouté.".

These strings are the design's own and are new to the app, translated for it:

| English | French |
|---|---|
| "About %1$s" | "À propos de %1$s" |
| "What should we remind you about?" | "De quoi devons-nous vous rappeler ?" |
| "required" | "obligatoire" |
| "Ask how the new job is going" (web) | "Lui demander comment se passe son nouveau travail" (web) |
| "Repeat" | "Répétition" |
| "Every week", "Every month", "Every year" | "Toutes les semaines", "Tous les mois", "Tous les ans" (web's Weekly, Monthly, Yearly) |
| "Notification time: %1$s" and "%1$s · %2$s" | "Heure de notification : %1$s" |
| "Change" | "Modifier" |
| "Choose a date" | "Choisir une date" |
| "Choose a time" | "Choisir une heure" |

The helper line is four full sentences, one per repeat, so French never glues a lower-cased choice
into a sentence:

- "We’ll notify you on this date. No advance notifications."
- "We’ll notify you on this date, then every week. No advance notifications." (likewise every month
  and every year)

**Rationale**: Principle VI, plus the spec's FR-011. Full sentences translate correctly, unlike the
design's `then ${repeat.toLowerCase()}`.
