# Feature Specification: Bottom menu without labels

**Feature Branch**: `2026-12-14-remove-bottom-nav-labels`

**Created**: 2026-12-14

**Status**: Draft

**Input**: User description: "je veux qu'on enleve les labels dans le menu en bas de l'ecran. ca ne fonctionne pas bien."

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Navigate with icons only (Priority: P1)

A person inside a vault uses the menu at the bottom of the screen (Dashboard, People, Add, Things,
Knowledge). Each place is shown as an icon alone, without the text under it. The text under the
icons does not display well today (it gets cut, wraps or crowds the bar, notably with long
translations or larger text sizes), so it is removed.

**Why this priority**: It is the whole request, and the bottom menu is on every vault screen.

**Independent Test**: Open the app in a vault, look at the bottom menu in English and in French:
only icons are visible, nothing is cut or overlapping, and each icon still opens its place.

**Acceptance Scenarios**:

1. **Given** a person in a vault, **When** they look at the bottom menu, **Then** they see the five
   icons and no text under them.
2. **Given** the bottom menu, **When** they tap Dashboard, People or Knowledge, **Then** that place
   opens as before and its icon shows it is the current place.
3. **Given** the Add and Things places, which are not available yet, **When** the menu is shown,
   **Then** they still look disabled, as before.
4. **Given** the app in French, or the system text at its largest size, **When** the menu is shown,
   **Then** nothing is cut, wrapped or overlapping.

---

### User Story 2 - Still understandable with a screen reader (Priority: P1)

A person using TalkBack still hears the name of each place, whether it is the current one, and
whether it is unavailable, even though the name is no longer written on screen.

**Why this priority**: Accessibility is mandatory in this project; removing the visible text must
not remove the name.

**Independent Test**: With TalkBack on, move through the bottom menu: each item is announced with
its name, its role as a tab, and its selected or disabled state.

**Acceptance Scenarios**:

1. **Given** TalkBack is on, **When** focus reaches a place, **Then** it announces the place's name
   (for example "People") and whether it is selected.
2. **Given** TalkBack is on, **When** focus reaches Add or Things, **Then** it announces the name
   and that it is unavailable.

---

### Edge Cases

- The current place must still be told apart from the others without relying on colour alone
  (the removed bold text was one of the cues); a high-contrast bar under the current icon is the cue,
  since the indicator pill alone is too faint (about 1.3:1 in the light theme).
- Touch targets of the five places stay at least as large as today.
- The menu looks the same on every vault screen that shows it (Dashboard, People, Contact,
  Knowledge, Note).

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: The bottom menu MUST show no visible text under or next to its five icons.
- **FR-002**: Each place MUST keep a spoken name for screen readers, in the language of the app
  (English default, French).
- **FR-003**: The current place MUST still be visibly different from the others by more than
  colour alone, and MUST still be announced as selected.
- **FR-004**: Unavailable places (Add, Things) MUST still look and be announced as disabled.
- **FR-005**: Each place MUST keep opening the same screen as today, and tapping the current place
  MUST still do nothing.
- **FR-006**: Touch targets MUST remain at least 48dp, and the menu MUST work at the largest system
  text size without anything cut off.
- **FR-007**: The change MUST apply everywhere the bottom menu is shown.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: In every screen showing the bottom menu, in English and French and at the largest
  text size, 0 labels are cut, wrapped or overlapping.
- **SC-002**: With TalkBack, 100% of the five places are announced with a name and their state.
- **SC-003**: People can still reach Dashboard, People and Knowledge in one tap from any vault
  screen showing the menu.

## Assumptions

- "Labels" means the text under each icon of the bottom menu in a vault; the icons stay.
- The menu keeps its five places and its order; only the visible text goes.
- The accessible names reuse the texts already translated for the labels, so no new wording is
  needed in either language.
- The top bar and the vault switcher are not part of this change.
