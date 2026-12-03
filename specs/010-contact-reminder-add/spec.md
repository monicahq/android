# Feature Specification: Add a Reminder From a Contact

**Feature Branch**: `2026-12-03-contact-reminder-add`

**Created**: 2026-12-03

**Status**: Draft

**Input**: User description: "ajoute la fiche sur android qui permet d'ajouter un reminder depuis la
fiche d'un contact via le bouton Add reminder, comme sur le design suivant:
https://claude.ai/code/artifact/45b40627-1cad-4283-9b91-b0cbc477b974 — Read the design's files from
that link. Match how it looks, using this codebase's own components and conventions. Suis les normes
d'Android pour cela."

**Builds on**: `specs/009-contact-page`, whose Reminders block on the Overview tab shows an **Add**
button inactive "until the app writes" (its FR-011). This feature turns that one button on. Every
other write control of the contact screen stays inactive.

**Design reference**: page `project/Contact.dc.html` of the design canvas above, Android frame
("11 Contact"), the sheet opened by **Add** on the Reminders block (`aria-label="Add a reminder"`).
The iOS frame ("New Reminder") is not in scope.

**Web app reference**: `resources/views/app/vaults/contacts/_reminders.blade.php` (the add form),
`app/ViewModels/Vaults/ContactDeadlinesBlock.php` (`canAdd()`, `aboutLine()`, `repeats()`,
`intervalWordings()`), `app/ViewModels/Vaults/ContactReminderBlock.php` (default time and time zone).
API: `POST /vaults/{vault}/contacts/{contact}/reminders` (`resources/docs/api/20-reminders.php`,
"Add a reminder"): `name` (required, up to 255 characters), `starts_on` (required, not before today),
`cadence` (once, weekly, monthly, yearly), `interval` (1 to 99, ignored for once), `time` (required,
hours and minutes), `timezone` (optional, the person's own when left out). A refusal (422) names the
field it is about. Answers 201 with the reminder.

### What the design shows

A modal sheet rising from the bottom over the contact screen, on a dimmed background:

- a drag handle; a rounded square tinted icon (reminder); the title **"Add a reminder"** and under it
  **"About Chandler Bing"**;
- a text field **"What should we remind you about?"** marked *required*, with the hint "Ask how the
  new job is going";
- side by side, **"Date"** marked *required*, and **"Repeat"**, a menu (Once by default);
- under a divider, **"Notification time: 09:00 · UTC"** with a **Change** button, then the line
  "We'll notify you on this date. No advance notifications.";
- at the bottom right, **Cancel** (text button) and **Add reminder** (filled button), the latter
  disabled until the text and the date are filled.

After **Add reminder**, the sheet closes and the new reminder appears in the Reminders block.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Add a one-time reminder about a contact (Priority: P1)

On Chandler's contact screen, in the Overview tab, the person taps **Add** on the Reminders block. A
sheet titled "Add a reminder", "About Chandler Bing", opens with the cursor in "What should we remind
you about?" and the keyboard up. They type "Ask how the new job is going", pick a date in the
calendar, leave Repeat on Once and the notification time as proposed, and tap **Add reminder**. The
sheet closes, the Reminders block shows the new reminder with its date and "Once", and a short
message confirms it was added.

**Why this priority**: Adding a reminder right after a conversation is the most common write on a
phone, and the first write of the contact screen.

**Independent Test**: On a contact with no reminders, add "Call about the flat" for next Monday,
Once: the instance holds the reminder, and the block lists it under All and Upcoming without leaving
the screen.

**Acceptance Scenarios**:

1. **Given** a contact that is not archived, **When** Add on the Reminders block is tapped, **Then**
   the sheet opens with the title, the "About {name}" line, the focus in the text field, Repeat on
   Once and the notification time at 09:00 in the person's own time zone.
2. **Given** the sheet, **When** the text or the date is empty, **Then** Add reminder is disabled and
   announced as such.
3. **Given** a text and a date, **When** Add reminder is tapped, **Then** the reminder is sent to the
   instance, the button shows that it is working and cannot be tapped twice, and on success the
   sheet closes, the Reminders block reloads and shows it, and a confirmation is shown and announced.
4. **Given** the sheet, **When** Cancel, the dimmed background, the system back or a downward swipe
   closes it, **Then** nothing is sent, what was typed is dropped, and the focus returns to Add.
5. **Given** an archived contact, **Then** Add is not shown on the Reminders block, as on the web.

---

### User Story 2 - Make it repeat (Priority: P1)

In the sheet, the person opens **Repeat** and picks Weekly, Monthly or Yearly. A line appears under it
to say how often, with a number they can change: "Every [1] month". They set 3, and the reminder is
told every three months from the chosen date.

**Why this priority**: Birthdays aside, most reminders about people come back (call every month,
anniversary every year). The API and the web offer it.

**Independent Test**: Add "Anniversary with Monica", yearly, every 1 year: the instance answers a
yearly reminder; the block shows "Every year".

**Acceptance Scenarios**:

1. **Given** Repeat on Once, **Then** no "every" line shows.
2. **Given** Repeat on Monthly, **Then** "Every [1] month" shows; at 3 it reads "Every [3] months",
   with the plural of the person's language.
3. **Given** a number outside 1 to 99 or empty, **Then** the line says what is accepted and Add
   reminder stays disabled.
4. **Given** Repeat set back to Once, **Then** the line hides and the number is not sent.

---

### User Story 3 - Choose when to be notified (Priority: P2)

The line "Notification time: 09:00 · Europe/Paris" shows when the reminder will be told on its day.
**Change** opens the time and the time zone: the time with the phone's own time picker, the time zone
from a searchable list, the person's own Monica time zone first. **Done** folds them back into the
line.

**Why this priority**: The default (09:00, own zone) fits most reminders; changing it is less common.

**Independent Test**: Change the time to 18:30 and the zone to America/New_York, add the reminder:
the instance holds 18:30 in New York.

**Acceptance Scenarios**:

1. **Given** the sheet, **Then** the line shows 09:00 and the person's own time zone, as the web does.
2. **Given** Change is tapped, **Then** the time and time zone controls show and Change reads Done;
   TalkBack announces it as expanded.
3. **Given** a new time and zone, **When** Done is tapped, **Then** the line shows them, and they are
   sent with the reminder.
4. **Given** the person's own time zone cannot be read, **Then** the phone's time zone is proposed.

---

### User Story 4 - Understand a refusal (Priority: P2)

When the instance refuses or cannot be reached, the sheet stays open with everything typed, and says
why, next to the field concerned when there is one.

**Why this priority**: A write that fails silently, or loses what was typed, breaks trust.

**Independent Test**: Offline, fill the sheet and tap Add reminder: the sheet stays, keeps the text,
and says the instance cannot be reached; back online, Add reminder succeeds.

**Acceptance Scenarios**:

1. **Given** no connection, **When** Add reminder is tapped, **Then** the sheet says the instance
   cannot be reached, keeps what was typed, and Add reminder can be tapped again.
2. **Given** a once reminder dated today whose time has passed, **When** the instance refuses it,
   **Then** the message the instance gives shows under the date or time it names.
3. **Given** any refusal naming a field (name, starts_on, interval, time, timezone), **Then** its
   message shows under that field, and TalkBack announces it.
4. **Given** the contact was deleted or moved meanwhile, **Then** the sheet says the contact cannot be
   found, closes, and the contact screen shows its "not found" state.
5. **Given** the session has ended, **Then** the usual sign-out flow runs, as on other screens.
6. **Given** a key or vault the instance does not allow to write, **Then** the sheet says the
   instance refused the change.

---

### Edge Cases

- A date before today cannot be picked: the calendar starts at today, in the chosen time zone's
  today as the instance reads it; a refusal from the instance is shown anyway (Story 4).
- Text longer than 255 characters: the field stops at 255 and shows the count near the limit.
- Text made of spaces only counts as empty.
- Largest font and display size: the sheet scrolls; Date and Repeat stack instead of sitting side by
  side; buttons stay reachable above the keyboard.
- Rotation or the app going to the background: what was typed is kept.
- The Reminders block was showing its offline copy: after a successful add, it reloads from the
  instance; offline, the add is refused as in Story 4 and nothing is written to the copy.
- Two quick taps on Add reminder send one reminder.
- The reminders filter selected (for example Overdue) stays selected after the add; the new reminder
  shows under All and under its own filter.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: The Add button of the Reminders block on the contact's Overview MUST be active and open
  the add sheet, for contacts that are not archived; for archived contacts it MUST NOT be shown.
  Every other write control of the contact screen stays as specified in `specs/009-contact-page`.
- **FR-002**: The sheet MUST be a modal sheet from the bottom, following the design: handle, tinted
  reminder icon, title "Add a reminder", line "About {contact name}", the fields below, then Cancel
  and Add reminder at the bottom end.
- **FR-003**: The sheet MUST ask for: what to be reminded about (required, at most 255 characters),
  the date (required, today or later, picked in a calendar), Repeat (Once, Weekly, Monthly, Yearly;
  Once by default), and when Repeat is not Once, how many weeks, months or years between two dates
  (1 to 99, 1 by default).
- **FR-004**: The sheet MUST show the notification time, 09:00 in the person's own Monica time zone by
  default, with Change / Done to pick another time and time zone.
- **FR-005**: Add reminder MUST stay disabled while the text (trimmed) or the date is empty or the
  number of the "every" line is invalid.
- **FR-006**: Adding MUST send the reminder to the instance once per tap, show progress, and on
  success close the sheet, reload the Reminders block, and confirm with a message read by TalkBack.
- **FR-007**: On a refusal or an unreachable instance, the sheet MUST stay open with what was typed,
  show the instance's message under the field it names (or above the buttons otherwise), and allow
  another try. A contact not found, or a session ended, follows FR-013 of `specs/009-contact-page`.
- **FR-008**: Closing the sheet (Cancel, background, back, swipe) MUST send nothing, drop what was
  typed, and return the focus to the Add button. Closing MUST NOT be possible while the reminder is
  being sent.
- **FR-009**: What was typed MUST survive rotation and the app going to the background.
- **FR-010**: Writing MUST reach the instance first (Principle VIII): no reminder is kept or queued on
  the phone, and the offline copy is only replaced by the instance's next answer. This feature uses
  the "action that writes" exception for the sheet itself.
- **FR-011**: Every text MUST be in English and French, reusing the web's wording and translations
  ("Add a reminder" / "Ajouter un rappel", "About :name" / "À propos de :name", "What should we remind
  you about?", "Ask how the new job is going", "Date", "Repeat", "Once", "Weekly", "Monthly",
  "Yearly", "Every :count month|Every :count months"..., "Notification time:", "Change", "Done",
  "Time", "Time zone", "We'll notify you on this date. No advance notifications.", "Cancel",
  "Add reminder"); the date and time show in the person's locale.
- **FR-012**: The sheet MUST meet the constitution's accessibility rules: it is announced as a dialog
  with its title, the title is a heading, every field has a visible label read by TalkBack with its
  required state, errors are announced and tied to their field, Repeat is announced as a menu with
  its value, the disabled Add reminder is announced as disabled, Change announces expanded or
  collapsed, every target is at least 48 by 48 dp, the order of focus follows the visual order, and
  "required" is written, not shown by colour alone.
- **FR-013**: The sheet MUST follow the Android frame of the design using the app's theme, in light
  and dark, with the platform's own sheet, date picker, time picker and menu.

### Key Entities

- **New reminder**: what it says, its first date, its repeat (once, weekly, monthly, yearly) and how
  many between two dates, its notification time and time zone; it is about one contact.
- **Contact**: the person the reminder is about: name (for "About ..."), archived or not.
- **Person's time zone**: the Monica user's own zone, proposed by default.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: From a contact screen, a person adds a one-time reminder in under 30 seconds, with no
  more than four taps besides typing.
- **SC-002**: A reminder added on the phone reads the same on the web page of the contact (text, date,
  repeat, time and zone), every time.
- **SC-003**: No reminder is ever added twice by a double tap, and nothing typed is lost when the
  instance refuses or cannot be reached.
- **SC-004**: The sheet passes Accessibility Scanner with no issue and can be filled and sent entirely
  with TalkBack and with a hardware keyboard, at the largest font size.

## Assumptions

- Only the Android frame is followed. Where the design and the web differ, the web's behaviour and
  wording win, as the constitution asks: the Repeat menu reads Once, Weekly, Monthly, Yearly (the
  design's "Every week"...), and the "every [n]" line of the web is added; the helper line is the
  web's fixed sentence, not the design's variant.
- The default time is 09:00, as the web (`Reminder::DEFAULT_TIME`); the default time zone is the one
  the instance gives for the person (`GET /me`), else the phone's.
- The time zone list is the phone's list of time zones, searchable; the instance validates the zone
  and names it in a refusal if it does not know it.
- Reminders that read a date on the contact (a birthday) are asked for on the field itself and are
  out of scope, as in the API.
- Editing, deleting and answering reminders, and adding reminders from the vault or a group, are later
  features.
- Whether the key or the vault allows writing is only known from the instance's answer; the Add button
  shows for every non-archived contact, as on the web.
