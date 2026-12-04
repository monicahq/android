# Feature Specification: Contact Template Pages, Every Field Drawn by Type

**Feature Branch**: `2026-12-04-contact-template-pages`

**Created**: 2026-12-04

**Status**: Draft

**Input**: User description: "on doit pouvoir maintenant afficher dans la fiche d'un contact, l'ensemble
des informations suivantes: les differentes pages d'un template; quand on clique sur une page, voir
les sections, et dans chaque section, les champs. Voici comment afficher tous les champs possibles
dans l'app (on supporte bcp de type de champs): https://claude.ai/code/artifact/45b40627-1cad-4283-9b91-b0cbc477b974
— Read the design's files from that link. Match how it looks, using this codebase's own components
and conventions. Il faut pouvoir les représenter tous (sans le symbole violet de type "Text", qui est
affiché uniquement à titre indicatif)."

**Builds on**: `specs/009-contact-page`, Story 3. The contact screen already lists the template's
pages as tabs between Overview and Relationships, and each page already shows its sections and
fields, but every field is drawn the same way, as a label above plain text. This feature draws each
field **according to its type**, as the design shows, so every type the template editor offers
reads well on a phone.

**Design reference**: page `project/Contact tab.dc.html` of the design canvas above, Android frame
("13 Contact tab"). The purple monospace type tags (`text`, `select`, `heading`...) are annotations
for the reader of the design, not part of the screen, and are **not drawn**. The iOS frame, and the
compact top bar of that frame (the contact screen keeps its header as built in 009), are not in scope.

**Web app reference**: `resources/views/components/field-value.blade.php` (how the web reads each
type: label badge, chips, Yes/No, image thumbnail, relation link, alarm mark on a date with a
reminder), `resources/views/app/vaults/contacts/_section.blade.php`, `_field-rows.blade.php`,
`app/ViewModels/Vaults/ContactViewModel.php` (`reminderMarkOn()`), `app/Enums/FieldTypeEnum.php`
(the 22 types). API today: `GET /vaults/{vault}/contacts/{contact}/pages`
(`app/Http/Resources/ContactPagesResource.php`): for each field its label, type, sensitive and
hidden flags, the value as the web writes it, the raw input (`value`, `label_wording`, unknown year
or month), the file's name and web address, and the rows of a repeater.

### The field types and how each reads

| Type | Shown as (design, Android frame) |
|------|----------------------------------|
| text, select, radio, number, duration, date, recurring date | The value as the instance writes it, on one or more lines |
| date, recurring date with a reminder | The value, followed by a bell mark read out as "Reminder set" |
| textarea | The text with its line breaks |
| boolean | "Yes" or "No" in strong text ("Not recorded" when unanswered, like any empty field) |
| phone, email, url | The value as an underlined link with a round action icon (phone, mail, link); tapping it calls, writes or opens the address |
| phone, email, address with a label | The label ("Mobile", "Work", "Home"...) as a small outlined pill beside the field's name |
| multiselect | One outlined chip per choice, wrapping on several lines |
| address | The address on its lines, with a round place icon; tapping it opens the phone's maps app on that address |
| relation | A row with the linked person's face (initials on their colour) or a square record icon, the name in strong text, a line below ("Contact", or the kind of record), and a chevron; tapping a contact opens their page |
| file | A row with a small document tile carrying the extension (PDF, DOC...), the file's name, a line with its kind and size, and a chevron; tapping it opens the file |
| image, avatar | A square thumbnail of the picture; tapping it opens it full screen with its name and a close button |
| repeater | One bordered card per row, its first answer as the card's title and the other answers below in two columns, each a small label above its value |
| heading | A sub-heading inside the section |
| help | A muted line with an info icon |
| divider | A thin line across the section |

**Two repositories.** The pages answer lacks part of what the design draws, so this feature also
changes Monica (`../monica`) first, as the constitution requires: its JSON API, the MCP tool that
mirrors it, and the API documentation (Story 0, FR-M-001 to FR-M-012). The app's stories build on
those changes; until an instance has them, each field they concern keeps today's plain text drawing.

## Clarifications

### Session 2026-12-04

- Q: Empty fields: hide them as the design does, or show "Not recorded" as the web does? → A: Show
  every field, an empty one with "Not recorded", like the web.
- Q: Where do the missing API data come from? → A: This feature also adds them to Monica: the JSON
  API, the MCP tool that mirrors it, and the API documentation (Story 0).

## User Scenarios & Testing *(mandatory)*

### User Story 0 - The Monica API says how to draw each field (Priority: P1, prerequisite)

A program holding an API key (the Android app, the iOS app, a script) or an assistant through MCP
reads a contact's pages and receives, for each field, everything needed to draw it without guessing
from the formatted text: the chosen labels of a multiselect, the lines of an address, what the
reminder following a date does, who or what a relation points to, a file's kind, size and the address
of its content, and the heading, help and divider fields of each section in the template's order. It
can then fetch the content of a file or picture held by a contact's field with the same key. The
public API documentation and the MCP tool's description say all of it.

**Why this priority**: Every rich drawing of the app's stories 1 to 5 depends on it, and the
constitution forbids the app to work around a missing endpoint. Other clients (iOS, assistants) gain
the same.

**Independent Test**: On an instance with these changes, read the pages of a contact holding a
multiselect, an address, a birthday with a reminder, a relation to a contact and to a record, a PDF,
a photo, a heading, a help text and a divider: each field carries its new data, the heading, help and
divider sit in order among the fields; fetching the PDF's content with the same key returns the file;
the same read through MCP returns the same answer; the documentation page lists every new attribute
and the new route.

**Acceptance Scenarios**:

1. **Given** a multiselect with three choices, **When** the pages are read, **Then** the field lists
   the three chosen labels in the list's order.
2. **Given** an address, **Then** the field lists its lines as the web draws them.
3. **Given** a date driving an active reminder, **Then** the field carries the sentence the web shows
   in its tooltip; without an active reminder, nothing.
4. **Given** a relation to a contact, **Then** the field says it is a contact and gives its id, name,
   initials, colour and whether it is partial; to another record, its id, name and the name of its
   kind.
5. **Given** a file, image or avatar field, **Then** its file gives, besides its name, its MIME type,
   its size in bytes and the API address of its content.
6. **Given** the API address of a file's content, **When** it is read with a key of the same account,
   **Then** the file comes back with its type; with a key of another account, or for a file no field
   of that contact holds, **Then** not found.
7. **Given** a section holding a heading, a help and a divider, **Then** they appear among its fields
   in the template's order, with their type and their text, and no value.
8. **Given** a sensitive field the key may not read, **Then** none of the new data is given for it
   (no labels, lines, record, file or reminder).
9. **Given** the MCP tool reading contact pages, **Then** it answers exactly as the endpoint, and its
   description names the new data.
10. **Given** the API documentation, **Then** the contact pages page lists every new attribute, and a
    new entry documents the file content route with its answers.

---

### User Story 1 - Read every simple field the way it is meant (Priority: P1)

The person opens Chandler's contact and taps the "General" tab. Each section shows as a card headed
by its title. Inside, each field shows its name in a small muted line, then its value drawn by type:
a nickname or a job title as text (long values wrap), a gender or a language as the chosen label, a
height or a commute as the instance writes it, a birthday as the instance writes the date with a bell
when a reminder follows it, notes with their line breaks kept, "Has pets: Yes", "Smoker: No" and
"Organ donor: Not recorded", and interests as a row of chips ("Jokes", "Foosball", "Baywatch"...) wrapping
on as many lines as needed.

**Why this priority**: Text, choices, numbers, dates, booleans, notes and multiple choices are the
bulk of every template. Drawing them right is most of the value, and needs almost nothing new from
the API.

**Independent Test**: A contact whose "General" page holds a text, a select, a number, a date with a
reminder, a boolean set to no, an unanswered boolean, a textarea of three lines and a multiselect of
six choices: every value reads as in the table above, and the six chips show.

**Acceptance Scenarios**:

1. **Given** a text field holding a sentence longer than the screen, **Then** it wraps on several
   lines, never cut.
2. **Given** a textarea of three lines, **Then** the three lines show as written.
3. **Given** a boolean answered yes, no, or not answered, **Then** it reads "Yes", "No" (strong) or
   "Not recorded" (muted).
4. **Given** a multiselect with six choices, **Then** six chips show in the list's order, and TalkBack
   reads the field's name followed by the six choices.
5. **Given** a date field that drives a reminder, **Then** a bell follows the date and TalkBack reads
   "Reminder set"; a date without one shows no bell.
6. **Given** a field whose type the app does not know (added later on the instance), **Then** its name
   and the text the instance writes show, as today.

---

### User Story 2 - Reach the person from their page (Priority: P1)

On "Ways to connect", each phone number, email address and website shows as a link with a round
icon. Labels the person chose show as a pill beside the field's name ("Mobile", "Work",
"Personal", "Home"). Tapping a number opens the phone's dialer with it filled in; tapping an email
opens a new message to it; tapping a website opens it in the browser; tapping an address (shown on its
lines, with a place icon) opens the phone's maps app on it.

**Why this priority**: Calling, writing to or finding somebody is why one opens a contact on a phone.

**Independent Test**: A contact with two phones (Mobile, Work), an email, a website and an address
labelled Home: each shows its label pill; tapping the work number opens the dialer on that number,
nothing dialled; tapping the address opens a maps app on it.

**Acceptance Scenarios**:

1. **Given** a phone field, **When** it is tapped, **Then** the dialer opens with the number, and
   nothing is dialled.
2. **Given** an email field, **When** it is tapped, **Then** a new message to that address opens.
3. **Given** a url field without a scheme ("chandlerbing.example.com"), **When** it is tapped,
   **Then** it opens as a web address.
4. **Given** an address field, **Then** it shows on its lines, and **When** tapped, a maps app opens
   on it.
5. **Given** no app on the phone can handle the action, **Then** the screen says so instead of doing
   nothing.
6. **Given** a phone, email or address field with a label, **Then** the label shows as a pill beside
   the field's name and TalkBack reads it with the field.

---

### User Story 3 - See linked people and records (Priority: P2)

A relation field shows who or what it points to: a contact as their face (initials on their colour),
their name and a line "Contact"; another kind of record (an organization, a pet...) as a square icon,
its name and its kind. Tapping a contact of the vault opens their contact page; back returns here.

**Why this priority**: Relations tie the vault together, but they need the API to say what they point
to.

**Independent Test**: A contact whose "Partner" relation points to Monica Geller and whose
"Employer" points to an organization record: Monica shows with her initials, tapping her opens her
page; the organization shows with its kind.

**Acceptance Scenarios**:

1. **Given** a relation to a contact of the vault, **When** it is tapped, **Then** that contact's
   page opens.
2. **Given** a relation to a partial contact (no page of their own), **Then** the name shows without
   chevron and nothing opens.
3. **Given** a relation to a record that is not a contact, **Then** it shows with its kind, without
   chevron, until the app has a screen for such records.

---

### User Story 4 - See files and photos (Priority: P2)

A file field shows a document tile with its extension, its name, its kind and size ("PDF · 240 KB")
and a chevron; tapping it fetches the file and hands it to an app of the phone that opens that kind
of file. An image or avatar field shows the picture as a square thumbnail; tapping it opens it full
screen on a dark background, with its name and a close button.

**Why this priority**: Files and photos are less common in templates and need a new API route to
read their content.

**Independent Test**: A contact with a PDF lease and a photo: the lease shows "PDF", its name and
"PDF · 240 KB"; tapping it opens it in a PDF reader; the photo shows as a thumbnail and opens full
screen, closed by the close button or system back.

**Acceptance Scenarios**:

1. **Given** an image field, **Then** its thumbnail shows, and TalkBack reads "Open photo:" and its
   name.
2. **Given** the full-screen photo, **When** close or system back is tapped, **Then** the page shows
   again where it was.
3. **Given** a file field, **When** it is tapped, **Then** the file opens in an app of the phone; with
   no app for its kind, the screen says so.
4. **Given** a picture or file that cannot be fetched (offline, removed), **Then** the field still
   shows its name, and says the file cannot be opened right now.

---

### User Story 5 - Read repeating rows and the section's layout (Priority: P3)

A repeater (vaccines, past jobs...) shows each row as its own bordered card: the first answer as the
card's title ("Flu"), then the other answers in two columns, each a small label above its value
("Date 12/10/2026", "Dose 1", "Clinic Westchester Medical", "Next dose Every year"). Long answers
(notes, addresses) take the full width. Heading fields show as sub-headings inside the section, help
fields as a muted line with an info icon, and divider fields as a thin line.

**Why this priority**: Repeaters already show their rows today (as stacked label and value); headings,
help and dividers are presentation the template's author added and need the API to send them.

**Independent Test**: A contact with a "Vaccines" repeater of two rows: two cards titled "Flu" and
"COVID-19 booster", each with four answers in two columns.

**Acceptance Scenarios**:

1. **Given** a repeater with two rows, **Then** two cards show in the stored order, each titled by its
   first answer.
2. **Given** a row whose first answer is empty, **Then** the card takes its first filled answer as
   title.
3. **Given** a section holding a heading and a help field, **Then** the heading shows as a sub-heading
   announced as a heading by TalkBack, and the help line shows below it.
4. **Given** a divider field, **Then** a thin line separates the fields around it, and TalkBack skips
   it.

---

### Edge Cases

- **Empty fields**: every field of the template shows, an empty one with "Not recorded", as the web
  and today's app do (the design's "Empty fields stay hidden", its "Nothing in General yet" line and
  its "Add details" button are not followed). A page with no sections keeps the line built in 009.
- A boolean not answered is empty: it reads "Not recorded", like every empty field (the design's
  "Not set" is not used).
- A sensitive field the key may not read: its name shows with the hidden mark, as today, whatever its
  type.
- A very long value with no space (a URL, an email): it breaks anywhere rather than overflow.
- A multiselect whose chosen choices were since removed from the list: only the remaining ones show;
  none left means the field is empty.
- A relation to a contact deleted since: the field is empty (the instance no longer sends it).
- A repeater inside a repeater: the inner one shows as rows inside the outer card, same rules.
- A label pill longer than the space left: it shortens with an ellipsis; TalkBack reads it whole.
- Offline: values show from the kept copy as today; pictures and files are not kept, so thumbnails
  show a placeholder with the name, and opening a file says it is not available offline.
- At the largest font size, chips and pills wrap, and the two columns of a repeater card become one.

## Requirements *(mandatory)*

### Functional Requirements (Monica: API, MCP, documentation)

- **FR-M-001**: The contact pages answer MUST give, for a multiselect field, the labels of the chosen
  choices in the list's order.
- **FR-M-002**: It MUST give, for an address field, its lines as the web draws them.
- **FR-M-003**: It MUST give, for a date or recurring date field, the sentence describing the active
  reminder that follows it, as the web's mark says it, or nothing when there is none.
- **FR-M-004**: It MUST give, for a relation field, the record it points to: its kind (contact or
  another record), id, name, and for a contact its initials, colour and whether it is partial, for
  another record the name of its kind.
- **FR-M-005**: It MUST give, for a file, image or avatar field, the file's MIME type, size in bytes
  and the API address of its content, besides its name and web address.
- **FR-M-006**: It MUST list heading, help and divider fields among the fields of their section (and
  of a repeater's rows), in the template's order, with their type and their text (a heading's label,
  a help's text), no value, and flagged as holding no value, so a client that only draws values can
  skip them.
- **FR-M-007**: A new read-only API route MUST return the content of a file held by a field of a
  contact of the vault, to a key of the account, with its type and name, as the group file content
  route does; anything else (another account, another vault, a file not held by that contact) MUST
  answer not found. A file held by a sensitive field MUST be refused to a key without the sensitive
  fields scope.
- **FR-M-008**: Nothing already in the answer MUST change meaning or disappear, so clients built on
  it keep working; new data is added beside it.
- **FR-M-009**: A sensitive field the key may not read MUST carry none of the new data.
- **FR-M-010**: The MCP tool reading contact pages MUST answer as the endpoint (it mirrors it) and
  its description MUST name the new data. The file content route returns a file, not JSON, and gets no
  MCP tool, as the group file content route has none.
- **FR-M-011**: The public API documentation MUST describe every new attribute of the contact pages
  answer and document the file content route (address, scope, answers, errors), in the documentation
  pages' existing form.
- **FR-M-012**: Each change MUST be covered by Monica's feature tests (the answer per field type, the
  sensitive case, the file route's success and refusals), and follow Monica's own definition of done.

### Functional Requirements (Android app)

- **FR-001**: Each field of a template page MUST be drawn according to its type, as in the table
  "The field types and how each reads", inside a section card that keeps the design's look: muted
  field name above, value below, thin separators between fields.
- **FR-002**: The purple type annotations of the design MUST NOT be drawn.
- **FR-003**: A field of a type the app does not know, or whose API data is missing, MUST fall back to
  its name and the instance's text, so the screen never breaks and nothing is invented.
- **FR-004**: The value text MUST stay the instance's own (dates, numbers, durations, choices in the
  person's language and format); the app MUST NOT reformat a value.
- **FR-005**: Phone, email, url and address fields MUST open the matching app of the phone (dialer
  with the number filled in, new message, browser, maps) and MUST say so when no app can.
- **FR-006**: The label of a phone, email or address field MUST show as a pill beside the field's
  name.
- **FR-007**: A date or recurring date driving a reminder MUST show a bell mark, read out as "Reminder
  set".
- **FR-008**: A relation to a non-partial contact of the vault MUST open that contact's page; other
  relations MUST show without opening anything.
- **FR-009**: A file field MUST show its extension, name, kind and size, and open the file in an app
  of the phone when tapped; an image or avatar field MUST show a thumbnail and open it full screen
  with its name and a close control.
- **FR-010**: A repeater MUST show one card per row in the stored order, titled by its first filled
  answer, the other answers in two columns (one at large font sizes).
- **FR-011**: Heading, help and divider fields MUST show as a sub-heading, a muted info line and a thin
  line, in the template's order, once the API sends them.
- **FR-012**: Every field of the template MUST show, an empty one with "Not recorded" (muted), as on
  the web; a sensitive field the key may not read keeps its hidden mark.
- **FR-013**: Write controls of the design (Edit) MUST be shown but inactive, as the contact screen's
  other write controls are.
- **FR-014**: The template pages MUST stay readable offline under Principle VIII as built in 009: the
  values come from the kept copy; pictures and file contents are not kept in it, and say so when
  asked for offline.
- **FR-015**: Every new text ("Yes", "No", "Reminder set", "Open photo: %s", "Close photo",
  "No app can open this", "Not available offline"...) MUST exist in English and French, reusing the
  web's wording and French translations where they exist.
- **FR-016**: The page MUST meet the constitution's accessibility rules: each field read as one item
  (name, label pill, value) except where its parts act on their own; links, relations, files and
  thumbnails announced as buttons with what they do; headings announced as headings; the bell and
  icons described or hidden as decoration; touch targets at least 48 by 48 dp; nothing relies on
  colour alone; light and dark themes.
- **FR-017**: Reading a page MUST NOT change anything on the instance.

### Key Entities

- **Field**: name, type, sensitive and hidden flags, the instance's text, and per type: raw value
  (phone, email, url, boolean), label (phone, email, address), chosen labels (multiselect), address
  lines, reminder mark (dates), linked record (relation), file (name, kind, size, content), rows
  (repeater), text (heading, help).
- **Layout field**: a heading, help or divider placed among a section's fields: type and text, no value.
- **Linked record**: what a relation points to: a contact (id, name, initials, colour, partial or not)
  or another record (id, name, its kind).
- **File**: name, extension, kind, size, and a way to read its content.
- **Repeater row**: its answers in order, each a field.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: Every one of the field types the template editor offers (text, textarea, number,
  boolean, url, email, phone, select, multiselect, radio, date, recurring date, duration, relation,
  file, image, avatar, address, repeater, heading, help, divider) has a drawing that matches the
  design's Android frame, checked by hand on one contact holding all of them.
- **SC-002**: From a contact's page, a person calls, writes to, or gets directions to the contact in
  one tap on the field.
- **SC-003**: Every value reads the same as on the web page of the same contact, in English and in
  French.
- **SC-004**: The page passes Accessibility Scanner with no issue and can be read entirely with
  TalkBack at the largest font size, with no text cut.
- **SC-005**: A contact read once online still shows every value offline after a relaunch, with the
  notice that it is not up to date.
- **SC-006**: Reading a contact's pages through the API and through MCP gives the same answer, and
  every new attribute and the new route are in the API documentation.

## Assumptions

- The Monica changes (Story 0) are made in the Monica repository, on its own branch and pull request,
  following its rules and Spec Kit, before the app's stories that use them. The app keeps today's
  plain text drawing on an instance that does not have them yet (FR-003).
- The relation's record gives no vault name: the design's "Contact · Personal" reads "Contact".
- An image field holds one picture (as on the web); the design's three photos in one field are
  illustrative, and several image fields of a section show side by side in the design's three-column
  grid.
- Pictures and file contents are fetched when shown or opened, not kept in the offline copy (size);
  the copy keeps names and every value as today.
- Records that are not contacts (entities) have no screen in the app yet; their relation rows open
  nothing until one exists.
- The design's sample data (Chandler Bing) is illustrative; labels, sections and fields come from the
  instance.
- Fields are read, never edited, in this feature.
- The contact screen's header, tabs and Overview stay as built in `specs/009-contact-page`.
