# Feature Specification: Open a Contact from the Vault Dashboard

**Feature Branch**: `2026-12-07-vault-home-contact-links`

**Created**: 2026-12-07

**Status**: Draft

**Input**: User description: "dans l'ecran d'accueil d'un vault, je veux qu'on pusse cliquer sur les
contacts dans la liste Favourite people, et Recently viewed."

**Builds on**: `specs/006-vault-detail`, whose dashboard shows the Favourite people and Recently
viewed cards with up to three person rows each (face, name and, for Recently viewed, when the page was
last viewed), as display only; and `specs/009-contact-page`, the contact's screen opened today from
People and Search.

**Web app reference**: `resources/views/app/vaults/show.blade.php` and
`app/ViewModels/Vaults/VaultDashboardViewModel.php` in the Monica repo. On the web, every row of
Favourite people and Recently viewed is a link to that contact's page. Opening a contact's page, on
the web or through the API (`GET /api/v1/vaults/{vault}/contacts/{contact}`), records a visit
(`RecordContactVisit`), which is what Recently viewed lists. No new endpoint is needed.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Open a favourite contact from the dashboard (Priority: P1)

On a vault's dashboard, the person sees Phoebe Buffay among their Favourite people. They tap her row
and her contact screen opens, the same screen People opens. Back returns to the dashboard as they left
it.

**Why this priority**: Favourites exist so the people someone opens every week are one step away. Today
the dashboard shows them but the person must go through People to reach them, which defeats the point.

**Independent Test**: With Phoebe Buffay as a favourite of the vault, open the dashboard and tap her
row: her contact screen opens with her name as heading. Tap back: the dashboard shows again, with the
same cards folded or unfolded.

**Acceptance Scenarios**:

1. **Given** Favourite people lists Phoebe Buffay, **When** her row is tapped, **Then** her contact
   screen opens, with her name in the top bar and as heading.
2. **Given** a contact screen opened from the dashboard, **When** back is tapped (top bar or system
   back), **Then** the dashboard shows again, scrolled and folded as it was.
3. **Given** TalkBack, **When** a favourite row is focused, **Then** it is read as one item with the
   contact's name and announced as a button that opens it, and a double tap opens the contact.
4. **Given** a keyboard or switch access, **When** a favourite row is focused and activated, **Then**
   the contact opens, as with a tap.

---

### User Story 2 - Open a recently viewed contact from the dashboard (Priority: P1)

On the same dashboard, Recently viewed lists the people the person last opened. Tapping one of them
opens that contact's screen, the same way.

**Why this priority**: Recently viewed is the quickest way back to somebody just looked at; a list that
cannot be opened only tells the person where they were, not how to get back there.

**Independent Test**: Open Chandler Bing on the web, then open the vault's dashboard in the app:
Chandler is in Recently viewed. Tap his row: his contact screen opens.

**Acceptance Scenarios**:

1. **Given** Recently viewed lists Chandler Bing, viewed "Yesterday", **When** his row is tapped,
   **Then** his contact screen opens.
2. **Given** TalkBack, **When** a recently viewed row is focused, **Then** it is read as one item with
   the contact's name and when it was viewed ("Chandler Bing, Yesterday"), announced as a button that
   opens it.
3. **Given** a contact opened from the app, **When** the dashboard is next refreshed, **Then** that
   contact appears first in Recently viewed, as the instance now lists them.

---

### Edge Cases

- **Offline, dashboard read from its copy**: rows stay tappable. The contact screen shows its own
  offline copy when it has one, or its existing connection message when the contact was never opened on
  this phone (`specs/009-contact-page`, User Story 5).
- **A contact deleted or moved out of the vault** since the dashboard was loaded: the contact screen
  says it cannot be found and offers to go back, as from People.
- **A partial contact** among the favourites or recently viewed: it opens like any other contact, with
  the "Partial contact" badge on its screen.
- **A favourite unmarked from the contact screen** opened from the dashboard: the dashboard shows the
  change when it is next refreshed, as `specs/012-contact-favourite` already states.
- **A folded card**: its rows are hidden and cannot be tapped; unfolding it makes them tappable again.
- **A double tap or two quick taps** on a row: one contact screen opens, not two stacked copies.
- **Largest font size**: a row grows with its text, its whole surface stays tappable, and the target is
  never smaller than 48 by 48 dp.
- **The vault switcher menu open**: rows underneath cannot be tapped until it closes.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: Tapping a row of Favourite people on the vault dashboard MUST open that contact's screen
  in the same vault, the screen People and Search open.
- **FR-002**: Tapping a row of Recently viewed on the vault dashboard MUST open that contact's screen in
  the same vault.
- **FR-003**: The whole row MUST be the tap target (face, name and, for Recently viewed, when it was
  viewed), at least 48 by 48 dp, with the visual feedback used by the rows of People.
- **FR-004**: Each row MUST be exposed to assistive technologies as one item with the button role, its
  label being the contact's name, followed for Recently viewed by when it was viewed, as shown.
- **FR-005**: Going back from a contact screen opened from the dashboard MUST show the dashboard as it
  was left: same vault, same folded cards, same scroll position.
- **FR-006**: Opening a contact from the dashboard MUST behave as opening it from People in every state
  the contact screen already handles: loading, error with retry, not found, offline copy, no copy.
- **FR-007**: A burst of taps on a row MUST open only one contact screen.
- **FR-008**: The other rows of the dashboard (Timeline, Needs your attention) and the "see all"
  buttons MUST stay as they are; this feature does not make them tappable.
- **FR-009**: Any new text (for example an accessibility hint) MUST be in string resources, in English
  and French.

### Key Entities

- **Person row**: a contact shown in Favourite people or Recently viewed, identified by its id within
  the vault; already present on the dashboard, now also the way into that contact.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: From the dashboard, a favourite or recently viewed contact is reached in one tap, against
  at least three today (People, then scroll or filter, then the contact).
- **SC-002**: Every row of Favourite people and Recently viewed opens the right contact, 100% of the
  time, online and offline.
- **SC-003**: With TalkBack on, a person can open a favourite and a recently viewed contact from the
  dashboard and come back to it without sighted help.
- **SC-004**: Accessibility Scanner reports no issue on the dashboard rows (touch target, label).

## Assumptions

- The contact screen of `specs/009-contact-page` is reused as is; no change to it is needed.
- The dashboard is not refreshed automatically when coming back from a contact screen; it keeps its
  current behaviour (refresh on its usual triggers). A visit just recorded, or a favourite just
  changed, shows at the next refresh.
- The instance records the visit when the contact screen loads the contact, as the API already does;
  the app sends nothing more.
- Making Timeline and Needs your attention rows tappable, and the "All favourites" / "See all" buttons,
  are separate features.
- Offline reading (Principle VIII) is met by the dashboard and the contact screen as they already
  are; this feature adds no new data to keep, so it needs no exception.
