# Feature Specification: Add a Reminder from a Contact

**Feature Branch**: `2026-12-03-add-contact-reminder`

**Created**: 2026-12-03

**Status**: Draft

**Input**: User description: "ajoute la fiche sur android qui permet d'ajouter un reminder depuis la
fiche d'un contact via le bouton Add reminder, comme sur le design suivant:
https://claude.ai/code/artifact/45b40627-1cad-4283-9b91-b0cbc477b974 (Read the design's files from
that link. Match how it looks, using this codebase's own components and conventions.) Suis les normes
d'android pour cela."

**Builds on**: `specs/009-contact-page`, whose Reminders block on Overview shows an **Add** button
"shown but inactive" until the app writes (its FR-011). This feature turns that one button on. Every
other write control of the contact screen stays inactive.

**Design reference**: page `project/Contact.dc.html` of the design canvas above, Android frame
("11 Contact"): the Reminders card's **Add** button and the sheet it opens, "Add a reminder". The
iOS frame ("New Reminder") is not in scope.

**Web app reference**: `resources/views/app/vaults/reminders/form.blade.php`,
`app/Http/Controllers/App/Vaults/ContactReminderController.php` and
`app/Actions/CreateManualReminder.php` in the Monica repo. API:
`POST /api/v1/vaults/{vault}/contacts/{contact}/reminders` (`resources/docs/api/20-reminders.php`,
"Add a reminder") with `name`, `starts_on`, `cadence` (once, weekly, monthly, yearly), `interval`,
`time` and `timezone` (the person's own when left out). No new endpoint is needed.

### What the design shows

- In the Reminders card, at the end of its heading row, an outlined **Add** button. It opens the sheet.
- A **modal bottom sheet** over the contact screen, with a scrim and a drag handle. It holds, top to
  bottom:
  - a tinted square icon (the reminder icon), the title **"Add a reminder"** and under it
    **"About Chandler Bing"** (the contact's name);
  - an outlined text field **"What should we remind you about?"**, marked **required**, with the
    placeholder "Ask how the new job is going";
  - side by side, a **Date** field (required) and a **Repeat** menu: **Once** (default), **Every
    week**, **Every month**, **Every year**;
  - under a divider, **"Notification time: 09:00 · <time zone>"** with a **Change** text button, and a
    helper line: "We’ll notify you on this date. No advance notifications." for Once, or "We’ll notify
    you on this date, then every month. No advance notifications." (every week / every year likewise);
  - at the bottom right, a **Cancel** text button and a filled **Add reminder** button, inactive until
    the name and the date are filled.
- Once added, the sheet closes and the new reminder shows in the card.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Add a reminder about a contact (Priority: P1)

On a contact's screen, Overview tab, the person taps **Add** in the Reminders card. A bottom sheet
"Add a reminder", about this contact, slides up. They write what to be reminded about, pick a date
and how often it comes back, and tap **Add reminder**. The sheet closes, a short message says "The
reminder is added.", and the Reminders card shows the new reminder with its date and how often it
repeats, with the card's counts and the facts card's "Reminders" line brought up to date.

**Why this priority**: Remembering to get back to someone is Monica's core promise, and on a phone
the moment to set the reminder is right after talking to them. It is the first write from a contact's
page and the smallest useful one.

**Independent Test**: For Chandler Bing with no reminders, open his page, tap Add, type "Ask how the
new job is going", pick the 10th of next month, choose Every month, tap Add reminder: the sheet
closes, "The reminder is added." shows, and the card lists "Ask how the new job is going" with that
date and "Every month"; the web app shows the same reminder on his page.

**Acceptance Scenarios**:

1. **Given** a contact's Overview, **When** Add in the Reminders card is tapped, **Then** the "Add a
   reminder" sheet opens, titled with "About" and the contact's name, Repeat on Once, the time on
   09:00, and the focus on the first field.
2. **Given** the sheet with an empty name or no date, **Then** Add reminder is inactive and says why
   to accessibility services; **When** both are filled, **Then** it becomes active.
3. **Given** a filled sheet, **When** Add reminder is tapped, **Then** the button shows it is working
   and cannot be tapped twice, the reminder is sent to the instance with the name, the date, the
   cadence chosen (interval 1), the time and the time zone, and on success the sheet closes, "The
   reminder is added." is announced, and the Reminders card and the facts card show the instance's
   updated reminders.
4. **Given** Repeat is changed, **Then** the helper line under the time follows it ("We’ll notify you
   on this date, then every week. No advance notifications.").
5. **Given** the sheet, **When** Cancel is tapped, the scrim is tapped, the sheet is swiped down or
   system back is used, **Then** the sheet closes and nothing is sent.

---

### User Story 2 - Choose the date and the time with the phone's own pickers (Priority: P1)

The Date field opens the system's Material date picker, starting on today, where days before today
cannot be picked. **Change** next to the notification time opens the Material time picker, in the
phone's 12- or 24-hour format, starting on the current time of the reminder (09:00). The chosen date
and time show in the sheet in the phone's locale.

**Why this priority**: A reminder without a date cannot be made, and typing a date by hand is slow
and error-prone on a phone. Android people expect its own pickers.

**Independent Test**: Open the sheet, tap Date: the date picker shows today selected, yesterday
greyed out; pick a day, confirm: the field shows it. Tap Change, pick 18:30, confirm: the line reads
"Notification time: 18:30 · Europe/Paris" (or "6:30 PM" on a 12-hour phone).

**Acceptance Scenarios**:

1. **Given** the sheet, **When** the Date field is tapped (or activated with TalkBack or a keyboard),
   **Then** the date picker opens; **When** a day is confirmed, **Then** the field shows it; **When**
   the picker is dismissed, **Then** the field keeps what it had.
2. **Given** the date picker, **Then** days before today cannot be chosen.
3. **Given** the sheet, **When** Change is tapped and a time is confirmed, **Then** the notification
   line shows that time with the time zone.
4. **Given** today as the date, Once, and a time already past, **When** Add reminder is tapped,
   **Then** the sheet says "The time for this reminder has already passed today." under the time and
   keeps everything typed.

---

### User Story 3 - Fix what the instance refuses, or retry when it can't be reached (Priority: P2)

When the instance refuses the reminder, the sheet stays open with everything typed and shows the
instance's reason under the field it names (name, date, time), or above the buttons when it names
none (for example "This contact is archived, so a reminder about them would never be sent."). When
the instance cannot be reached or the phone is offline, the sheet stays open with everything typed
and says the instance cannot be reached; tapping Add reminder again retries.

**Why this priority**: Writes reach the instance first (constitution, Principle VIII). Losing what
someone typed because the train went into a tunnel is the failure people remember.

**Independent Test**: With the phone in airplane mode, fill the sheet and tap Add reminder: the sheet
stays, everything typed is kept, and a message says the instance can't be reached; turn the network
back on and tap Add reminder again: it is added once.

**Acceptance Scenarios**:

1. **Given** the instance answers that a field is invalid, **Then** its message shows under that
   field, the field is marked in error and announced, and the person can correct it and send again.
2. **Given** no connection, a timeout or a server error, **Then** the sheet stays open with its
   content and shows the matching message; nothing is added on the screen.
3. **Given** the session ends while the sheet is open (renewal refused), **Then** the app behaves as
   for every other request: back to sign-in, nothing kept.
4. **Given** the contact screen is showing its offline copy, **When** Add is tapped, **Then** the sheet
   opens as usual, and sending says the instance can't be reached (the reminder is never written to
   the copy alone).

---

### Edge Cases

- A name longer than 255 characters: the field stops at 255 and shows its count near the limit, as
  the instance takes no more.
- A name made only of spaces counts as empty: Add reminder stays inactive.
- The contact is archived: Add stays shown; the instance's refusal is shown in the sheet in its words.
- The person's time zone is not known to the app yet: the line shows the time alone and the reminder
  is sent without a time zone, so the instance uses the person's own.
- Rotation, dark theme, font size at 200% and a small screen: the sheet scrolls, the buttons stay
  reachable above the keyboard, and nothing typed is lost on rotation.
- The person taps Add reminder, then closes the app before the answer: the reminder may or may not
  have been added; the next refresh of the contact shows the truth.
- A reminder added for a later date with Once: it appears under All and Upcoming, not under Overdue
  or Today; the selected filter chip stays as it was and its count is updated.
- The reminder is added while the Reminders card shows a filter that hides it: the card stays on that
  filter, its counts change, and the confirmation still shows.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: The **Add** button of the Reminders card on Overview MUST be active and open the "Add a
  reminder" sheet; its accessible name MUST be "Add a reminder". Every other write control of the
  contact screen stays inactive as `specs/009-contact-page` says.
- **FR-002**: The sheet MUST be a Material modal bottom sheet over the contact screen, with a drag
  handle, the reminder icon, the title "Add a reminder", the line "About <contact name>", and close on
  Cancel, scrim tap, swipe down and system back without sending anything.
- **FR-003**: The sheet MUST hold, with the design's labels: "What should we remind you about?"
  (required, placeholder "Ask how the new job is going", up to 255 characters), "Date" (required),
  "Repeat" (Once, Every week, Every month, Every year; Once by default), the notification time
  (09:00 by default) with a Change button, and the helper line matching Repeat.
- **FR-004**: The date MUST be chosen with the Material date picker, which cannot select a day before
  today; the time MUST be chosen with the Material time picker in the phone's 12- or 24-hour format.
  Date and time MUST show in the phone's locale.
- **FR-005**: "Add reminder" MUST stay inactive while the name (spaces trimmed) or the date is empty,
  and MUST show progress and refuse a second tap while sending.
- **FR-006**: Sending MUST create the reminder on the instance for this contact with the name, the
  date, the cadence matching Repeat (once, weekly, monthly, yearly), an interval of 1, the time, and
  the time zone shown (left out when the app does not know it).
- **FR-007**: On success the sheet MUST close, "The reminder is added." MUST be shown and announced,
  and the Reminders card (list, chips and counts) and the facts card's Reminders line MUST show the
  instance's answer after the addition.
- **FR-008**: On a refusal, the sheet MUST stay open with everything typed, and show the instance's
  message under the field it names (name, date, time) or above the buttons otherwise.
- **FR-009**: Without a connection, on a timeout or a server error, the sheet MUST stay open with
  everything typed and say, in the app's existing words, that the instance can't be reached or
  answered unexpectedly; sending again MUST be possible. Nothing is written to the offline copy
  before the instance accepts it (Principle VIII exception: an action that writes).
- **FR-010**: Everything typed MUST survive rotation and a trip to the background while the sheet is
  open.
- **FR-011**: Every text of the sheet MUST be in string resources, in English and French, using the
  web app's words where it has them ("Ajouter un rappel", "Ajouter le rappel", "Une fois", "Le
  rappel est ajouté.", "Annuler").
- **FR-012**: The sheet MUST meet WCAG 2.2 AA on mobile: the title announced as a heading, every
  field with a visible label read by TalkBack together with "required" and its error, touch targets of
  at least 48 dp, focus moved into the sheet when it opens and back to Add when it closes, contrast at
  least 4.5:1 in light and dark themes, usable at 200% font size and with a keyboard or switch access.

### Key Entities

- **New reminder**: what it should say (name), the first date, how often it comes back (once, every
  week, every month, every year), the local time it is told at, and the time zone that time is read
  in. It is about one contact of one vault.
- **Reminder occurrence** (from `specs/009-contact-page`): what the Reminders card lists; the new
  reminder's first date appears as one once the instance answers.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: From a contact's Overview, a person adds a once-only reminder for a day next month in
  under 30 seconds and with at most 6 taps besides typing its name.
- **SC-002**: 100% of reminders added from the app appear, with the same name, date, repeat and time,
  on the contact's page in the web app.
- **SC-003**: Without a connection, 100% of attempts keep everything typed, and a retry once the
  connection is back adds the reminder exactly once.
- **SC-004**: Every refusal the instance can give (empty name, past date, past time today, archived
  contact) shows its reason in the sheet next to the field concerned.
- **SC-005**: A TalkBack user can open the sheet, fill every field, and add the reminder without
  sighted help; the Accessibility Scanner reports no issue on the sheet.

## Assumptions

- Only reminders written by hand (manual reminders) are added here. A reminder reading a date on the
  contact, such as a birthday, is set from that date on the contact's page in the web and is out of
  scope, as the API also says.
- Repeat offers the design's four choices with an interval of 1; the web's "Every so many" (every 3
  months) is out of scope for now.
- The time defaults to 09:00, the web's default, and the time zone is the person's own as Monica knows
  it (shown next to the time); changing the time zone from the sheet is out of scope.
- Closing the sheet with something typed discards it without asking, as the design shows no
  confirmation; the draft is not kept between two openings.
- Editing, deleting and answering reminders ("I remembered", "I forgot") stay inactive and are later
  features.
- The confirmation line "The reminder is added." is the web's; "Add a reminder" (title), "Add
  reminder" (button) and "Once" come from the web as well. The design's own lines ("What should we
  remind you about?", "Notification time", "Repeat", "Every week/month/year" and the helper line) are
  new to the app and translated into French for it.
- Writes need the network: no reminder is queued offline (constitution, Principle VIII).
