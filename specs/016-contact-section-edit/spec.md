# Feature Specification: Edit a Section of a Contact's Page

**Feature Branch**: `2026-12-07-contact-section-edit`

**Created**: 2026-12-07

**Status**: Draft

**Input**: User description: "je veux qu'on puisse maintenant éditer chaque section dans chaque onglet
de chaque contact. il faut un bouton d'édition avec le stylo dans chaque header. quand on clique
dessus, on doit afficher l'édition des champs de la section, correspondant au type du champ en
question. cette édition doit se faire dans un composant propre à ce design system et OS, propre à
android."

**Builds on**: `specs/009-contact-page` (the tabs of the contact's own template, between Overview and
Relationships) and `specs/011-contact-template-pages` (each field drawn by its type). Today every
section of those tabs is read only. This feature puts a pencil button in each section's header that
opens an editor for the fields of that section, one input per field suited to its type, and saves the
whole section at once, as the web's "Edit" / "Save this section" does.

**Web app reference** (Monica repo): `resources/views/app/vaults/contacts/_section.blade.php` (the
section's Edit button, its editing state, Cancel and "Save this section", the error notice on top),
`resources/views/components/field-input.blade.php` (the input of each of the 22 types),
`field-reminder.blade.php` (the reminder under a date), `field-repetitions.blade.php` (rows of a
repeating field), `app/ViewModels/Vaults/ContactViewModel.php` (`isEditable`: a section is editable
when one of its fields takes a value). API: `PUT /vaults/{vault}/contacts/{contact}/sections/{section}`
("Save a section of a contact", `ContactSectionController`, rules in `app/Helpers/FieldValueRules.php`),
which already takes every type, files as multipart, new choices of a multiple choice and the reminder
of a date, and `GET .../pages`, whose `input` gives each value back in the shape the save takes.

**What the API lacks.** The pages answer says what a field *holds*, not what it *offers*: the items
of a single, radio or multiple choice and of a label list, whether a list takes new choices, a
number's bounds, the kinds of file a field accepts, what a relation may point to, and how many rows a
repeating field allows. The web reads these from the template; a client of the API cannot. As the
constitution requires, this feature adds them to Monica first (Story 0, FR-M-001 to FR-M-009).

## Clarifications

### Session 2026-12-07

- Q: Which Android component holds the editor? → A: A full-screen dialog (Material 3), the platform's
  pattern for a form of several fields on a phone: a close button and the section's title in its top
  bar, "Save" at its end, the fields below in a scrolling column. Pickers inside it (date, time, choice,
  country, contact) are the platform's own dialogs and menus. Decided from the description ("a component
  of this design system and OS"); `/speckit-clarify` may revisit it.

## User Scenarios & Testing *(mandatory)*

### User Story 0 - The Monica API says what each field offers (Priority: P1, prerequisite)

A program holding an API key, or an assistant through MCP, reads a contact's pages and receives, for
each field that takes a value, what is needed to build its input without the template: the items it
can pick from, whether new ones can be typed, the bounds of a number, the kinds of file it takes, what
a relation may name, and how many rows a repeating field takes.

**Why this priority**: Without it the app cannot offer the choices of a select, a radio, a multiple
choice or a label, nor check a number or a file before sending it. The constitution forbids working
around a missing endpoint.

**Independent Test**: On an instance with these changes, read the pages of a contact whose template
holds a select, a radio, a multiselect taking new choices, a phone with a label list, a number from 0
to 300, an image field, a relation to contacts, a birthday with a reminder and a repeater of at most 5 rows:
each field carries
what it offers, in the order of its list; the same read through MCP gives the same answer; the API
documentation lists every new attribute.

**Acceptance Scenarios**:

1. **Given** a select, radio or multiple choice field, **When** the pages are read, **Then** it lists
   the items offered (id and label) in the order of its list, without the items switched off, but with
   an item switched off that the contact still holds, marked as such.
2. **Given** a multiple choice whose list takes new choices, **Then** the field says so.
3. **Given** an email, phone or address field, **Then** it lists the labels offered beside it and
   whether a wording of one's own can be typed.
4. **Given** a number field with bounds, **Then** it gives its minimum and maximum.
5. **Given** a file or image field, **Then** it gives the kinds of file it accepts and the
   largest size the instance takes.
6. **Given** a relation field, **Then** it says whether it names a contact or a record of a given kind
   (with that kind's id and name).
7. **Given** a repeating field, **Then** it gives the least and most rows it takes, and for each child
   field what it offers, as for any field.
8. **Given** a date or recurring date driving an active reminder, **Then** it gives that reminder's
   settings (frequency, interval, time, name) as Save a section takes them back.
9. **Given** a sensitive field the key may not read, **Then** it offers nothing more than today.
10. **Given** the MCP tool reading contact pages, **Then** it answers as the endpoint, and its
   description names the new data.

---

### User Story 1 - Edit a section's text, numbers and choices (Priority: P1)

On Chandler Bing's "General" tab, each section's header shows a pencil button next to its title. The
person taps it on "Work": a full-screen editor opens, titled "Edit Work", with a close button and
"Save". Each field of the section shows its own input, filled with what is stored: the job title in a
text field, notes in a multi-line field, the number of years in a field with a number keyboard, the
department as a drop-down of its list, the contract type as radio buttons, the skills as chips to tick
on and off, "Remote" as Yes / No buttons. The person changes the job title, ticks one more skill and
taps Save. The editor shows that it is saving, closes, and the "Work" section reads the new values.

**Why this priority**: These types make most of every template, and changing what is written on a
contact from the phone is the reason for this feature.

**Independent Test**: Open a contact whose section holds a text, a textarea, a number, a boolean, a
select, a radio and a multiselect; tap the pencil; change each value; save: the section reads the new
values, and the web page of the contact shows them too.

**Acceptance Scenarios**:

1. **Given** a section with at least one field taking a value, **Then** its header shows a pencil
   button, read by TalkBack as "Edit" followed by the section's title.
2. **Given** a section holding only headings, help texts and dividers, **Then** no pencil shows.
3. **Given** the pencil is tapped, **Then** a full-screen editor opens with the section's title, one
   input per field in the template's order, each filled with the stored value, and headings, help
   texts and dividers drawn in place as on the page.
4. **Given** each type, **Then** its input is the one listed in "Inputs by type" below.
5. **Given** changed values, **When** Save is tapped, **Then** the section is saved in one call, only
   the fields that changed are sent (the others keep their value), the editor closes and the section
   shows the values the instance returns.
6. **Given** nothing changed, **When** Save is tapped, **Then** the editor closes without calling the
   instance.
7. **Given** a field emptied, **When** saved, **Then** it is emptied on the instance and reads "Not
   recorded".
8. **Given** the instance refuses the save (a required field left empty, a number out of bounds, a
   value the instance rejects), **Then** the editor stays open with what was typed, each refused field
   shows the instance's message below it, a message on the whole section shows above the fields,
   TalkBack announces the error and focus moves to the first refused field.
9. **Given** a multiple choice whose list takes new choices, **When** the person types a new wording
   and adds it, **Then** it shows as a ticked chip and is created on save only.
10. **Given** a required field, **Then** its name says so and Save says which required field is empty
    before calling the instance.

---

### User Story 2 - Edit how to reach the contact and dates (Priority: P1)

On "Ways to connect", the person opens the editor: the email shows an email field with a label menu
beside it ("Personal", "Work", or a wording of one's own); the phone a field with a phone keyboard and
its label; the website a field with a web address keyboard; the address its parts (street, more,
city, region, postal code, country picked from a searchable list, P.O. box) and its label. On
"General", the birthday opens the system date picker, with "I do not know the year" below it (a recurring date), and a
"Remind me" switch that, turned on, offers how often (once, every week, month or year) and at what
time, as the web's box under a date does.

**Why this priority**: Phones, emails, addresses and birthdays are what people update most on a phone.

**Independent Test**: Change a contact's phone label from Mobile to Work, fix the postal code of their
address, set their birthday (a recurring date) to 19 April with an unknown year and turn on a yearly reminder: the page
reads the new values with the bell mark, and the contact's reminders list the new reminder.

**Acceptance Scenarios**:

1. **Given** an email, phone or url field, **Then** its text field opens the matching keyboard.
2. **Given** a field with a label list, **Then** a menu offers its labels and, when allowed, a wording
   of one's own.
3. **Given** an address, **Then** its parts show as separate fields and the country is picked from the
   instance's list of countries, searchable by name.
4. **Given** a date or a recurring date, **When** its field is tapped, **Then** the system date picker
   opens; for a recurring date, "I do not know the year" keeps day and month only; a date can be
   cleared.
5. **Given** a date or recurring date at the top of a section, **Then** a "Remind me" switch shows its current reminder,
   and turned on offers its frequency, interval and time (the system time picker); turned off, the
   reminder is removed on save and the date kept.
6. **Given** a duration, **Then** it is typed as hours and minutes and sent as minutes.

---

### User Story 3 - Edit repeating rows (Priority: P2)

A repeating field (phone numbers, vaccines, past jobs) shows each row as a card of its own inputs, with
a remove button, and an "Add a row" button below the last one. Rows keep their order; adding is
refused past the most rows allowed, removing below the least.

**Why this priority**: Many templates hold their phone numbers and emails as repeating rows, but the
simple fields above deliver value without them.

**Independent Test**: A contact with two phone rows: add a third, remove the first, change the second,
save: the page shows the two remaining rows in order with the new value.

**Acceptance Scenarios**:

1. **Given** a repeating field, **Then** each stored row shows as a card of inputs, in stored order.
2. **When** "Add a row" is tapped, **Then** an empty row appears and its first input takes focus.
3. **When** a row's remove button is tapped, **Then** the row goes, and TalkBack says which row was
   removed; nothing is removed on the instance until Save.
4. **Given** the most rows allowed are shown, **Then** "Add a row" is inactive and says why.

---

### User Story 4 - Link a person or a record, attach a file or a photo (Priority: P3)

A relation field shows who it names, with a button to change it and one to clear it. Changing it opens
a search of the vault's contacts (or of records of the field's kind), and the person picks one. A file
field shows its file with Replace and Remove; Replace opens the system's document picker. An image field
shows its thumbnail with Replace and Remove; Replace opens the system photo picker. The new
file is sent when the section is saved.

**Why this priority**: Relations and files are rarer in templates and need a search and an upload.

**Independent Test**: Set "Partner" to Monica Geller through the search, replace a photo with one from
the phone, remove a PDF, save: the page shows Monica, the new photo, and no PDF.

**Acceptance Scenarios**:

1. **Given** a relation field, **When** its change button is tapped, **Then** a search of the vault
   opens, limited to what the field may name, and the person picked shows in the field.
2. **Given** a file field, **When** Replace is tapped, **Then** the system document picker opens,
   limited to the kinds the field accepts; a file over the size the instance takes is refused before
   sending, with the reason.
3. **Given** an image field, **When** Replace is tapped, **Then** the system photo picker
   opens, without asking for any permission.
4. **Given** Remove is tapped on a file, **When** saved, **Then** the file is gone from the field.
5. **Given** the account cannot upload files right now, **Then** the field says so and offers no
   Replace, as the web does.

---

### Edge Cases

- **Leaving with changes**: close or system back on an editor holding changes asks to discard them
  ("Discard changes?", Keep editing / Discard); without changes it closes at once.
- **Offline, or the contact shown from its kept copy**: the pencils stay visible but inactive, and the
  screen says editing needs a connection (writes stay online, Principle VIII). Losing the connection
  while saving keeps the editor open with what was typed and says the save did not reach the instance.
- **Rotation, the app sent to the background, process death**: what was typed is kept.
- **Sensitive field the key may not read**: shown with its hidden mark, not editable, never sent.
- **Contact changed on the web meanwhile**: the save writes what was sent; fields not changed in the
  editor are not sent, so they are not overwritten.
- **Contact deleted, or moved to another template meanwhile**: the save is refused; the editor says
  the section no longer exists and closes, and the contact's page reloads.
- **A field of a type the app does not know**: shown read-only in the editor with its current value,
  and never sent.
- **An item switched off in its list but held by the contact**: it shows picked, marked as no longer
  offered, and can be unpicked but not picked again.
- **Two sections**: only one editor is open at a time.
- **Largest font size**: inputs, chips and radio rows wrap; nothing is cut.
- **Saving twice**: Save is inactive while a save is in progress.

## Requirements *(mandatory)*

### Inputs by type

| Type | Input in the editor |
|------|---------------------|
| text | One-line text field |
| textarea | Multi-line text field that grows with its text |
| number | Text field with the number keyboard, bounds shown in its supporting text |
| duration | Two number fields, hours and minutes |
| boolean | Two segmented buttons, Yes and No; neither picked when unanswered, and a picked one can be unpicked |
| url, email, phone | Text field with the web address, email or phone keyboard |
| email, phone, address with labels | A label menu beside it: the list's labels, and a wording of one's own when allowed |
| select | Drop-down menu of the list, with an empty choice when not required |
| radio | Radio buttons, one row per item |
| multiselect | Filter chips, one per item; "Add a choice" when the list takes new ones |
| date, recurring date | Read-only field opening the system date picker and a clear button; for a recurring date "I do not know the year"; at the top of a section, the "Remind me" switch and its frequency, interval and time |
| address | Fields for each part, a searchable country list, its label |
| relation | The contact or record named, Change (search of the vault) and Clear |
| file | The file's name, kind and size, Replace (system document picker) and Remove |
| image | Its thumbnail, Replace (system photo picker) and Remove |
| repeater | One card of inputs per row, remove per row, "Add a row" |
| heading, help, divider | Drawn as on the page, not editable |
| avatar | Its thumbnail, not editable: the instance takes no value for it in a section (the photo is changed from "Edit contact", spec 014) |

### Functional Requirements (Monica: API, MCP, documentation)

- **FR-M-001**: The contact pages answer MUST give, for a select, radio or multiple choice field, the
  items it offers (id, label) in the list's order, and an item switched off only when the contact holds
  it, marked as switched off.
- **FR-M-002**: It MUST say, for a multiple choice field, whether its list takes new choices.
- **FR-M-003**: It MUST give, for an email, phone or address field, the labels offered beside it and
  whether a wording of one's own is taken.
- **FR-M-004**: It MUST give a number field's minimum and maximum when it has them.
- **FR-M-005**: It MUST give, for a file or image field, the kinds of file it accepts, the
  largest size the instance takes, and whether the account can upload files right now.
- **FR-M-006**: It MUST give, for a relation field, whether it names contacts or records of a kind,
  with that kind's id and name; and the vault's search MUST be able to look among those only.
- **FR-M-007**: It MUST give, for a repeating field, the least and most rows it takes, and the same
  offer for each child field.
- **FR-M-008**: It MUST give, for a date or recurring date driving an active reminder, that reminder's
  settings (cadence, interval, time, timezone, name) in the shape the save takes.
- **FR-M-009**: None of it MUST be given for a sensitive field the key may not read; nothing already in
  the answer may change meaning; the MCP tool MUST answer as the endpoint with a description naming the
  new data; the public API documentation MUST describe each new attribute; Monica's feature tests MUST
  cover each, and the change follows Monica's own definition of done.

### Functional Requirements (Android app)

- **FR-001**: Each section of a template tab holding at least one field that takes a value MUST show a
  pencil button in its header, with a touch target of at least 48 by 48 dp, named "Edit" and the
  section's title for TalkBack.
- **FR-002**: The pencil MUST open a full-screen editor (Material 3 full-screen dialog) titled with the
  section, holding a close button and Save, and the section's fields in the template's order, each with
  the input of "Inputs by type", filled from the stored value.
- **FR-003**: Pickers MUST be the platform's own: date and time pickers, menus, the system photo picker
  and document picker. The app MUST NOT ask for a storage or media permission.
- **FR-004**: Save MUST write the section in one call to the instance, sending only fields whose value
  changed (and their label, unknown year, reminder or new choices), and files as a multipart upload.
- **FR-005**: After a successful save, the editor MUST close and the section MUST show the instance's
  new values; the kept offline copy MUST be updated with them.
- **FR-006**: A refused save MUST keep the editor open with what was typed, show each message of the
  instance under its field and a section-wide message above the fields, announce it to TalkBack and
  move focus to the first refused field.
- **FR-007**: The app MUST check before sending what it can know (a required field empty, a number out
  of bounds, a file too large or of a kind not accepted) and say so on the field, without calling the
  instance.
- **FR-008**: Closing an editor holding changes MUST ask to discard them; without changes it closes.
- **FR-009**: What was typed MUST survive rotation and process death.
- **FR-010**: Offline, or while the contact shows its kept copy, the pencils MUST be inactive and the
  screen MUST say editing needs a connection; nothing is queued for later.
- **FR-011**: A sensitive field the key may not read, and a field of a type the app does not know, MUST
  show read-only in the editor and never be sent.
- **FR-012**: A date or recurring date at the top of a section MUST offer its reminder (on or off, frequency, interval,
  time) as the web does, sent with the save.
- **FR-013**: A repeating field MUST allow adding, removing and editing rows within the bounds the
  instance gives, sending rows in order with their ids.
- **FR-014**: A relation field MUST be set through a search of the vault limited to what it may name,
  and can be cleared.
- **FR-015**: On an instance without Story 0, the fields needing its data (select, radio, multiselect,
  labels, relation, file, image, repeater, and a date's reminder) MUST show read-only in the editor; the others stay
  editable.
- **FR-016**: Every new text MUST exist in English and French, reusing the web's wording and French
  translations where they exist ("Edit", "Save this section", "Cancel", "I do not know the year",
  "Remind me", "Add a row", "Discard changes?"...).
- **FR-017**: The editor MUST meet the constitution's accessibility rules: each input labelled with its
  field's name, required and error state announced, help text read with its input, radio and chip
  groups announced as groups with their state, touch targets of 48 dp, nothing by colour alone, light
  and dark themes, largest font size without cut text.
- **FR-018**: Opening the editor MUST NOT change anything on the instance; only Save writes.

### Key Entities

- **Section being edited**: its id, title, and its fields with their stored and typed values.
- **Field offer**: what a field accepts: items (id, label, switched off), new choices allowed, labels
  and own wording allowed, number bounds, accepted file kinds and largest size, relation target,
  least and most rows.
- **Typed value**: per field, the value in the shape the save takes, its label, unknown year or month,
  reminder, new choices, chosen file, rows.
- **Field error**: the field it belongs to and the instance's or the app's message.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: Every type that takes a value in a section (18 of the 22 template types) can be changed from the
  phone, checked by hand on one contact holding all of them, and the web shows the same values after.
- **SC-002**: Changing one value of a section takes at most four taps from the contact's tab (pencil,
  field, change, Save) for text, choice and yes/no fields.
- **SC-003**: A save the instance refuses loses nothing typed, in 100% of cases.
- **SC-004**: The editor passes Accessibility Scanner with no issue, and a whole section can be edited
  and saved with TalkBack alone at the largest font size.
- **SC-005**: Fields not changed in the editor are never sent, so a value changed on the web meanwhile
  is never overwritten by an untouched field.
- **SC-006**: Reading a contact's pages through the API and through MCP gives the same field offers,
  and each is in the API documentation.

## Assumptions

- "Each section in each tab" means the sections of the contact's template tabs. Overview (reminders,
  family, groups, life events) and Relationships are not template sections: their blocks keep their own
  add actions, out of scope here. The name, photo and template keep the edit screen of 014.
- The Monica changes (Story 0) are made in the Monica repository, on its own branch and pull request,
  before the app's stories needing them (FR-015 covers instances without them).
- Who may edit is decided by the instance: the app shows the pencil, and a refusal is shown like any
  other refused save.
- A section is saved whole, as on the web; there is no per-field save and no saving while typing.
- Countries come from the instance's existing list of countries; contacts and records from the vault's
  existing search.
- Files picked are sent with the save only; nothing is uploaded before Save.
- Unit tests cover the editor's ViewModel (filling, change tracking, what is sent, checks, errors,
  offline) and the repository; the screen stays stateless and is checked with previews and by hand, as
  the constitution requires (no UI tests).
