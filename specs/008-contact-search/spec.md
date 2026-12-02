# Feature Specification: Contact Search

**Feature Branch**: `2026-12-02-contact-search`

**Created**: 2026-12-02

**Status**: Draft

**Input**: User description: "fais en sorte que la recherche fonctionne pour les contacts."
(make search work for contacts)

**Builds on**: `specs/006-vault-detail` (the dashboard's top bar, where Search is shown but inactive)
and `specs/007-people-list` (faces, rows and the search field of People). This feature turns the
dashboard's Search button on.

**Web app reference**: `resources/views/app/vaults/search/index.blade.php` and `_row.blade.php`,
`app/ViewModels/Vaults/SearchViewModel.php`, `app/Actions/SearchRecords.php`, the shell's "Search
this vault" button in `resources/views/layouts/shell.blade.php`. API: `GET /api/v1/vaults/{vault}/search`
with `query`, `scope` (vault, account), `group`, `page`, `per_page` (`resources/docs/api/21-search.php`).

**How it differs from the People search**: People's field filters the list by name and nickname only.
The vault search looks for every word typed in names, in the values written on a contact, and in the
names of the people linked to them ("Schrute Farms" finds Dwight through his employer). It is the same
search as the web's Search page.

## Clarifications

### Session 2026-12-02

- Q: Offline, what does the search screen do? → A: It searches the copy of People already kept on
  the phone (names and list columns of the people loaded), says the results are partial and since
  when, and asks the instance again once back online. Nothing more is stored for search.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Find a contact from anything written on them (Priority: P1)

From a vault's dashboard, the person taps Search in the top bar. A search screen opens with the
keyboard up, a field labelled "Search for" with the hint "A name, a word, a detail", and under it the
web's line "Looks in names, field values, life event descriptions, and the names of linked people and
records." Before anything is typed, it says "Nothing searched yet". The person types "farms". After a
short pause in typing, the instance is asked and the people found are listed, best match first, under
a line such as "1 result for “farms” in this vault". Each row shows the contact's face (initials), the
name, and when the words were found elsewhere than in the name, where: the label of the value and its
text ("Employer · Schrute Farms"), or only the label for a link or a sensitive value. The words typed
are highlighted in the name and the text. An archived contact carries an "Archived" badge.

**Why this priority**: Finding someone from a detail (a company, a city, a pet's name, a partner) is
what people use Monica's search for; the People field only knows names.

**Independent Test**: In a vault where Dwight Schrute's employer is "Schrute Farms", search "farms":
one result, Dwight, with "Employer" and "Schrute Farms", "farms" highlighted; search "dwight": Dwight,
with no second line.

**Acceptance Scenarios**:

1. **Given** a vault's dashboard, **When** Search is tapped in the top bar, **Then** the search screen
   of that vault opens, its field focused, and "Nothing searched yet" is shown.
2. **Given** the search screen, **When** the person types and pauses, **Then** the instance is asked
   once for the text typed, and only the answer to the latest text is shown.
3. **Given** one or no letter or digit typed, **When** typing pauses, **Then** nothing is asked and the
   screen says "Type at least two letters or digits to search."
4. **Given** a search that finds people, **When** the answer comes, **Then** the count line says how
   many people were found, for which words, and in which vault scope, as on the web.
5. **Given** a contact found through a value, **When** its row shows, **Then** it shows the value's
   label and text with the words highlighted; through a link or a sensitive value, only the label.
6. **Given** a search that finds nobody, **When** the answer comes, **Then** the screen says
   "Nothing matches “…”" and "Try another spelling, or search every vault."
7. **Given** more people found than one page, **When** the person scrolls near the end, **Then** the
   next people load below, without repeating or skipping anybody.
8. **Given** the search screen, **When** the field is cleared, **Then** the results go away and
   "Nothing searched yet" shows again.
9. **Given** the search screen, **When** Back is pressed, **Then** the dashboard shows again.

---

### User Story 2 - Search offline, and when the instance cannot answer (Priority: P2)

Offline, the screen searches the people already kept on the phone by People (their names and the
list's columns, such as email and phone) instead of the instance. A notice above the results says it
is offline, that only the names and details of the people kept on this phone are searched, and since
when that copy dates. The rows look the same, without "where it was found" lines for values the copy
does not hold. Back online, Try again (or a new text) asks the instance and the notice goes away.
When the instance says its search engine cannot be reached, the screen shows the web's notice "Search is
unavailable right now" and "The search engine of this instance cannot be reached. Everything else
works, and what you save now will be found once it is back." Any other error says what happened and
offers Try again.

**Why this priority**: Monica is where people look someone up right before seeing them, often without
network; and the search engine is a separate service on the instance. The person must find what the
phone knows, and must know when the answer is partial rather than believe nobody matches.

**Independent Test**: Open People in vault "Work" online, then go offline. Search "pam": Pam Beesly
shows under the offline notice with the copy's date. Search "farms": nothing, with the offline notice
and the hint that only names and kept details are searched. Back online, Try again shows Dwight. With
the instance answering "unavailable", the web's notice shows.

**Acceptance Scenarios**:

1. **Given** no connection and a copy of People for the vault, **When** a search is asked, **Then**
   the people of the copy whose name or list columns hold every word typed are listed, by name, under
   the offline notice with the copy's date.
2. **Given** no connection and an offline search that finds nobody, **When** the answer comes,
   **Then** the screen says nothing matches among the people kept on this phone, not that nobody in
   the vault matches, and offers Try again.
3. **Given** no connection and no copy of People for the vault, **When** a search is asked, **Then**
   the screen says searching needs a connection and offers Try again; the text stays in the field.
4. **Given** offline results, **When** the connection comes back and Try again is tapped (or the text
   changes), **Then** the instance is asked and its answer replaces the offline results and notice.
5. **Given** the instance's search engine is down, **When** a search is asked, **Then** the web's
   "Search is unavailable right now" notice shows, with its explanation.
6. **Given** a page that fails while scrolling, **When** the error comes, **Then** the people already
   shown stay and Try again loads that page again.
7. **Given** the session ends while searching, **When** the instance refuses the token, **Then** the
   app leaves for the welcome screen as everywhere else.

---

### User Story 3 - Search every vault (Priority: P3)

Under the field, two choices "This vault" and "Every vault" say where to search, as on the web. With
"Every vault", the people found in any vault of the account are listed, each with its vault's name
as a badge, and the count line says "in every vault". The empty message then says "Try another
spelling or a shorter word."

**Why this priority**: Someone who keeps family and work in two vaults does not always remember where
a person is; the web offers it, but searching the current vault covers most uses.

**Independent Test**: With Pam in vault "Family" and the search opened from vault "Work", search "pam":
nothing in this vault; choose "Every vault": Pam, with a "Family" badge.

**Acceptance Scenarios**:

1. **Given** the search screen, **When** it opens, **Then** "This vault" is chosen.
2. **Given** a search, **When** "Every vault" is chosen, **Then** the same text is searched again
   across the account, and each row shows its vault's name.
3. **Given** "Every vault" finds nobody, **When** the answer comes, **Then** the hint says "Try
   another spelling or a shorter word."

---

### Edge Cases

- **Typing character by character**: one request after the person stops typing, not one per letter;
  an answer to an older text never replaces the answer to the newer one.
- **The keyboard's search key**: asks at once, without waiting for the pause, and closes the keyboard.
- **Spaces only, or a text with one letter and punctuation**: treated as too short; nothing is asked.
- **Text over 255 characters**: the field stops accepting characters at 255.
- **Rotation and returning from the background**: the text, the scope and the results stay; after the
  app was stopped by the system, the text and scope come back and the search is asked again.
- **Rate limit**: when the instance refuses for too many requests, the screen shows the generic error
  with Try again.
- **Life events and other kinds of record**: the instance can find them, but this feature lists people
  only (see Assumptions).
- **The same contact found by several words**: shown once, as the instance answers.
- **Offline, a person kept under several filters** (Everybody and Favourites): listed once.
- **Offline with "Every vault"**: the copies of every vault kept on the phone are searched; vaults
  never opened on People are not, and the notice says so.
- **Offline matching**: every word typed must appear in the name or a list column, in any order,
  ignoring case and accents; typing mistakes are not tolerated as the instance does.
- **Connection lost while scrolling online results**: the people shown stay; the page that failed
  offers Try again. The screen does not switch to offline results by itself.
- **A contact with no name** (partial contact): shown with the name the instance gives.
- **TalkBack**: each row is read as one item (name, "Archived", the vault, where the words were found);
  the count line and the states (too short, nothing found, offline, unavailable) are announced when
  they change.

## Requirements *(mandatory)*

### Functional Requirements

**Opening**

- **FR-001**: The dashboard's Search button MUST open the search screen of the current vault; Back
  MUST return to the dashboard.
- **FR-002**: The screen MUST open with the field focused and the keyboard shown, "This vault"
  chosen, and the "Nothing searched yet" state.

**Searching**

- **FR-003**: The text MUST be sent to the instance after a short pause in typing, or at once with the
  keyboard's search key; only the answer to the latest text and scope MUST be shown.
- **FR-004**: A text holding fewer than two letters or digits MUST NOT be sent; the screen MUST say
  "Type at least two letters or digits to search."
- **FR-005**: Results MUST be the people the instance finds, in its order (best match first), loading
  further pages as the person scrolls.
- **FR-006**: The count line MUST say how many people were found, for which words, and where ("in this
  vault" or "in every vault"), with the web's wording and plurals.
- **FR-007**: When nobody is found, the screen MUST say "Nothing matches “…”" with the hint matching
  the scope, as on the web.
- **FR-008**: Clearing the field MUST remove the results and show "Nothing searched yet".
- **FR-009**: The text, scope and results MUST survive rotation and returning from the background;
  the text and scope MUST survive the system stopping the app.

**Rows**

- **FR-010**: Each row MUST show the face (initials, as on People), the name, an "Archived" badge for
  an archived contact, and with "Every vault" the vault's name as a badge.
- **FR-011**: When the instance says the words were found in a value, the row MUST show its label and
  text; for a link or a sensitive value, the label only; when found in the name, nothing more.
- **FR-012**: The words typed MUST be highlighted in the name and the text, ignoring case and accents
  as the instance does; the highlight MUST NOT be the only way the row says why it was found.
- **FR-013**: Rows MUST NOT open anything until the contact screen exists; they are shown as
  information only.

**Scope**

- **FR-014**: "This vault" and "Every vault" MUST choose where to search; changing it MUST ask again
  for the current text.

**Offline and errors**

- **FR-015**: Online, search MUST be answered by the instance; its answers MUST NOT be kept on the
  phone (the named exception of Principle VIII for searches answered by the server).
- **FR-015a**: Offline, the screen MUST search the copy of People already kept on the phone for the
  chosen scope: a person matches when every word typed appears in their name or list columns,
  ignoring case and accents. Results MUST be listed once each, by name, under a notice saying the
  search is offline, covers only the names and details of the people kept on this phone, and since
  when the oldest copy used dates. Nothing new MUST be stored for search.
- **FR-015b**: Offline with no copy for the scope, the screen MUST say searching needs a connection,
  keep the text, and offer Try again. Offline with no match, it MUST say nothing matches among the
  people kept on this phone, never that nobody matches.
- **FR-015c**: Try again, a new text or a new scope MUST ask the instance first and fall back to the
  copy only when the instance cannot be reached.
- **FR-016**: When the instance says its search engine cannot be reached, the screen MUST show the
  web's "Search is unavailable right now" notice and explanation.
- **FR-017**: Any other error MUST say what happened, using the app's existing error wording, and
  offer Try again; a page that fails while scrolling MUST keep the people already shown.
- **FR-018**: A session the instance ends MUST lead to the welcome screen as everywhere else.

**Accessibility and language**

- **FR-019**: The field MUST be labelled "Search for", with the hint and help line read; the scope
  MUST be read as one choice among two with its state; each row MUST be read as one item; the count
  line and state messages MUST be announced when they change.
- **FR-020**: Every touch target MUST be at least 48 by 48 dp; contrast 4.5:1 for text, including
  highlighted words, and 3:1 for the field's border and the chosen scope, in light and dark themes; the
  screen MUST work at the largest font size.
- **FR-021**: Every new text MUST exist in English and French, reusing the web's wording and its
  `fr_FR.json` translations ("Rechercher", "Un nom, un mot, un détail", "Ce coffre", "Tous les
  coffres", "Aucune recherche pour l’instant", "La recherche est indisponible pour le moment"...).

### Key Entities

- **Search**: the text typed, the scope (this vault or every vault), and the vault it was opened from.
- **Person found**: a contact the instance found: its id, name, vault (id and name), whether it is
  archived, and where the words were found (a label and an optional text, or nothing when found in
  the name).
- **Results**: the people found so far, their total, whether another page exists, and whether they
  come from the instance or from the phone's copy (with the copy's date).
- **Copy of People** (existing, from `specs/007-people-list`): per vault and filter, the people last
  loaded with their names and list columns; read only by the offline search.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: From a vault's dashboard, a person finds a contact from a detail that is not their name
  (an employer, a city) in under 10 seconds.
- **SC-002**: Typing a word of 8 letters at a normal pace asks the instance at most twice.
- **SC-003**: Every result the web's Search page lists under People for the same text and scope is
  listed by the app, in the same order.
- **SC-004**: Offline, a person kept on the phone is found by name in under 10 seconds, and 100% of
  offline results carry the notice saying they are partial and since when; offline or with the
  search engine down, no search ever ends on the online "Nothing matches" message.
- **SC-005**: Every state of the screen is usable with TalkBack and at the largest font size, in
  English and French, in light and dark themes.

## Assumptions

- "Contacts" in the request means people: the app lists the People group of the vault search only.
  Entities and life events, which the instance can also find, wait for their own screens.
- The search is the web's vault search, not People's name filter, which stays as it is.
- There is no design for this screen: it has a back arrow and the title "Search", and reuses the look
  of People (round field, rows, faces). Neither the vault switcher nor the bottom bar is shown on it.
- Faces show initials on a neutral colour: the search answer gives neither photo nor colour, and
  fetching each contact for them is not worth the extra requests.
- The pause before searching is the same as People's; pages hold 25 people, the instance's default.
- Rows do not open the contact until the contact screen is specified (the same rule as People's rows).
- The instance already offers this search; no change to the Monica API is needed.
- Searching does not change anything on the instance and does not count as consulting a contact.
- The offline search reads only the existing copy of People; it follows that copy's rules
  (encrypted, per instance and account, erased at session end and after 30 days). People's own
  search field is not changed by this feature.
- The offline notice and its messages are new texts with no web equivalent, written in English and
  French.
