# Feature Specification: A Contact's Whole Timeline

**Feature Branch**: `2026-12-07-contact-timeline`

**Created**: 2026-12-07

**Status**: Draft

**Input**: User description: "Quand on est sur la page d'un contact, on voit les premiers éléments de la
timeline. J'aimerais que quand on clique sur Voir toute la timeline, on arrive sur une page dédiée qui
montre toute la timeline. Il faut pouvoir filtrer cette timeline, ou en tout cas la paginer"

**Builds on**: `specs/009-contact-page`, whose Overview shows the Timeline block (the five most recent
past life events) and a "See the whole timeline" button, inactive until now; `specs/004-offline-reading`
(the encrypted offline copy) and `specs/007-people-list` (a list loaded page by page, kept offline).

**Web app reference** (Monica repo): the contact page's timeline,
`resources/views/app/vaults/contacts/_timeline.blade.php` and
`app/ViewModels/Vaults/ContactTimelineBlock.php`: life events newest first, grouped by year with a
heading and its count (":count entry|:count entries"), each with its icon, title, date, details,
narrative and "With :names" / "With :names and you" / "With you", and "Load more" for the next page.
The vault dashboard's timeline, `resources/views/app/vaults/_timeline.blade.php` and
`DashboardTimelineBlock.php`, adds the filters this feature reuses: a **Period** choice (Upcoming, Past,
then each year under "Years", each with its count), an **Event type** choice ("All event types", types
grouped by category), "Clear filters", and a title saying the period and how many entries it holds.

**API** (all existing): "List life events", `GET /api/v1/vaults/{vault}/life-events` with `contact`,
`life_event_type`, `slice` (`upcoming`, `past` or a year), `page` and `per_page` (up to 100), newest
first, with the total in `meta.total`; "Count life events by slice",
`GET /api/v1/vaults/{vault}/life-event-slices` with `contact` and `life_event_type`, giving each slice
and its count, plus `meta.today`; "List life event types", `GET /api/v1/life-event-types`, grouped the
way the web's picker groups them (`resources/docs/api/22-life-events.php`, `19-life-event-types.php`).
No new endpoint is needed.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Read a contact's whole timeline (Priority: P1)

On a contact's Overview, "See the whole timeline" now works. It opens a screen titled with the
contact's name and "Timeline", listing every life event the contact took part in, newest first, grouped
by year under a heading with the year and its count ("2024 · 3 entries"). Each life event reads as in
the Overview block: icon, title, date, place, narrative, and who else was there. The
list loads further pages as the person scrolls, so a contact with hundreds of life events opens as fast
as one with ten. Back returns to the contact's Overview where it was.

**Why this priority**: It is what was asked: the Overview only shows five life events, and until now
there was no way to read the rest of someone's history from the phone.

**Independent Test**: For a contact with 60 life events over 8 years, tap "See the whole timeline":
the first events show grouped by year; scrolling to the end loads the next ones until all 60 have
shown once, with no year heading repeated.

**Acceptance Scenarios**:

1. **Given** a contact's Overview whose Timeline has more life events than it shows, **When** the
   person taps "See the whole timeline", **Then** the contact's timeline screen opens.
2. **Given** the timeline screen, **Then** life events show newest first, grouped by year, each year
   heading giving its count.
3. **Given** more life events than one page, **When** the person scrolls near the end, **Then** the
   next page loads and appends, a year continued from the previous page keeping a single heading.
4. **Given** every life event has loaded, **Then** the list ends with no loading indicator.
5. **Given** a life event with other participants, **Then** it says who else was there in the web's
   words ("With Jack, Erica"), as the Overview block does.
6. **Given** a life event dated only to a month, a year or a decade, or with an unknown date, **Then**
   its date is written at that precision, as in the Overview block.
7. **Given** a contact with no life event at all, **Then** the screen says "Nothing on the timeline
   yet" with the web's line.

---

### User Story 2 - Narrow the timeline by period and event type (Priority: P2)

Above the list, two choices, as on the web's vault timeline: **Period** (All, Upcoming, Past, then each
year, each with its count of entries for this contact) and **Event type** ("All event types", then the
account's types grouped by category). Choosing one reloads the list from its first page with only the
matching life events, and the title line says the period and how many entries match. "Clear filters"
appears once a filter is set and brings back the whole timeline.

**Why this priority**: The request asks for filtering "or at least" paging. Paging alone (Story 1)
already gives access to everything; the filters make a long history quick to search ("all the trips",
"what happened in 2019").

**Independent Test**: For a contact with life events in 2019, 2023 and 2024 and of types Meal and
Trip: choose 2023, only 2023's events show with the count; then choose Trip, only 2023's trips show;
"Clear filters" brings back all of them.

**Acceptance Scenarios**:

1. **Given** the timeline screen, **Then** Period offers All (selected), Upcoming, Past and every year
   the contact has a life event in, newest first, each with its count.
2. **Given** a period is chosen, **Then** only life events of that period show, Upcoming listing the
   nearest first and the others the most recent first.
3. **Given** an event type is chosen, **Then** only life events of that type show, and each period's
   count reflects that type.
4. **Given** both filters set and nothing matches, **Then** the screen says nothing matches and offers
   "Clear filters".
5. **Given** a filter is set, **When** "Clear filters" is tapped, **Then** both choices return to All
   and the whole timeline shows from its first page.
6. **Given** filters are set, **When** the screen is rotated or the app returns from the background,
   **Then** the same filters and list show.

---

### User Story 3 - The timeline offline (Priority: P2)

Offline, the timeline screen shows the life events last loaded for it, unfiltered, with the existing
notice that it is not up to date and since when. Online, the copy shows at once and is replaced by the
instance's answer. A pull down (or the Refresh accessibility action) reloads from the first page.

**Why this priority**: The constitution requires every screen showing instance data to be readable
offline.

**Independent Test**: Open a contact's timeline online and scroll through two pages, go offline,
relaunch and open it again: the same events show with the notice.

**Acceptance Scenarios**:

1. **Given** the timeline was loaded online, **When** it is opened offline, **Then** the life events
   loaded last time show, unfiltered, with the "not up to date" notice and its date.
2. **Given** offline, **When** the person reaches the end of the copy, **Then** no further page is
   asked for and the end of the list says more need a connection.
3. **Given** offline, **When** the person chooses a filter, **Then** the screen says filtering needs a
   connection and keeps the copy shown.
4. **Given** a contact whose timeline was never opened online on this phone, **When** it is opened
   offline, **Then** the connection error shows, with Try again.
5. **Given** the session ends or 30 days pass without reaching the instance, **When** the copy is
   erased, **Then** the timeline copy is erased with it.

---

### Edge Cases

- **A page fails to load while scrolling**: the life events already shown stay; a "Try again" row at
  the end loads that page again.
- **The timeline changes while being read** (a life event added or deleted elsewhere): pages may shift
  by one; a refresh starts again from the first page. No life event shows twice on screen.
- **The contact is deleted or no longer reachable** while the screen is open or on refresh: the screen
  says the contact cannot be found and offers to go back, as the contact screen does.
- **A life event type deleted since** still names its life events and is not offered in Event type.
- **A filter chosen offline then back online**: the choice is not applied silently; the person
  chooses again once online.
- **The Overview shows all of a contact's life events** (five or fewer): "See the whole timeline"
  is not shown, as today.
- **Upcoming life events**: the Overview block only shows past ones; the whole timeline shows
  upcoming ones too under All, above the past ones, under an "Upcoming" heading with its count.
- **Group joins and departures**: the web contact timeline mixes them in; the API does not give them
  on this list, so they are not shown here (as in the Overview block).
- **Very large timelines**: pages are loaded as the person scrolls, never the whole timeline at once.

## Requirements *(mandatory)*

### Functional Requirements

**Opening the screen**

- **FR-001**: "See the whole timeline" on a contact's Overview MUST become active and open that
  contact's timeline screen; Back MUST return to the Overview at the same scroll position.
- **FR-002**: The screen MUST be titled "Timeline" and name the contact.

**The list**

- **FR-003**: The screen MUST list every life event the contact took part in, newest first, grouped by
  year with a heading giving the year and its count in the web's words (":count entry|:count entries").
- **FR-004**: Each life event MUST show what the Overview block shows: icon, title, date at its
  precision, place, narrative, and the other participants in the web's words.
- **FR-005**: The list MUST load page by page as the person scrolls, appending each page; a year
  continued across pages MUST keep a single heading; no life event may show twice.
- **FR-006**: A failed page MUST leave the shown life events in place and offer "Try again" at the end
  of the list.
- **FR-007**: A contact with no life event MUST show "Nothing on the timeline yet" and the web's line.

**Filters**

- **FR-008**: The screen MUST offer a Period choice: All (default), Upcoming, Past, then each year with
  a life event for this contact, newest first, each with its count under the current event type.
- **FR-009**: The screen MUST offer an Event type choice: "All event types" (default), then the
  account's life event types grouped by category, in the account's order.
- **FR-010**: Changing a filter MUST reload the list from its first page with only matching life
  events, and the title line MUST say the period and how many entries match.
- **FR-011**: When a filter is set, "Clear filters" MUST be shown and MUST reset both choices; when no
  life event matches, the screen MUST say so and offer "Clear filters".
- **FR-012**: The filters, the loaded list and the scroll position MUST survive rotation and returning
  from the background.

**Offline (constitution Principle VIII)**

- **FR-013**: The life events loaded for the unfiltered timeline MUST be kept in the encrypted offline
  copy of the instance and account, with the period counts, and shown offline with the "not up to date"
  notice and its date.
- **FR-014**: Offline, the screen MUST NOT ask for further pages or apply a filter; it MUST say a
  connection is needed for them.
- **FR-015**: A contact's timeline never loaded online on this phone MUST show the connection error
  with Try again when opened offline.
- **FR-016**: The timeline copy MUST be erased with the rest of the copy (session end, 30 days without
  reaching the instance) and when the instance says the contact no longer exists.
- **FR-017**: Pull down and the Refresh accessibility action MUST reload the list, the counts and the
  types from the first page.

**Language and accessibility**

- **FR-018**: Every text MUST come from string resources, in English and French, using the web's
  wording where the web has it.
- **FR-019**: The screen MUST meet the project's accessibility rules: year headings announced as
  headings, each life event read as one item, filters with names and their current value, loading and
  "Try again" announced, touch targets at least 48 dp, text scaling to 200% without loss.

### Key Entities

- **Life event**: something that happened, on a date known to some precision, with a type, a title,
  an optional place and narrative, and participants (the contact, others, possibly the person using
  the app).
- **Period (slice)**: Upcoming, Past or one year, with how many of the contact's life events it holds
  under the chosen type.
- **Life event type**: the nature of a life event (Meal, Trip, Move...), filed under a category.
- **Timeline copy**: the pages of a contact's unfiltered timeline and its period counts last loaded,
  kept offline per instance and account.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: From a contact's Overview, the person reaches any life event of that contact, however
  old, without leaving the timeline screen.
- **SC-002**: The first life events of the timeline show within 2 seconds of tapping "See the whole
  timeline" on a normal connection, and instantly from the offline copy.
- **SC-003**: For a contact with 500 life events, scrolling stays smooth and each further page shows
  within 2 seconds of reaching the end of the list.
- **SC-004**: Finding the life events of one year, or of one type, takes at most two choices.
- **SC-005**: Every life event is shown exactly once when scrolling a timeline from start to end.
- **SC-006**: The screen passes TalkBack and Accessibility Scanner checks with no blocking issue, in
  English and in French.

## Assumptions

- Only the contact's own timeline is in scope. The vault dashboard's "See the whole timeline" and a
  vault-wide timeline are a later feature.
- Reading only: adding, editing and deleting a life event (the web's Edit, Delete and "Life event"
  buttons) are out of scope; such controls are not shown on this screen.
- Tapping a life event or a participant opens nothing for now; there is no life event screen yet.
- The "With" (contact) filter of the web's vault timeline does not apply: the contact is fixed.
- All (no period) lists upcoming life events first, then past ones, newest first, as the API does
  without a slice.
- Pages hold 25 life events, the API's default.
- "With … and you" / "With you" (the web's wording when the person was there) is left out, as in the
  Overview block: the API does not say which participant is the person using the app.
- Event type offers every type of the account, retired ones included (old life events may use them):
  the API cannot list only the types used in the vault, as the web does.
- The offline copy keeps the unfiltered timeline only, not each filter's list, as People keeps only
  lists without a search.
- Group joins and departures, shown on the web contact timeline, are not given by the life events
  API and stay out, as in the Overview block.
