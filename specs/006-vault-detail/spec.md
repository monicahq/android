# Feature Specification: Vault Dashboard

**Feature Branch**: `2026-12-02-vault-detail`

**Created**: 2026-12-02

**Status**: Draft

**Input**: User description: "new branch. implement the detail of a vault as provided in the following
design v2 for android: https://claude.ai/code/artifact/45b40627-1cad-4283-9b91-b0cbc477b974. Read the
design's files from that link. Match how it looks, using this codebase's own components and
conventions."

**Builds on**: `specs/003-vaults-list` (tapping a vault opens a first, placeholder vault screen),
`specs/004-offline-reading` (the encrypted offline copy) and `specs/005-vaults-list-details` (vault
faces, initials and photos). This feature replaces the placeholder vault screen with the vault's
dashboard.

**Design**: `Vault Android.dc.html` in the Claude Design project, frame "Android · Vault sections (v2)"
(screen "07 Vault sections"): a top bar with the person's initials, a vault switcher and a search
button; collapsible section cards, each with a round icon, a title, a count and a chevron, holding up
to three rows and a "see all" button; a bottom bar with Dashboard, People, Add contact, Things and
Knowledge. The frames "Vault timeline" (screen 06) and "iOS · Vault sections" are out of scope.

**Web app reference**: `app/Http/Controllers/App/Vaults/VaultController::show`,
`app/ViewModels/Vaults/VaultDashboardViewModel.php`, `VaultDashboardAttention.php`,
`resources/views/app/vaults/show.blade.php`, `_timeline.blade.php`, `_attention-dates.blade.php`.
API: `GET /api/v1/vaults/{vault}/life-events?slice=past`, `GET /api/v1/vaults/{vault}/reminder-occurrences`,
`GET /api/v1/vaults/{vault}/contacts?filter=favourites`, `GET /api/v1/vaults`
(`resources/docs/api/05-vaults.php`, `06-contacts.php`, `20-reminders.php`, `22-life-events.php`).

## Clarifications

### Session 2026-12-02

- Q: The design shows five sections (Timeline, Reminders, a "Needs your attention" about people not
  contacted for six months or without a birthday, Favourite people, Recently viewed); the web shows
  four, and its "Needs your attention" holds the reminder dates. Which ones? → A: The web's four:
  Timeline, Needs your attention (the reminder dates, as on the web), Favourite people, Recently
  viewed, drawn with the design's look. No section about people without contact or birthday: it
  exists nowhere in Monica.
- Q: The API returns when each contact was last viewed but cannot list contacts in that order. What
  about "Recently viewed"? → A: The Monica API is extended first (a small Monica pull request, as for
  `specs/005-vaults-list-details`), and the section is part of this feature.
- Q: The design also has a vault switcher, a search button and a bottom bar, but only the dashboard
  exists on Android. What ships? → A: All of the design's chrome is shown, but nothing the person did
  not ask for is made to work: controls leading to screens that do not exist yet are shown and inactive.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - See what is going on in a vault (Priority: P1)

A person taps a vault in their list and lands on its dashboard. Four section cards follow each other,
as on the web: **Timeline** (the latest life events of the vault), **Needs your attention** (the
reminder dates that are overdue, due today or due in the next seven days), **Favourite people** and
**Recently viewed**. Each card shows a round icon, its title and how many items it holds, then up to
three rows. A timeline row says what happened, with whom, and how long ago. An attention row says what
the reminder is about, whose it is and when it is due, saying in words when it is overdue. A person row
shows the contact's face (photo or initials) and name; a recently viewed row also says when the page was
last opened ("Today", "Yesterday", or the date).

**Why this priority**: The dashboard is the first thing a person sees inside a vault. It is what the
placeholder screen was waiting for, and it brings the vault's content to the phone for the first time.

**Independent Test**: With a vault holding life events, reminders due this week, favourites and
contacts opened on the web, open it in the app: the four sections show the same counts and the same
first items as the web dashboard of that vault.

**Acceptance Scenarios**:

1. **Given** a vault with 716 past life events, **When** its dashboard opens, **Then** the Timeline
   card says 716 and lists the three latest, newest first, each with its name, its participants
   ("With Phoebe Buffay, Richard Burke") and how long ago it happened ("4 days ago").
2. **Given** a vault with one reminder date overdue, one today and one in five days, **When** the
   dashboard opens, **Then** Needs your attention says 3 and lists them earliest first, the overdue one
   saying "Overdue" in words, not by colour alone.
3. **Given** a vault with a reminder date in ten days only, **When** the dashboard opens, **Then** Needs
   your attention is empty, as on the web.
4. **Given** a vault with 12 favourite contacts, **When** the dashboard opens, **Then** Favourite people
   says 12 and shows the first three in the web's order (by name).
5. **Given** contacts opened on the web today, yesterday and last month, **When** the dashboard opens,
   **Then** Recently viewed lists them latest first, saying "Today", "Yesterday" and the date.
6. **Given** a section with nothing in it, **When** the dashboard opens, **Then** the card says so with
   the web's wording ("Nothing on the timeline yet", "Nothing due this week", "Nobody here yet",
   "Nobody opened yet") and a count of 0.
7. **Given** the dashboard, **When** TalkBack reads it, **Then** each card's title is a heading read with
   its count, and each row is read as one item.

---

### User Story 2 - Fold the sections I do not need (Priority: P2)

Each card's header folds and unfolds the card. All cards start unfolded. A folded card keeps its icon,
title and count; its chevron turns to show it can be unfolded.

**Why this priority**: On a phone, four cards of rows are long; folding lets a person keep only what
they look at. It is part of the design's look but not needed to read the vault.

**Independent Test**: Fold Timeline and Favourite people, rotate the phone: both stay folded, the other
two stay unfolded.

**Acceptance Scenarios**:

1. **Given** an unfolded card, **When** its header is tapped, **Then** its rows hide and the header
   stays, with its count.
2. **Given** a folded card, **When** its header is tapped, **Then** its rows show again.
3. **Given** a card, **When** TalkBack focuses its header, **Then** it says the title, the count and
   whether it is expanded or collapsed, and offers to expand or collapse it.
4. **Given** folded cards, **When** the screen is rotated or the app comes back from the background,
   **Then** the same cards stay folded.
5. **Given** the system setting that removes animations, **When** a card folds, **Then** it folds
   without animating.

---

### User Story 3 - Switch to another vault (Priority: P2)

The vault's name in the top bar, with its coloured square and a chevron, opens a menu titled "Your
vaults". It lists every vault of the account, each with its square, name, number of contacts and
"Default" for the default vault, the current one ticked. Choosing another vault opens its dashboard.
"All my vaults" at the bottom of the menu goes back to the vault list. Tapping outside closes the menu.

**Why this priority**: Moving between vaults without going back to the list is how the design expects
people to move around; it reuses vaults the app already knows.

**Independent Test**: From the dashboard of "Personal", open the menu and choose "Family": the dashboard
of Family shows. Open the menu again and choose "All my vaults": the vault list shows.

**Acceptance Scenarios**:

1. **Given** the dashboard of a vault, **When** the vault name in the top bar is tapped, **Then** the
   menu lists every vault in the order of the vault list, the current one ticked.
2. **Given** the menu, **When** another vault is chosen, **Then** that vault's dashboard shows in place
   of the current one, and Back returns to the vault list.
3. **Given** the menu, **When** the current vault is chosen or the person taps outside, **Then** the
   menu closes and nothing else changes.
4. **Given** the menu, **When** "All my vaults" is chosen, **Then** the vault list shows.
5. **Given** the menu, **When** TalkBack reads it, **Then** each vault is read with its name, its
   contacts, whether it is the default and whether it is the current one.

---

### User Story 4 - The same dashboard offline (Priority: P2)

Offline, the dashboard shows the last copy of each section, with the existing notice saying it is not
up to date and since when. Online, the copy shows at once and is replaced by the instance's answer. A
pull down reloads it.

**Why this priority**: The constitution requires every screen showing instance data to read offline,
and the vault list already does.

**Independent Test**: Open a vault's dashboard online, go offline, relaunch and open the vault: the
four sections show what they showed, with the "not up to date" notice.

**Acceptance Scenarios**:

1. **Given** the dashboard was loaded online, **When** it is opened offline, **Then** each section
   shows its last rows and counts, and the screen says it is not up to date and since when.
2. **Given** the copy is shown, **When** a row had a photo, **Then** it shows the contact's initials:
   photos are never kept on the phone.
3. **Given** the copy is shown, **When** the instance answers, **Then** the sections are replaced by the
   answer and the notice disappears.
4. **Given** a vault never opened online on this phone, **When** it is opened offline, **Then** the
   connection error shows, with Try again.
5. **Given** the dashboard online, **When** the person pulls down (or uses the Refresh action of TalkBack
   and Switch Access), **Then** every section reloads.
6. **Given** the session ends (sign-out, instance switch, session ended, renewal refused) or 30 days
   pass without reaching the instance, **When** the copy is erased, **Then** the dashboards are erased
   with it.

---

### User Story 5 - The rest of the design, inactive for now (Priority: P3)

The screen carries the whole chrome of the design: the person's initials on the left of the top bar
(opening the existing account sheet), a search button on the right, a "see all" button under any
card that holds more than it shows, and a
bottom bar with Dashboard (current), People, Add contact, Things and Knowledge. Search, "see all", the
other tabs, Add contact and the rows themselves lead to screens that do not exist yet: they are shown
but inactive, and say so to assistive technologies.

**Why this priority**: It makes the screen look like the design from the start, so later features only
turn controls on; nothing here is new behaviour.

**Independent Test**: Tap the search button, a "see all" button, each tab and a row: nothing happens
and no error shows. TalkBack reads each of them as unavailable. Tapping the initials opens the account
sheet.

**Acceptance Scenarios**:

1. **Given** the dashboard, **When** the initials are tapped, **Then** the account sheet opens, as from
   the vault list.
2. **Given** the dashboard, **When** search, a "see all" button, People, Add contact, Things, Knowledge
   or a row is tapped, **Then** nothing happens.
3. **Given** these inactive controls, **When** TalkBack reads them, **Then** each has its name and is
   announced as unavailable (disabled), and Dashboard is announced as the current tab.
4. **Given** the inactive controls, **When** they are drawn, **Then** they look like the design and are
   not mistaken for an error.

---

### Edge Cases

- **Vault not found** (deleted on the web, or no longer reachable): the existing "vault not found"
  message with a way back to the list, as the placeholder screen does today.
- **One section fails, the others answer** (rate limit, server error on one call): the sections that
  answered show; the failed one shows its last copy with the notice, or an error with Try again inside
  its card when it has none. The screen never goes blank because of one section.
- **An older instance** without the Recently viewed ordering: the Recently viewed card is left out, the
  other three show.
- **A life event with no participant** other than the vault's own person, or with many: the row shows
  the names the instance gives, on as many lines as needed; nothing is cut at the largest font size.
- **A life event with no title**: its type's name, as the instance answers it in `name`.
- **A life event dated in the future**: never in the Timeline card, which shows past life events only,
  as the web's default slice.
- **A life event known only to the month or the year**: "how long ago" uses the precision given and
  never claims a precise day.
- **A reminder about a group or a record rather than a contact**: the row names what the instance
  names; a deleted subject reads "A deleted contact", as on the web.
- **A birthday reminder**: shown like any other reminder date.
- **Phone clock behind the instance's**: no row says a time to come for something past ("now" rather
  than "in 2 minutes").
- **Many vaults** in the switcher: the menu scrolls; a long vault name wraps.
- **A vault with only one vault in the account**: the switcher still opens, with that vault ticked and
  "All my vaults".
- **Largest font size and display size**: the top bar, cards, counts and bottom bar labels wrap or
  grow; nothing overlaps; the content scrolls.
- **Light and dark**: every text, icon, count and inactive control meets the contrast rules in both,
  inactive controls included where they carry information.

## Requirements *(mandatory)*

### Functional Requirements

**Prerequisite (Monica API, first)**

- **FR-001**: Before this feature ships, the Monica API MUST let a client list the contacts of a vault
  in the order they were last viewed, latest first, leaving out contacts never viewed, as the web's
  Recently viewed does. That change is made and merged in the Monica repository first.

**Screen**

- **FR-002**: Tapping a vault in the vault list MUST open its dashboard, replacing the placeholder vault
  screen.
- **FR-003**: The dashboard MUST show four section cards in this order: Timeline, Needs your attention,
  Favourite people, Recently viewed, with the web's titles and the design's look (round icon, title,
  count, chevron).
- **FR-004**: Each card MUST show its total count as the instance gives it, and at most three rows.
- **FR-005**: Timeline MUST show the latest past life events of the vault, newest first, each with its
  name, its participants ("With …") and how long ago it happened, relative to now and in the phone's
  language. Its count is the number of past life events.
- **FR-006**: Needs your attention MUST show the vault's reminder dates that are overdue, due today or
  due in the next seven days, earliest first, as the web dashboard and the instance list them; each row
  says what the reminder says, who or what it is about and when it falls. Overdue dates MUST say
  "Overdue" in words. Its count is the number of those dates.
- **FR-007**: Favourite people MUST show the vault's favourite contacts in the instance's order, each
  with its face and name. Its count is the number of favourites.
- **FR-008**: Recently viewed MUST show the contacts last viewed, latest first, each with its face,
  name and when it was viewed ("Today", "Yesterday", or the date in the phone's locale). Its count is
  the number the instance gives, up to the web's five.
- **FR-009**: Faces MUST behave as on the vault cards: the photo when there is one and it loads, the
  initials otherwise, a generic person shape when there are no initials.
- **FR-010**: An empty section MUST show the web's empty wording and a count of 0.
- **FR-011**: The app MUST compute none of the counts, orders or categories itself; it shows what the
  instance answers. It only words relative times and dates.

**Folding**

- **FR-012**: Each card header MUST fold and unfold its card; cards start unfolded; the folded state
  survives rotation and returning from the background for the life of the screen.
- **FR-013**: Folding MUST NOT animate when the system setting removes animations.

**Top bar and vault switcher**

- **FR-014**: The top bar MUST show the person's initials (opening the existing account sheet), the
  current vault's coloured square, name and a chevron (opening the vault switcher), and a search button.
- **FR-015**: The vault switcher MUST list every vault of the account in the vault list's order, each
  with its square, name, number of contacts and "Default" when it is, the current one ticked, followed
  by "All my vaults". Choosing a vault opens its dashboard in place of the current one; "All my vaults"
  returns to the vault list; the current vault or a tap outside closes the menu.
- **FR-016**: Back from any dashboard MUST return to the vault list.

**Inactive chrome**

- **FR-017**: The search button, the "see all" buttons, the rows, and the bottom bar's People, Add
  contact, Things and Knowledge MUST be shown as in the design and do nothing when tapped. Dashboard MUST
  show as the current tab.
- **FR-018**: Every inactive control MUST keep its name and be announced as unavailable to assistive
  technologies, and MUST NOT show an error or a "coming soon" screen.

**Offline**

- **FR-019**: The offline copy MUST keep, per vault, what each section last showed (rows and counts),
  and show it offline with the existing "not up to date" notice and its date.
- **FR-020**: Online, the copy MUST show at once, then be replaced by the instance's answer; a pull
  down, and the Refresh accessibility action, MUST reload every section.
- **FR-021**: Photos MUST NOT be kept in the copy nor anywhere on the phone beyond the session's memory;
  offline, faces show initials.
- **FR-022**: The copy MUST follow the existing rules: encrypted, per instance and account, excluded
  from backups, erased at every session end and after 30 days without reaching the instance.
- **FR-023**: When one section cannot be loaded, the others MUST still show; the failed one shows its
  copy with the notice, or an error with Try again inside its card.

**Accessibility and language**

- **FR-024**: Each card title MUST be a heading read with its count; each card header MUST expose its
  expanded or collapsed state and the action to change it; each row MUST be read as one item; faces
  MUST be hidden individually from TalkBack.
- **FR-025**: The vault switcher MUST be read as a menu whose vaults say their name, contacts, default
  status and whether they are selected; the bottom bar MUST be read as navigation with Dashboard
  selected.
- **FR-026**: Every touch target MUST be at least 48 by 48 dp; contrast MUST be 4.5:1 for text and 3:1
  for icons and controls, in light and dark; information MUST never rely on colour alone; the screen
  MUST stay readable at the largest font and display size.
- **FR-027**: Every new text MUST exist in English and French, reusing the web's wording and its French
  translations: "Timeline" (Chronologie), "Needs your attention" (À traiter), "Favourite people"
  (Personnes favorites), "Recently viewed" (Consultés récemment), "Overdue" (En retard), "Today"
  (Aujourd'hui), "Yesterday" (Hier), "Your vaults" (Vos coffres), "Default" (Par défaut), "Search"
  (Rechercher), "Dashboard" (Tableau de bord), "People" (Personnes), "Things" (Objets), "Knowledge"
  (Connaissances), "All reminders" (Tous les rappels), "All favourites" (Tous les favoris), "Nothing on
  the timeline yet", "Nothing due this week", "Nobody here yet" (Personne ici pour le moment), "Nobody
  opened yet" (Aucune page ouverte pour le moment). Texts the web does not have ("All my vaults", "Add
  contact", "See the whole timeline") are translated in the same voice.

### Key Entities *(include if feature involves data)*

- **Vault dashboard**: what one vault's dashboard shows: the four sections, and when it was last
  answered by the instance (for the offline notice).
- **Timeline entry**: a past life event: its id, name, participants' names, the day it happened and how
  precisely it is known.
- **Attention date**: a reminder date: what the reminder says, who or what it is about, its day, and
  whether it is overdue, today or upcoming.
- **Person row**: a contact: its id, name, initials and, online only, its photo; for Recently viewed,
  when it was last viewed.
- **Vault** (existing): used by the switcher: square, name, contacts, default.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: For any vault, the four section counts and the first three items of each section match
  the web dashboard of that vault opened at the same moment.
- **SC-002**: A person reaches another vault's dashboard from a dashboard in two taps, without going
  back to the list.
- **SC-003**: With a copy on the phone, the dashboard shows content in under one second after opening,
  online or offline.
- **SC-004**: Offline, 100% of the dashboards opened online before still show their content, with the
  "not up to date" notice.
- **SC-005**: A TalkBack user can read every section, fold and unfold each card, and switch vault
  without sighted help; every inactive control is announced as unavailable.
- **SC-006**: Every text is available in English and French, and the screen stays readable at the
  largest font size in light and dark.

## Assumptions

- "Design v2 for Android" is the frame "Android · Vault sections (v2)". The timeline frame (screen 06)
  and the iOS frame are not part of this feature.
- The design's look is kept, and its section list is replaced by the web's (clarification 1). The
  design's icons stand for the web's: timeline, reminder, star and clock.
- Three rows per card, as in the design, for every section; the counts stay the instance's totals.
- The "see all" buttons appear under any card that holds more than it shows (Timeline: "See the whole
  timeline"; Needs your attention: "All reminders"; Favourite people: "All favourites"; Recently
  viewed: "See all"), and are inactive until those screens exist.
- What is made to work: the four sections, folding, the vault switcher, the account sheet from the
  initials, offline reading and refresh. Everything else in the design is shown and inactive
  (clarification 3).
- The vault switcher uses the vault list the app already keeps, online or from its copy; it does not
  need its own request.
- Opening a vault in the app does not record a visit on the instance, and opening a contact in the app
  does not exist yet, so Recently viewed and the vault list's order reflect web use only. Recording
  visits from the app is a later Monica API change.
- Folded cards are remembered for the life of the screen only, not across launches.
- Timeline life event types carry no icon in the API; every timeline row uses the same life event icon.
- Requests stay within the instance's rate limit (sixty per minute): one dashboard is four requests.
