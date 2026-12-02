# Feature Specification: People List

**Feature Branch**: `2026-12-02-people-list`

**Created**: 2026-12-02

**Status**: Draft

**Input**: User description: "i want to show the People screen, ie the list of contacts, based on this
design. add all the buttons and chrome even if we have no design yet - just dont make them work for
now. Implement this design in this codebase: https://claude.ai/code/artifact/45b40627-1cad-4283-9b91-b0cbc477b974.
Read the design's files from that link. Match how it looks, using this codebase's own components and
conventions."

**Builds on**: `specs/004-offline-reading` (the encrypted offline copy), `specs/005-vaults-list-details`
(faces, initials and photos) and `specs/006-vault-detail` (the vault dashboard, its top bar, vault
switcher and bottom bar, where People is shown but inactive). This feature turns the People tab on.

**Design**: `People.dc.html` in the Claude Design project, frame "Android · People" (screen "09
People"): the dashboard's top bar with a statistics button on the right; a "People" title with how many
people are shown; a round search field "Search names and nicknames"; filter chips Everybody,
Favourites and Partial contacts, each with an icon and a count; a "Sorted by name" button and a "Last
spoke" label; rows with a coloured face, the name, a star for favourites, a "You" badge for the
person's own contact, a second line, and when they last spoke on the right; a "Nobody matches" state;
the bottom bar with People current. The iOS frame is out of scope.

**Web app reference**: `resources/views/app/vaults/contacts/index.blade.php`,
`app/ViewModels/Vaults/ContactsViewModel.php`, `app/Enums/ContactGroupingEnum.php`,
`app/Enums/ContactSortEnum.php`, `app/Enums/ContactListColumnSourceEnum.php`. API:
`GET /api/v1/vaults/{vault}/contacts` with `filter` (all, favourites, names-only), `query`, `sort`,
`direction`, `page`, `per_page` (`resources/docs/api/06-contacts.php`).

## Clarifications

### Session 2026-12-02

- Q: The design groups people under letter headers, but the instance puts favourites first and may
  file people by family name, without saying which letter it sorted on. How is the list grouped? → A:
  As on the web: under Everybody, a "Favourites" header then an "Everybody else" header, each with its
  count, when the vault has favourites. No letter headers.
- Q: The design's second line says how the person is related to you, which the contact list of the
  API does not give. What does the second line show? → A: The columns this vault shows on the web
  people screen (by default email and phone), joined with " · ", as the instance writes them. Last
  spoke stays on the right, as in the design.
- Q (from the request): what is made to work? → A: Everything the design draws is shown. What has a
  design and an API is made to work: the list, the search, the filter chips, the switch between
  Dashboard and People, offline reading. Controls leading to screens with no design yet (sorting,
  statistics, a person's page, Add contact, Things, Knowledge) are shown and inactive.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - See the people of a vault (Priority: P1)

From a vault's dashboard, a person taps People in the bottom bar and sees everybody in the vault, in
the order the instance gives (by name, favourites first). The title says "People" and how many people
are listed ("42 people"). Each row shows the contact's face (photo or initials on its colour), name, a
star when they are a favourite, a "You" badge on their own contact, a second line made of the vault's
columns, and on the right when they last spoke ("3 weeks ago", "Yesterday") or "Not yet". When the
vault has favourites, a "Favourites" header with its count comes first, then "Everybody else" with its
count. Scrolling down loads more people until everybody is listed.

**Why this priority**: The list of people is the heart of Monica; every later contact feature starts
from it.

**Independent Test**: With a vault of 130 people, 4 of them favourites, open People: the count says
130, the four favourites come first under "Favourites (4)", the others under "Everybody else (126)",
in the web's order; scrolling to the end shows all 130.

**Acceptance Scenarios**:

1. **Given** a vault's dashboard, **When** People is tapped in the bottom bar, **Then** the People
   screen shows that vault's people, and People is the current tab.
2. **Given** the People screen, **When** Dashboard is tapped, **Then** the vault's dashboard shows;
   Back from People also returns to the dashboard.
3. **Given** a vault with favourites, **When** Everybody is shown, **Then** "Favourites" and its count
   head the favourites, and "Everybody else" and its count head the others, as on the web.
4. **Given** a vault without favourites, **When** Everybody is shown, **Then** no header is shown.
5. **Given** a contact with email and phone and the vault's default columns, **When** its row shows,
   **Then** the second line reads "pam@example.com · +1 570 555 0162 (Work)"; a contact with neither
   has no second line.
6. **Given** a contact who never spoke with the person, **When** its row shows, **Then** the right
   side says "Not yet"; the person's own contact shows nothing there.
7. **Given** a vault with more people than one page, **When** the person scrolls near the end,
   **Then** the next people load below, without repeating or skipping anybody.
8. **Given** an empty vault, **When** People opens, **Then** it says "Nobody here yet" with the web's
   line "This vault holds nobody so far. Everybody you write down here appears on this list."
9. **Given** TalkBack, **When** it reads a row, **Then** it reads one item: the name, "Favourite" or
   "You" when they apply, the second line and when they last spoke; the face is not read on its own.

---

### User Story 2 - Find somebody by name (Priority: P1)

The person types in "Search names and nicknames". The list narrows to the people whose name or
nickname matches, as the instance searches them, and the count follows. When nobody matches, the
screen says "Nothing matches" and "Try a shorter search, or another filter above." Clearing the field
brings the whole list back.

**Why this priority**: In a vault of hundreds of people, finding one is the main reason to open the
list.

**Independent Test**: Type "elodie" in a French account holding Élodie: she is listed. Type "zzz":
"Nothing matches" shows. Clear the field: everybody is back.

**Acceptance Scenarios**:

1. **Given** the list, **When** a name is typed, **Then** after a short pause the list shows only the
   people the instance finds, and the count says how many.
2. **Given** a search with no result, **When** the answer comes, **Then** "Nothing matches" and its
   line show in place of the list.
3. **Given** a search, **When** the field is cleared, **Then** the list of the current filter shows
   again.
4. **Given** a search, **When** a filter chip is tapped, **Then** the search stays and applies to the
   new filter.
5. **Given** fast typing, **When** answers come back out of order, **Then** the list always shows the
   answer for the last text typed.

---

### User Story 3 - Show favourites or partial contacts (Priority: P2)

Three chips sit under the search: Everybody, Favourites and Partial contacts, each with its icon and
how many people it holds. The current one is filled. Tapping one shows those people.

**Why this priority**: The web offers these three views; partial contacts can only be found this way,
as they are never in Everybody.

**Independent Test**: In a vault with 3 favourites and 2 partial contacts, tap Favourites: 3 people,
no header. Tap Partial contacts: the 2 people, each marked as partial.

**Acceptance Scenarios**:

1. **Given** the People screen, **When** it opens, **Then** Everybody is selected and each chip shows
   its count, as the instance counts them; a chip with nobody shows no count, as on the web.
2. **Given** Favourites is tapped, **Then** only favourites show, without headers.
3. **Given** Partial contacts is tapped, **Then** only partial contacts show, each row saying "Partial
   contact" in words.
4. **Given** TalkBack, **When** it reads the chips, **Then** each says its name, count and whether it
   is selected.

---

### User Story 4 - The same list offline (Priority: P2)

Offline, People shows the last copy of each filter's list with the existing notice that it is not up
to date and since when. Online, the copy shows at once and is replaced by the instance's answer. A pull
down reloads.

**Why this priority**: The constitution requires every screen showing instance data to read offline.

**Independent Test**: Open People and each chip online, go offline, relaunch and open People: the
three lists show what they showed, with the notice.

**Acceptance Scenarios**:

1. **Given** People was loaded online, **When** it is opened offline, **Then** each filter shows its
   last loaded people and counts, with the "not up to date" notice and its date.
2. **Given** the copy, **When** a row had a photo, **Then** it shows the initials: photos are never
   kept on the phone.
3. **Given** offline, **When** the person types in the search, **Then** the screen says searching
   needs a connection; the search is answered by the instance only.
4. **Given** a vault whose People was never opened online on this phone, **When** it is opened
   offline, **Then** the connection error shows, with Try again.
5. **Given** People online, **When** the person pulls down (or uses the Refresh accessibility action),
   **Then** the list and the counts reload.
6. **Given** the session ends or 30 days pass without reaching the instance, **When** the copy is
   erased, **Then** the People lists are erased with it.

---

### User Story 5 - The rest of the design, inactive for now (Priority: P3)

The screen carries the whole chrome of the design: the top bar of the dashboard (initials opening the
account sheet, the vault switcher, now opening People of the chosen vault), a statistics button, the
"Sorted by name" button, the "Last spoke" label, the rows, and the bottom bar's Add contact, Things
and Knowledge. Statistics, sorting, the rows (a person's page), Add contact, Things and Knowledge are
shown but inactive, and say so to assistive technologies.

**Why this priority**: It makes the screen look like the design, so later features only turn
controls on.

**Independent Test**: Tap statistics, "Sorted by name", a row, Add contact, Things and Knowledge:
nothing happens, no error. TalkBack reads each as unavailable. The vault switcher opens People of the
chosen vault.

**Acceptance Scenarios**:

1. **Given** People, **When** the initials are tapped, **Then** the account sheet opens.
2. **Given** People, **When** another vault is chosen in the switcher, **Then** People of that vault
   shows; "All my vaults" goes back to the vault list.
3. **Given** People, **When** statistics, "Sorted by name", a row, Add contact, Things or Knowledge is
   tapped, **Then** nothing happens.
4. **Given** these inactive controls, **When** TalkBack reads them, **Then** each has its name and is
   announced as unavailable, and People is announced as the current tab.

---

### Edge Cases

- **Vault not found** (deleted on the web): the existing "vault not found" message with a way back to
  the list.
- **A contact with no name**: the name the instance gives ("Unnamed contact") and a generic face.
- **Long names and long columns**: names and second lines wrap at large font sizes rather than
  overlapping "last spoke"; at the default size a name stays on one line and ends with an ellipsis.
- **A column with several values** (two email addresses): every value, in order, joined with " · ".
- **A page fails to load while scrolling**: the people already shown stay; a "Try again" row at the
  end loads that page again.
- **The list changes on the web while paging**: the instance's stable order (ending on the id) keeps
  people from being skipped or repeated; a refresh starts again from the first page.
- **Very large vaults**: pages are loaded as the person scrolls, never the whole vault at once, and
  stay within the instance's rate limit (sixty requests per minute).
- **A search typed character by character**: one request after the person stops typing, not one per
  character.
- **Archived contacts**: never listed, as on the web.
- **The person's own contact**: listed among the others with "You", no "last spoke".
- **Largest font size and display size**: chips scroll sideways, rows grow, nothing overlaps.
- **Light and dark**: the star, the "You" badge, chips and every text meet the contrast rules.

## Requirements *(mandatory)*

### Functional Requirements

**Navigation**

- **FR-001**: The bottom bar's People tab MUST open the People screen of the current vault, and its
  Dashboard tab MUST open the dashboard; the current tab MUST be shown as such. Back from People MUST
  return to the dashboard.
- **FR-002**: The vault switcher on People MUST open People of the chosen vault; "All my vaults" MUST
  return to the vault list.

**List**

- **FR-003**: People MUST list the vault's people in the order the instance gives for the chosen
  filter and search, sorted by name ascending, loading further pages as the person scrolls.
- **FR-004**: The title MUST say "People" and how many people match the current filter and search,
  as the instance counts them, with a plural form for the language.
- **FR-005**: Under Everybody, when the vault has favourites, the favourites MUST be headed
  "Favourites" with their count and the others "Everybody else" with their count, as on the web. No
  other headers.
- **FR-006**: Each row MUST show the face (as on the vault cards: photo, else initials on the contact's
  colour, else a generic shape), the name, a star for a favourite, a "You" badge for the person's own
  contact, "Partial contact" for a partial one, a second line of the vault's columns other than last
  spoke joined with " · " and written as the instance writes them, and when they last spoke on the
  right ("Not yet" when never; nothing for the person's own contact).
- **FR-007**: "When they last spoke" MUST be worded relative to now, in the phone's language, from the
  date the instance gives; the app MUST NOT compute it from life events itself.
- **FR-008**: An empty vault MUST show "Nobody here yet" and the web's line; a filter or search with no
  result MUST show "Nothing matches" and "Try a shorter search, or another filter above."

**Search and filters**

- **FR-009**: The search field MUST send the text to the instance after a short pause in typing and
  show its answer for the last text typed only.
- **FR-010**: The chips Everybody, Favourites and Partial contacts MUST show the instance's count of
  each (no count when zero) and switch the list; Everybody is selected when the screen opens. The
  search applies to whichever chip is selected.
- **FR-011**: The filter and search MUST survive rotation and returning from the background for the
  life of the screen.

**Inactive chrome**

- **FR-012**: The statistics button, "Sorted by name", the rows, and the bottom bar's Add contact,
  Things and Knowledge MUST be shown as in the design and do nothing when tapped; each MUST keep its
  name and be announced as unavailable, without an error or "coming soon" screen. "Last spoke" is a
  label, not a control.

**Offline**

- **FR-013**: The offline copy MUST keep, per vault and per filter, the people last loaded without a
  search and the chips' counts, and show them offline with the existing "not up to date" notice.
- **FR-014**: Online, the copy MUST show at once and be replaced by the instance's answer; a pull
  down and the Refresh accessibility action MUST reload the list and counts from the first page.
- **FR-015**: Search is answered by the instance only (a named exception to offline reading): offline,
  typing a search MUST say that searching needs a connection, and clearing it shows the copy again.
- **FR-016**: Photos MUST NOT be kept in the copy; the copy MUST follow the existing rules: encrypted,
  per instance and account, excluded from backups, erased at every session end and after 30 days
  without reaching the instance.
- **FR-017**: A page that fails while scrolling MUST keep the people already shown and offer Try
  again for that page.

**Accessibility and language**

- **FR-018**: The "People" title and the group headers MUST be headings; each row MUST be read as one
  item including favourite, "You", partial, second line and last spoke; faces MUST NOT be read alone;
  the star MUST never be the only sign of a favourite to assistive technologies.
- **FR-019**: The chips MUST be read as a group of selectable items with their state; the search field
  MUST have the label "Search the people in this vault"; the bottom bar MUST be read as navigation
  with People current.
- **FR-020**: Every touch target MUST be at least 48 by 48 dp; contrast 4.5:1 for text and 3:1 for
  icons and controls, in light and dark; nothing relies on colour alone; readable at the largest font
  and display size.
- **FR-021**: Every new text MUST exist in English and French, reusing the web's wording and French
  translations: "Everybody" (Tout le monde), "Favourites" (Favoris), "Partial contacts" (Contacts
  partiels), "Everybody else" (Tous les autres), "Search names and nicknames" (Rechercher un nom ou un
  surnom), "Search the people in this vault" (Rechercher parmi les personnes de ce coffre), "Nothing
  matches" (Aucun résultat), "Try a shorter search, or another filter above." (Essayez une recherche
  plus courte, ou un autre filtre ci-dessus.), "Nobody here yet" (Personne ici pour le moment), "This
  vault holds nobody so far. Everybody you write down here appears on this list." (Ce coffre ne
  contient encore personne. Toutes les personnes que vous notez ici apparaissent sur cette liste.),
  "Last spoke" (Dernier échange), "Not yet" (Pas encore), "Statistics" (Statistiques). Texts the web
  does not have ("N people", "Sorted by name", "You", "Partial contact", "Searching needs a
  connection") are translated in the same voice.

### Key Entities *(include if feature involves data)*

- **Person row**: a contact as listed: id, name, initials, colour, photo (online only), favourite,
  partial, the person's own, the column values of the second line, and when they last spoke.
- **People page**: one filter's list for a vault: its rows in order, its total, and the next page to
  load.
- **Filter counts**: how many people Everybody, Favourites and Partial contacts hold, and how many
  favourites and others for the headers.
- **Offline copy of People** (per vault and filter): the rows and counts last loaded without a search,
  and when the instance last answered.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: For any vault, the count, the order, the headers and the first 25 people of each filter
  match the web people screen of that vault opened at the same moment.
- **SC-002**: A person finds somebody by typing part of their name in under 5 seconds in a vault of
  1,000 people, online.
- **SC-003**: With a copy on the phone, People shows content in under one second after opening,
  online or offline.
- **SC-004**: Scrolling through a vault of 1,000 people reaches the end without a duplicated or missing
  person and without exceeding the instance's rate limit.
- **SC-005**: A TalkBack user can switch between Dashboard and People, search, change filter and read
  every row without sighted help; every inactive control is announced as unavailable.
- **SC-006**: Every text is in English and French, and the screen stays readable at the largest font
  size in light and dark.

## Assumptions

- The Android frame "Android · People" is the design; the iOS frame is not part of this feature.
- The design's letter headers and relationship line are replaced by the web's groups and columns
  (clarifications 1 and 2); the rest of its look is kept (chips with icons and counts, round search,
  face colours, star, "You" badge, last spoke on the right).
- The face's colour comes from the contact's colour as the instance gives it, drawn with the closest
  of the app's colour pairs already measured for contrast in light and dark.
- Sorting stays by name ascending; the "Sorted by name" button is inactive until sorting is specified.
- Pages hold 50 people; loading the next page starts a little before the end of the list.
- The filter counts come from the totals the instance gives for each filter; nothing is counted by
  the app. The headers' counts come from the favourites' and Everybody's totals.
- The offline copy keeps the pages loaded for each filter without a search, not the whole vault.
- Opening People does not record anything on the instance; listing contacts does not change when they
  were last consulted.
- The top bar, vault switcher, account sheet, stale notice and bottom bar are the ones the dashboard
  already uses.
