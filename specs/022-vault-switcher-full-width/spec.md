# Feature Specification: Full-width vault switcher menu

**Feature Branch**: `2026-12-14-vault-switcher-full-width`

**Created**: 2026-12-14

**Status**: Draft

**Input**: User description: "Quand on est dans une voûte, on a en haut au milieu un switcher qui
permet de changer de voûte ou d'aller dans la liste des voûtes. Le problème c'est que il ne prend
pas toute la largeur, ce pop-up qui ouvre la liste des voûtes. Je veux qu'il prenne toute la
largeur."

**Changes**: The vault switcher at the top of every vault screen opens a menu listing the account's
vaults and a "All vaults" entry. That menu is a small floating card, narrower than the screen. It
now spans the full width of the screen.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Pick a vault from a menu as wide as the screen (Priority: P1)

Inside a vault, a person taps the switcher in the middle of the top bar. The menu that opens spans
the whole width of the screen, edge to edge, instead of a narrow card hanging under the switcher.
Vault names are easier to read and to tap, and long names are no longer cut short.

**Why this priority**: This is the whole request. The narrow menu is the only thing being changed.

**Independent Test**: Open a vault, tap the switcher, and check that the menu touches both side
edges of the screen, on a phone in portrait and in landscape.

**Acceptance Scenarios**:

1. **Given** a person is in a vault, **When** they tap the switcher, **Then** the menu opens
   directly under the top bar and spans the full width of the screen.
2. **Given** the menu is open, **When** the person looks at it, **Then** it shows the same content
   as before: the "Your vaults" heading, every vault of the account with the current one marked,
   and the "All vaults" entry.
3. **Given** the menu is open, **When** the person taps a vault, **Then** that vault opens and the
   menu closes. **When** they tap "All vaults", **Then** the list of vaults opens and the menu
   closes.
4. **Given** the menu is open, **When** the person taps outside it, presses back, or taps the
   switcher again, **Then** the menu closes and nothing changes.

---

### User Story 2 - Works at every size and setting (Priority: P2)

The full-width menu stays usable with large fonts, long vault names, many vaults, TalkBack, a
tablet or foldable, and either screen orientation.

**Why this priority**: A wider menu must not trade away readability or accessibility for looks.

**Independent Test**: Set the font size to its largest, create a vault with a very long name and
more vaults than fit on screen, then open the menu in portrait and landscape and with TalkBack on.

**Acceptance Scenarios**:

1. **Given** a vault with a very long name, **When** the menu is open, **Then** the name uses the
   extra width and wraps or truncates cleanly without hiding the "current vault" mark.
2. **Given** more vaults than fit on screen, **When** the menu is open, **Then** the person can
   scroll to reach every vault and the "All vaults" entry.
3. **Given** TalkBack is on, **When** the menu opens, **Then** focus moves into the menu, each
   entry is announced with its name and whether it is the current vault, and closing the menu
   returns focus to the switcher.
4. **Given** a large screen (tablet, unfolded foldable), **When** the menu opens, **Then** it spans
   the width of the window the app is in, not beyond it.

---

### Edge Cases

- The account has a single vault: the menu still spans the full width with that one vault and the
  "All vaults" entry.
- The screen rotates while the menu is open: the menu stays open and adapts to the new width.
- The app runs in split-screen or a freeform window: the menu spans the width of the app's window.
- The menu must not hide the switcher itself: the person can still see which vault they are in and
  tap the switcher to close it.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: The vault switcher menu MUST span the full width of the app's window, edge to edge,
  on every vault screen where the switcher appears.
- **FR-002**: The menu MUST open directly under the switcher's top bar and keep its current content
  and order: heading, the account's vaults with the current one marked, a divider, "All vaults".
- **FR-003**: Choosing a vault MUST open it and close the menu; choosing "All vaults" MUST open the
  vault list and close the menu; tapping outside, pressing back or tapping the switcher MUST close
  the menu without any change.
- **FR-004**: Vault names MUST use the extra width, and a name too long for it MUST be shortened
  cleanly without hiding the current-vault mark.
- **FR-005**: The menu MUST stay scrollable when its content is taller than the space available.
- **FR-006**: The menu MUST keep its accessibility behaviour: a heading for the section, a name and
  a selected state per vault, touch targets of at least 48 dp, focus moving into the menu on open
  and back to the switcher on close, at any font size.
- **FR-007**: The menu MUST remain readable in light and dark themes, with the same text and
  background contrast as today.
- **FR-008**: Texts stay in string resources; no new text is needed, and English and French remain
  unchanged.

### Key Entities *(include if feature involves data)*

- **Vault switcher**: The control in the middle of the top bar of a vault screen, showing the
  current vault and opening the menu.
- **Vault menu**: The list opened by the switcher: the account's vaults and the "All vaults" entry.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: On a phone in portrait and in landscape, the open menu touches both side edges of the
  screen, with no visible gap on either side.
- **SC-002**: A person can open any vault from the menu in two taps, as before, with no regression
  in the actions available.
- **SC-003**: At the largest font size, with TalkBack on, every entry of the menu can be reached,
  announced and activated.
- **SC-004**: Every behaviour of the menu (open, choose a vault, choose "All vaults", dismiss) stays
  covered by unit tests of the screen's state holder.

## Assumptions

- "Full width" means the width of the app's window, not necessarily a phone's physical screen.
- The menu keeps its place under the top bar; only its width changes. Its look (rounded corners,
  border, colours) may be adjusted so it sits well edge to edge.
- The vaults shown, their order, and how the current vault is marked are unchanged.
- This is a pure presentation change: no API, data or offline-reading change. The vault list shown
  offline follows the existing offline behaviour.
- Applies everywhere the vault switcher appears (the vault's home, people, knowledge and any other
  vault place using the same top bar).
