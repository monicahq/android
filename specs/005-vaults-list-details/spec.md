# Feature Specification: Vault Card Details

**Feature Branch**: `2026-11-30-vaults-list-details`

**Created**: 2026-11-30

**Status**: Draft

**Input**: User description: "dans une nouvelle branche, j'ai commité https://github.com/monicahq/monica/pull/8062
et mergé. ça ajoute des méthodes dont on a besoin pour afficher dans la liste des vaults les
informations manquantes."

**Builds on**: `specs/003-vaults-list` (the list and its cards) and `specs/004-offline-reading` (the
offline copy). `specs/003-vaults-list` FR-011 kept off the cards what the API did not return: when the
vault was last opened, faces of its contacts, and dates this month. Monica PR #8062
(`specs/167-vault-card-api` in the Monica repository) now returns them, so this feature adds them.

**Design**: `Vaults Android.dc.html` in the Claude Design project, frame "With vaults": the card
shows the opened line under the name, a row of faces, and two counts at the bottom.

**Web app reference**: `resources/views/app/vaults/index.blade.php` and
`app/ViewModels/Vaults/VaultsViewModel.php` (the web card), API `GET /api/v1/vaults?sort=recent`,
`GET /api/v1/vaults/{vault}/contacts/{contact}/avatar` (`resources/docs/api/05-vaults.php`,
`06-contacts.php`).

## Clarifications

### Session 2026-11-30

- Q: Are contact photos kept in the encrypted offline copy? → A: No. The copy keeps each face's
  identifier and name; offline, faces show initials. Online, photos show as usual.
- Q: The instance records a visit only from the web. Must this feature first let the app record
  visits? → A: No, accepted for now. A vault used only in the app says "Not opened yet"; recording app
  visits is a later Monica API change and a small app follow-up.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - See which vaults I use and what is coming up (Priority: P1)

A person opens the app and lands on their vaults, in the same order as on the web: the vault they
opened last comes first, vaults never opened come last. Under each vault's name, a line says when it
was last opened ("Opened 3 days ago", or "Not opened yet"). At the bottom of the card, a count says
how many dates the vault holds before the month is out ("Dates this month"), overdue ones included.

**Why this priority**: The order and the dates are what make the list useful every day: the vault a
person works in is at the top, and they see at a glance where something needs attention.

**Independent Test**: With an account of three vaults, open one on the web, leave one never opened,
and give one a reminder due this month and one overdue. The app lists the vaults in the web order,
each with the same opened line and the same date count as the web vaults page.

**Acceptance Scenarios**:

1. **Given** an account with several vaults, **When** the list is shown, **Then** the vaults appear
   in the same order as the web vaults page: last opened first, never opened last, ties in the
   account's arranged order.
2. **Given** a vault opened two hours ago, **When** its card is shown, **Then** it says "Opened 2
   hours ago" (relative to now, in the phone's language).
3. **Given** a vault never opened, **When** its card is shown, **Then** it says "Not opened yet".
4. **Given** a vault with two dates awaiting an answer this month (one overdue) and one next month,
   **When** its card is shown, **Then** the count reads 2 with the label "Dates this month".
5. **Given** a vault with no date this month, **When** its card is shown, **Then** the count reads 0.
6. **Given** the card, **When** TalkBack reads it, **Then** it says the name, the opened line, the
   number of contacts, the number of dates this month and whether it is the default, as one control.

---

### User Story 2 - Recognise a vault by the people in it (Priority: P1)

Each card shows up to four faces: the people added most recently to the vault, with their photo
when they have one, their initials otherwise. When the vault holds more people than the faces shown,
"and N more" follows. A vault with nobody in it says "Nobody in it yet".

**Why this priority**: Faces are the fastest way to tell vaults apart, and they are the most visible
part of the design that the list still misses.

**Independent Test**: With a vault of six contacts, two with a photo, the card shows four faces
(photos where there are some, initials otherwise) and "and 2 more". A vault with no contact shows
"Nobody in it yet".

**Acceptance Scenarios**:

1. **Given** a vault with six contacts, **When** its card is shown, **Then** four faces appear, newest
   first, followed by "and 2 more".
2. **Given** a face whose contact has a photo, **When** the card is shown, **Then** the photo appears
   in a circle.
3. **Given** a face whose contact has no photo, or whose photo cannot be loaded, **When** the card is
   shown, **Then** the contact's initials appear in its place, never a broken image.
4. **Given** a vault with three contacts, **When** its card is shown, **Then** three faces appear and
   no "and N more".
5. **Given** a vault with no listed contact, **When** its card is shown, **Then** it says "Nobody in it
   yet" instead of faces.
6. **Given** the faces, **When** TalkBack reads the card, **Then** the faces are not read one by one;
   the card says how many people the vault holds, as today.

---

### User Story 3 - The same card offline (Priority: P2)

Offline, the list shows the last copy with the new details: the order, the opened line, the faces
and the date count, as they were last answered, with the existing "not up to date" notice.

**Why this priority**: The constitution requires every screen to read offline, and the list already
does; the new details must not be the part that disappears offline.

**Independent Test**: Load the list online, go offline, relaunch: the cards show the same order,
opened lines, faces and counts, and the notice says since when.

**Acceptance Scenarios**:

1. **Given** the list was loaded online, **When** the app is launched offline, **Then** each card shows
   the opened line, faces and date count of the last answer, and the screen says it is not up to date.
2. **Given** the copy is shown offline, **When** a face had a photo, **Then** the face shows the
   contact's initials: photos are not kept in the offline copy.
3. **Given** the copy was made some time ago, **When** it is shown, **Then** the opened line is
   computed against now ("Opened 5 days ago" a few days later), not frozen at the time of the copy.

---

### Edge Cases

- **A vault opened only in the app**: the instance records a visit only when the vault is opened on
  the web, so a vault the person opens only in the app keeps saying "Not opened yet" and stays low in
  the list. Accepted for now: recording visits from the app is a later change to the Monica API first.
- **A visit in the future** (phone clock behind the instance's): the line says "Opened now"
  rather than a time to come.
- **Contacts the instance does not list** (partial or archived): never among the faces, as on the web;
  "and N more" still counts every contact the card counts, as the web does.
- **A photo that fails to load** (deleted since, network cut halfway): initials instead, no error.
- **A contact name that gives no initials** (empty or only symbols): a generic person shape.
- **Many dates**: large counts stay on one line and never push the card wider than the screen.
- **An older instance** that does not return the new details yet: the card shows what it has, as it
  does today (name, contacts, badge), with no empty opened line, no "Nobody in it yet" and no count,
  and the list keeps the order the instance answers.
- **Largest font size**: the opened line wraps, faces wrap to a new line when needed, counts stay
  readable; nothing is cut off.
- **Light and dark**: faces, initials and counts meet the contrast rules in both.

## Requirements *(mandatory)*

### Functional Requirements

**Order**

- **FR-001**: The list MUST show the vaults in the web order (last opened first, never opened last,
  then the account's arranged order), as the instance answers it.

**Card details**

- **FR-002**: Each card MUST show, under the vault's name, when the vault was last opened, relative to
  now ("Opened 3 days ago"), or "Not opened yet" when it never was.
- **FR-003**: Each card MUST show up to four faces in the order the instance gives them, each the
  contact's photo when there is one, otherwise their initials, otherwise a generic person shape.
- **FR-004**: When the vault holds more contacts than the faces shown, the card MUST add "and N more",
  where N is the number of contacts minus four, with plural forms.
- **FR-005**: A vault with no face MUST say "Nobody in it yet" in place of the faces.
- **FR-006**: Each card MUST show the number of dates awaiting an answer before the end of the month,
  overdue included, as the instance counts them, labelled "Dates this month".
- **FR-007**: The card MUST NOT show open tasks: the instance does not return them, and the web always
  shows zero because nothing writes a task yet.
- **FR-008**: The app MUST compute none of these values itself, except the "and N more" remainder and
  the relative wording of the opened line.

**Photos**

- **FR-009**: Photos MUST be requested with the existing session only, never by opening a browser, and
  a photo the instance refuses or cannot find MUST fall back to initials silently.
- **FR-010**: A photo MUST not be fetched again on every display while the instance says it is still
  valid (up to one hour).

**Offline**

- **FR-011**: The offline copy of the list MUST keep the order, the opened time, the faces (identifier,
  name) and the date count, and show them offline with the existing "not up to date" notice.
- **FR-011a**: Contact photos MUST NOT be stored in the offline copy nor anywhere else on the phone
  beyond the session's memory; offline, every face shows the contact's initials.
- **FR-012**: The opened line MUST be computed against the current time when shown, including from
  the offline copy.

**Accessibility and language**

- **FR-013**: Each card MUST remain one control. Its spoken label MUST include the name, the opened
  line, the number of contacts, the number of dates this month and the default status. Faces MUST be
  hidden from TalkBack individually.
- **FR-014**: Every new text MUST exist in English and French, reusing the web's wording and its French
  translations: "Opened :when" (Ouvert :when), "Not opened yet" (Pas encore ouvert), "Nobody in it yet"
  (Personne dedans pour l'instant), "and :count more" (et :count de plus), "Dates this month" (Dates
  ce mois-ci).
- **FR-015**: Faces, initials and counts MUST meet 4.5:1 contrast for text and 3:1 for the face
  outlines, in light and dark, and stay readable at the largest font size.

**Compatibility**

- **FR-016**: When the instance does not return a detail, the card MUST leave that detail out rather
  than show a wrong value (no "Not opened yet", no "Nobody in it yet", no "0" for a missing count).

### Key Entities *(include if feature involves data)*

- **Vault** (extended): adds when it was last opened (optional), up to four faces, and the number of
  dates awaiting an answer this month.
- **Face**: one recent contact of a vault: identifier, displayed name, and the address of its small
  photo (optional).

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: For every test account, the order, opened lines, faces and date counts in the app match
  the web vaults page of the same account at the same moment.
- **SC-002**: The list still shows its vaults within 2 seconds after sign-in in 95% of cases; photos
  may appear after the cards, without moving them.
- **SC-003**: Offline, 100% of the cards shown online show the same details from the copy, with the
  opened line still correct relative to now.
- **SC-004**: Every card state (photos, initials only, nobody yet, more than four, older instance)
  passes the automated accessibility checks in light and dark and at the largest font size.
- **SC-005**: No new text appears in English when the phone is in French.

## Assumptions

- The order changes from the account's arranged order (as `specs/003-vaults-list` decided while the
  API exposed no visits) to the web's order, which the instance now gives on request. This fulfils
  the assumption written in that spec.
- "Dates this month" uses the reader's month as the instance computes it (their timezone on the
  instance), not the phone's.
- "Open tasks" stays off the card until the web writes tasks and the API returns them; the date count
  appears on its own.
- The relative wording of the opened line follows the phone's language and the platform's usual
  relative time wording, as the web follows the person's language.
- Visits recorded from the app are out of scope (see Clarifications).
- Opening a vault in the app, creating a vault and the rest of the list behave as in
  `specs/003-vaults-list`; only the cards and the order change.
