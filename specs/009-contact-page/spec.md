# Feature Specification: Contact Page

**Feature Branch**: `2026-12-03-contact-page`

**Created**: 2026-12-03

**Status**: Draft

**Input**: User description: "i now want to be able to visualize a contact, based on this design:
https://claude.ai/code/artifact/45b40627-1cad-4283-9b91-b0cbc477b974 — Read the design's files from
that link. Match how it looks, using this codebase's own components and conventions. It's important
to consider that everything here (tabs, fields, etc...) are based on templates, so it can be tricky to
render."

**Builds on**: `specs/007-people-list` (rows of People, faces, the vault's bottom bar) and
`specs/008-contact-search` (search results), whose rows open nothing "until the contact screen
exists". This feature is that screen, and turns those rows on.

**Design reference**: page `project/Contact.dc.html` of the design canvas above, Android frame
("11 Contact"). The iOS frame of the same page is not in scope.

**Web app reference**: `resources/views/app/vaults/contacts/show.blade.php`, `_page.blade.php`,
`_section.blade.php`, `_facts.blade.php`, `_reminders.blade.php`, `_immediate-family.blade.php`,
`_groups.blade.php`, `_timeline.blade.php`, and `app/ViewModels/Vaults/ContactViewModel.php`
(`pages()`, `sections()`, `headerFacts()`, `birthdayLine()`). API today:
`GET /vaults/{vault}/contacts/{contact}` (name, initials, colour, picture, age, favourite, partial,
archived, Me, template name, last in touch), `GET /vaults/{vault}/contacts/{contact}/pages` (added to
Monica on 2026-12-03, #8120: every page of the contact's template, its sections and each field with
its value as the web writes it), `.../contacts/{contact}/reminder-occurrences`, `.../relationships`,
`.../groups`, `GET /vaults/{vault}/life-events?contact=`.

### How a contact page is built (templates)

Nothing below the header is fixed by the app. Every contact renders from **one published version of
a template**, chosen per contact. That version decides:

- the **tabs** (the template's *pages*, with their labels and order), placed between the fixed
  **Overview** tab first and the fixed **Relationships** tab last, as the web does;
- on each page, the **sections** (blocks) in order, each with a title (its own override or the
  section's name);
- in each section, the **fields** in order, each with a label and a type among: text, textarea,
  number, boolean, url, email, phone, select, multiselect, radio, date, recurring date, duration,
  relation, file, image, avatar, address, repeater (rows of sub-fields);
- which fields are **highlighted** (repeated in the facts card at the top) and which are
  **sensitive** (hidden unless the key may read them).

Two contacts of one vault can therefore show different tabs, different sections and different
fields, and one contact stays on its version until somebody moves it. The app must draw whatever the
version says, without knowing any page, section or field in advance.

The instance writes each value the way the web page shows it (dates in the person's format, a choice
by its label, an address on its lines...), so the app shows that text and never formats a field
itself. This is what lets it draw a field type it has never seen.

**API additions still needed** (small, to be added to the Monica API first, see Assumptions): the
pages answer does not say which fields are highlighted, nor a section's icon, colour and "collapsed
by default", and the relationships answer gives no age for the people linked. Until it does, the
facts card shows no highlighted field, sections show a neutral icon, every section is open, and
family members show without their age.

## Clarifications

### Session 2026-12-03

- Q: The API could not read a contact's template content. How to handle the template tabs? → A: The
  Monica API was updated: `GET /vaults/{vault}/contacts/{contact}/pages` now gives the pages,
  sections and fields with their values. Every tab is in scope.
- Q: Which of the design's write actions (Edit, Add, Add to a group, Life event, More options,
  "I remembered" / "I forgot") are in scope? → A: Shown but inactive, as Search was on the dashboard
  before it was specified.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Open a contact and see who they are (Priority: P1)

From People (or a search result), the person taps a row. The contact screen opens with a top bar
(back arrow "Back to People", the contact's name). Below, a header shows the face: the picture when
there is one, else the initials on the contact's colour, with a star badge when the contact is a
favourite; the name as the screen's heading; and a line such as "58 years old · Family" (the age when
known, then the template name). Badges say "You" for the Me contact, "Partial contact" and "Archived"
when they apply.

Under the header, a facts card lists, one per row with an icon, a label and a value: the highlighted
fields of the contact's template once the API says which they are (up to the number the web shows,
"Not recorded" when empty), "Last in touch" ("16 years ago", or "never"), "Reminders" ("none
waiting" or "2 awaiting an answer") and "Template" with its name.

The top bar also carries the design's Edit button and More options menu, and the header the quick
actions (Story 4). Write controls are shown but inactive: they look and are announced as unavailable,
and do nothing.

**Why this priority**: Looking someone up right before seeing them is the main reason to open
Monica on a phone. Without this, rows of People lead nowhere.

**Independent Test**: In a vault holding Chandler Bing, favourite, born 08/04/1968, on the "Basic
contact" template: tap his row; the screen shows "Chandler Bing", the star, "58 years old · Basic
contact", and the facts card with his last in touch, reminders and template.

**Acceptance Scenarios**:

1. **Given** People lists Chandler, **When** his row is tapped, **Then** his contact screen opens with
   his name in the top bar and as heading.
2. **Given** a search result for Chandler, **When** it is tapped, **Then** the same screen opens.
3. **Given** the contact screen, **When** back is tapped (top bar or system back), **Then** the
   screen the person came from shows again, as it was.
4. **Given** a contact with no birthday, **When** the screen opens, **Then** the line shows the
   template name alone, with no age.
5. **Given** a contact with no picture, **Then** the initials show on the contact's colour, as on
   People.
6. **Given** a contact deleted, or moved out of the vault, since People was loaded, **When** the row
   is tapped, **Then** the screen says the contact cannot be found and offers to go back.

---

### User Story 2 - Read the Overview: reminders, family, groups, timeline (Priority: P1)

Under the facts card, a row of tabs starts with **Overview**, selected. Overview shows, in this
order, the blocks the web shows there, each as a card with a coloured icon and a heading:

- **Reminders**: filter chips All, Overdue, Today, Upcoming, each with its count; each reminder with
  its title, its date and how far it is ("01/12/2026 · yesterday"), how often it repeats ("Every
  month", "Once"), and an "Overdue" badge when it is. "Nothing due today." (or the web's line for the
  chosen filter) when none match.
- **Immediate family**: the contact's parents, children and current partners, as the web groups
  them ("Parents 2", "Children 2", "Current partner 1"), each with face, name and, once the API gives
  it, age. Tapping one opens their contact
  screen when they are a contact of the vault.
- **Groups**: each group the contact belongs or belonged to, with when ("Since 22/09/1994",
  "04/11/1999 to 06/05/2004") and a "Left" badge for a past membership.
- **Timeline**: the contact's life events, newest first, grouped by year with their count
  ("2 entries"), each with its icon, title, date, place, note and who took part ("With Jack, Erica,
  Monica"), and "See the whole timeline" when there are more than the first ones shown.

A block with nothing in it says so in the web's words instead of disappearing. Each block's write
button (Add, Add to a group, Life event) and the reminders' "I remembered" / "I forgot" are shown but
inactive.

**Why this priority**: Overview is the default tab and what the web shows first: what is coming up
and who surrounds the person. It only needs endpoints the API already has.

**Independent Test**: For Chandler, with one overdue and three upcoming reminders, two parents, two
children, a partner, three groups and five life events: Overview shows all four blocks as above;
tapping "Overdue" leaves only the overdue reminder.

**Acceptance Scenarios**:

1. **Given** the contact screen, **When** it opens, **Then** Overview is the selected tab.
2. **Given** reminders, **When** a filter chip is tapped, **Then** only matching reminders show and
   the chip is marked selected.
3. **Given** a family member who is a contact of the vault, **When** they are tapped, **Then** their
   own contact screen opens.
4. **Given** a family member known only by name (no record), **Then** their row shows but opens
   nothing.
5. **Given** a contact with no life events, **Then** Timeline says so in the web's words.
6. **Given** a vault where groups are not available on the instance, **Then** the Groups block is
   not shown.

---

### User Story 3 - Read the template's pages (Priority: P2)

After Overview, the tabs list the pages of the contact's template version, in its order, each with
its label and, like the web, the number of fields filled when there are some ("General 4", "Ways to
connect 4"). The last tab is **Relationships**, with the number of relationships. The tab row
scrolls sideways when the tabs do not fit, and stays pinned under the top bar while the page scrolls.

Selecting a template page shows its sections in order, each as a card headed by its title,
listing its fields: the label, then the value exactly as the instance writes it (dates in the
person's format, a choice by its label, an address on its lines, a relation by the linked name). A
repeating field (phone numbers, addresses...) shows each of its rows. A file, image or avatar field
shows the file's name. An empty field says "Not recorded", as the web does. A sensitive field the key
may not read says it is hidden. A page with no sections shows the web's line "This page has no
sections yet. What it asks about Chandler is decided on the template."

The Relationships tab lists every relationship of the contact, grouped by category, each with the
other person's face, name and role.

**Why this priority**: This is everything written about the person, and what differs most between
contacts.

**Independent Test**: Two contacts of one vault on two templates (one with pages General and Ways
to connect, the other with a single page Work): each shows its own tabs and sections; a phone and an
email field show their values; a date field shows in the person's format.

**Acceptance Scenarios**:

1. **Given** a contact on a template with three pages, **Then** the tabs are Overview, the three
   pages in the template's order, then Relationships.
2. **Given** two contacts on different templates or versions, **Then** each shows the tabs and
   sections of its own version.
3. **Given** a template page tab, **When** it is tapped, **Then** its sections and fields show, in
   the version's order.
4. **Given** a field type the app does not know (added later on the instance), **Then** its label
   shows with the value as the instance writes it, and the screen still works.
5. **Given** a repeating field with three rows, **Then** the three rows show, in the stored order.
6. **Given** a sensitive field the key may not read, **Then** its label shows with a hidden mark and no
   value.

---

### User Story 4 - Reach the contact in one tap (Priority: P3)

Under the header, a row of quick actions as in the design: **Call**, **Message**, **Email**. Each
uses the first phone number or email address the contact holds, and hands it to the phone's own app
(dialer, messages, mail). An action the contact has no value for is not shown.

**Why this priority**: A mobile-only convenience; it needs the template values (phone and email
fields), so it comes with or after Story 3.

**Independent Test**: A contact with a phone but no email: Call and Message show; Call opens the
dialer with the number filled in.

**Acceptance Scenarios**:

1. **Given** a contact with a phone number, **When** Call is tapped, **Then** the dialer opens with
   that number, nothing dialled yet.
2. **Given** a contact with several numbers, **Then** the first, in the template's order, is used.
3. **Given** no app can handle the action, **Then** the screen says so instead of doing nothing.

---

### User Story 5 - Read a contact offline (Priority: P2)

A contact screen opened online is kept on the phone (Principle VIII). Opened offline, it shows that
copy, every tab already loaded included, with the notice used elsewhere saying it is not up to date
and since when. Online, the copy shows at once and is replaced by the instance's answer.

**Why this priority**: Looking someone up right before meeting them often happens without network.

**Independent Test**: Open Chandler online, go offline, relaunch and open him from People: his
header, facts, Overview and the tabs loaded before show, with the "not up to date" notice.

**Acceptance Scenarios**:

1. **Given** a contact opened online, **When** opened offline, **Then** the copy shows with the
   notice and its date.
2. **Given** a contact never opened on this phone, **When** opened offline, **Then** the connection
   error shows, with a retry.
3. **Given** a tab never opened online, **When** selected offline, **Then** that tab shows the
   connection error alone; the rest of the screen stays.
4. **Given** the session ends, **Then** every kept contact copy is erased with the rest.

---

### Edge Cases

- A contact whose template version was deleted or whose template was renamed: the tabs follow what
  the instance answers; the template name shows as the instance writes it.
- A contact moved to another version while the screen is open: the next load shows the new tabs; a
  selected tab that no longer exists falls back to Overview.
- Very long names, labels and values wrap; nothing is cut at the largest font size.
- A contact with dozens of tabs: the tab row scrolls; every tab stays reachable with TalkBack and a
  keyboard.
- A section of a hundred repeater rows: every row the instance answers shows; the list scrolls.
- An image or file field: shows the file's name; opening or previewing files is out of scope.
- The Me contact: same screen, with the "You" badge.
- Partial contacts (opened from a relationship): same screen, with the "Partial contact" badge.
- The instance refuses (session ended): the usual sign-out flow, as on other screens.
- A family member, group or life event pointing at a contact of another vault: shown, never opened.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: Tapping a row of People, a result of Search, or a family member who is a contact of the
  vault MUST open that contact's screen.
- **FR-002**: The screen MUST show a top bar with a back action labelled "Back to People" (or to
  where the person came from) and the contact's name.
- **FR-003**: The header MUST show the picture or the initials on the contact's colour, a favourite
  star when the contact is a favourite, the name as the screen's heading, the age when the instance
  gives it and the template name, and the badges You, Partial contact and Archived when they apply.
- **FR-004**: The facts card MUST list the template's highlighted fields (once the API exposes them),
  then Last in touch, Reminders (count awaiting an answer) and Template, with the web's wording.
- **FR-005**: The tabs MUST be Overview first, then the pages of the contact's own template version
  in its order and with its labels, then Relationships; each tab shows a count where the web does.
- **FR-006**: The app MUST NOT assume any page, section or field: everything below the header except
  Overview and Relationships MUST come from the contact's template version as the instance answers it.
- **FR-007**: Overview MUST show the Reminders, Immediate family, Groups and Timeline blocks, each
  with the content, filters, empty lines and wording described in User Story 2.
- **FR-008**: A template page MUST show its sections in order with their titles, and each field with
  its label and the value text the instance gives, never re-formatted by the app; repeating fields
  show every row; file fields show the file's name; a type the app does not know MUST still show its
  label and the instance's text.
- **FR-009**: Sensitive fields the key may not read MUST say the value is hidden, never show it.
- **FR-010**: Quick actions Call, Message and Email MUST hand the contact's first phone number or
  email to the phone's own app, and MUST be absent when the contact holds no such value.
- **FR-011**: The design's write controls (Edit, More options, Add, Add to a group, Life event,
  "I remembered" / "I forgot") MUST be shown but inactive: drawn as unavailable, announced as
  disabled by TalkBack, and doing nothing when tapped.
- **FR-012**: The screen MUST be readable offline under Principle VIII: the last copy of each part
  loaded shows with the "not up to date" notice and its date, is replaced when the instance answers,
  and is erased with every other copy when the session ends. No exception is used.
- **FR-013**: Loading, error (with retry) and "not found" states MUST be shown for the whole screen,
  and each tab and Overview block MUST show its own loading and error without blanking the others.
- **FR-014**: Every text MUST be in English and French, reusing the web's wording and its French
  translations where they exist; dates and numbers follow the person's locale and date format.
- **FR-015**: The screen MUST meet the accessibility rules of the constitution: the name is a
  heading and each block title a heading; tabs are announced as tabs with their selected state;
  filter chips with their selected state; the favourite star and badges are read out in words;
  every touch target is at least 48 by 48 dp; nothing relies on colour alone (the Overdue badge is a
  word); the tab row and chips are reachable without swiping.
- **FR-016**: The screen MUST follow the design's look (Android frame) using the app's existing
  theme, faces, cards and stale notice: header on the page colour, facts and blocks as bordered cards,
  underlined selected tab, filled selected chip, coloured round icons per block, in light and dark.
- **FR-017**: Opening a contact MUST NOT change anything on the instance (reading is not logged as a
  consultation, per the API).

### Key Entities

- **Contact**: the person shown: name, picture or initials and colour, favourite, partial, archived,
  is it the Me contact, age, last in touch, template name and the template version it renders from.
- **Template version (structure)**: the published version a contact renders from; holds the pages.
- **Page**: a tab of the template: label, order, sections; plus the fixed Overview and Relationships.
- **Section**: a block on a page: title, fields in order.
- **Field**: label, type, sensitive, hidden, and the value this contact holds as the instance writes
  it; a file for file fields; rows of sub-fields for repeating fields.
- **Reminder occurrence**: title, date, how far, how often, overdue or not, answered or not.
- **Relationship**: the other person (contact of the vault or name only), their role, its category
  (immediate family among them).
- **Group membership**: group name, from and to dates, left or not.
- **Life event**: title, date, place, note, icon, the people who took part.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: From People, a person reaches any contact's details in one tap, and the header shows in
  under 1 second when a copy is kept on the phone.
- **SC-002**: Two contacts on two different templates each show exactly the tabs, sections and
  fields of their own template version, with no tab or field missing or invented, for every field
  type the API lists.
- **SC-003**: A contact opened once online can be read offline after a relaunch, with the notice
  that it is not up to date.
- **SC-004**: Every value shown reads the same as on the web page of the same contact, in English and
  in French.
- **SC-005**: The screen passes Accessibility Scanner with no issue and can be read and navigated
  entirely with TalkBack, including every tab and filter, at the largest font size.

## Assumptions

- Only the Android frame of the design is followed; the bottom bar of the vault stays as People shows
  it, with People selected.
- The design's sample data (Chandler Bing) is illustrative; labels, tabs and blocks come from the
  instance.
- "Life event" in the design's quick actions is a write, and follows FR-011.
- Dependency: the Monica API's contact pages answer gains, before the parts that use them are built,
  `is_highlighted` per field (facts card) and the icon, colour and `is_collapsed_by_default` of each
  section, and the age of each person in the relationships answer. Until then those parts fall back
  as described above; nothing is guessed from the values.
- Divider, heading and help fields are left out by the API and are not drawn.
- Loans, profiles, the family tree, version history, share links, merge, vCard and Markdown exports
  (web extras) are out of scope.
- Fields are read, never edited, in this feature; editing a section is a later feature.
- The reminders block uses the contact's reminder occurrences endpoint with the web's four filters
  (All, Overdue, Today, Upcoming); "history" is out of scope.
- Groups exist only on instances where they are switched on; the block hides otherwise.
- A copy kept offline is per instance and account, encrypted and erased as specified in
  `specs/004-offline-reading`.
