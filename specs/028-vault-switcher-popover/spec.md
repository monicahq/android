# Feature Specification: Vault switcher menu opens under the vault name, almost full width

**Feature Branch**: `2026-12-14-vault-switcher-popover`

**Created**: 2026-12-14

**Status**: Draft

**Input**: User description: "pour le switch de vaults dans le header, on a mis le vault selector en full width maintenant. c'est horriblement pas elegant. je veux que quand on clique sur le nom du vault, on ait le petit modal qui s'ouvre en dessous du nom du vault, dans un modal qui prend \"presque\" toute la largeur, mais pas tout, afin que ca reste elegant. l'ancien modal, avant ce changement, etait bien - il fallait juste lui faire prendre plus de place horizontale"

## User Scenarios & Testing *(mandatory)*

### User Story 1 - A vault menu that looks like a menu, not a bar (Priority: P1)

A person taps the vault name in the top bar. The list of their vaults opens as a floating card
right under the vault name, as it did before the menu became full width. The card is wider than the
old one, so long vault names and the contact counts fit comfortably, but it stops short of the
screen edges: a margin stays visible on the left and on the right, so it reads as a card floating
over the screen and not as a band stuck to the window.

**Why this priority**: It is the whole request: the full-width menu is not elegant.

**Independent Test**: Open the menu on a phone: the card starts just below the vault name, covers
almost all the width with an equal margin on both sides, has rounded corners and a shadow, and the
screen behind it is still visible on both sides.

**Acceptance Scenarios**:

1. **Given** a vault screen, **When** the person taps the vault name, **Then** a card opens
   directly under the vault name, with the vault name still visible above it.
2. **Given** the card is open, **When** it is looked at, **Then** it is wider than the menu
   before the full-width change, never touches the left or right edge of the screen, and keeps the
   same margin on both sides.
3. **Given** the card is open, **When** it is looked at, **Then** it lists the same content as
   today in the same order: the heading "Your vaults", every vault with its square, name, contact
   count, "Default" mark and a check on the current one, then "All vaults".
4. **Given** the card is open, **When** the person taps outside it, presses back, or picks a vault
   or "All vaults", **Then** it closes and the pick behaves as before.
5. **Given** a tablet, a landscape phone or a very wide window, **When** the card opens, **Then**
   it keeps a comfortable width (it does not stretch across the whole window) and is still placed
   under the vault name.

---

### User Story 2 - Still correct for screen readers, large text and small screens (Priority: P1)

The reshaped menu keeps its current accessible behaviour: the vault name announces that it opens
a list and whether it is expanded, the heading is a heading, the current vault is announced as
selected, every row stays at least 48dp high, and the card still scrolls when it is taller than the
available room (many vaults, largest font size, landscape).

**Why this priority**: Accessibility is mandatory in this project.

**Independent Test**: With TalkBack on, open the menu and swipe through it; at the largest font
size and in landscape, every vault and "All vaults" can be reached.

**Acceptance Scenarios**:

1. **Given** TalkBack is on, **When** the person opens the menu, **Then** the same states and
   labels are announced as today (expanded/collapsed, heading, selected vault).
2. **Given** the largest font size or a landscape phone, **When** the menu is open, **Then** the card
   scrolls, never goes off the screen, and the text is not cut off.
3. **Given** a right-to-left language, **When** the menu opens, **Then** the margins are still equal on
   both sides.

---

### Edge Cases

- The account has a single vault: the menu opens the same way, with that vault checked and
  "All vaults".
- A vault name is very long: it wraps on two lines and is cut with an ellipsis after that, inside
  the card; the card does not grow wider.
- The vault name in the top bar is short and sits in the middle of the bar: the card is still
  centred on the screen with equal side margins, it is not stuck under the name.
- The device is rotated while the menu is open: the card is laid out again with the same rules.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: Tapping the vault name in the top bar MUST open the vault menu as a floating card
  placed directly under the top bar, just below the vault name.
- **FR-002**: The card MUST be almost as wide as the screen: wider than the menu before the
  full-width change, but with the same visible margin on its left and its right.
- **FR-003**: On wide windows (tablet, landscape) the card MUST NOT stretch across the whole window;
  it keeps a comfortable maximum width.
- **FR-004**: The card MUST look like a card floating over the screen: rounded corners and a
  shadow, and not a band as wide as the window.
- **FR-005**: The card MUST keep its content, order and behaviour: heading, one row per vault
  (square, name, contact count, "Default", check on the current one), the "All vaults" row, and the
  closing on outside tap, back, or pick.
- **FR-006**: The card MUST scroll when its content is taller than the room left on the screen.
- **FR-007**: Opening and closing the menu MUST keep the same accessibility behaviour as today
  (role, expanded/collapsed state, heading, selected state, touch targets of at least 48dp, support
  for the largest font size and right-to-left languages).
- **FR-008**: No text changes: every string already exists in English and French.
- **FR-009**: The change applies to every screen that shows the vault top bar.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: On a standard phone in portrait, the open card leaves a visible margin of at least
  12dp and at most 24dp on each side, and the two margins are equal.
- **SC-002**: The card's top edge touches the bottom edge of the top bar on every screen that has
  the vault top bar.
- **SC-003**: With a vault name of 60 characters, the card is no wider than with a 5-character
  name.
- **SC-004**: At the largest font size, every vault and "All vaults" can be reached and activated.
- **SC-005**: The person who asked for the change confirms by hand that the menu is elegant again
  on their phone.

## Assumptions

- "Under the vault name" means directly below the top bar that holds the vault name, as the menu
  did before the full-width change; the card is horizontally centred on the screen, not aligned to
  the left of the name, because it is almost as wide as the screen.
- The side margin is a fixed small value (16dp) and the maximum width on large windows about 560dp.
  Exact values are a design detail settled in planning.
- The menu content, the vault top bar, and the way vaults are loaded are unchanged.
- Offline reading (principle 8) is unaffected: this is a presentation change, no new instance data
  is shown.
- Unit tests: the width and position rules are non-UI logic where possible and tested in JVM
  tests; the rest is checked by previews and by hand, as the project has no UI tests.
