# Feature Specification: Keep the bottom menu in the settings screens

**Feature Branch**: `2026-12-14-keep-bottom-bar-settings`

**Created**: 2026-12-14

**Status**: Draft

**Input**: User description: "quand on est dans une des pages des settings, une fois dans l'ecran (par ex, preferences), il faut garder la bottom bar de navigation."

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Move on from a settings screen in one tap (Priority: P1)

A person is in a vault, opens the settings menu and picks a screen (Profile, Preferences, Logs).
Today the bottom menu (Dashboard, People, Add, Things, Knowledge) disappears and the only way out
is Back. With this change the bottom menu stays at the bottom of the settings screen, exactly as
on the vault screens, so the person can go straight to Dashboard, People or Knowledge of the vault
they came from.

**Why this priority**: It is the whole request: settings screens must not feel like a dead end.

**Independent Test**: In a vault, open the settings menu, open Preferences: the bottom menu is
visible. Tap People: the People of that vault opens.

**Acceptance Scenarios**:

1. **Given** a person in a vault, **When** they open Profile, Preferences or Logs from the settings
   menu, **Then** the bottom menu is shown at the bottom of that screen, looking and behaving as in
   the vault.
2. **Given** a settings screen with the bottom menu, **When** they tap Dashboard, People or
   Knowledge, **Then** that place of the vault they came from opens.
3. **Given** a settings screen, **When** the bottom menu is shown, **Then** none of its places is
   shown as the current one, since a settings screen is not one of them.
4. **Given** a settings screen, **When** they tap Back, **Then** they return to the screen they came
   from, as before.
5. **Given** the Logs screen, **When** they open the list of every email sent, **Then** the bottom
   menu is shown there too.

---

### User Story 2 - Still correct for screen readers and large text (Priority: P1)

The bottom menu on a settings screen is announced and sized exactly as in the vault: names, tab
role, disabled state for Add and Things, 48dp touch targets, nothing hiding the screen's content or
its buttons.

**Why this priority**: Accessibility is mandatory in this project.

**Independent Test**: With TalkBack on and the largest text, open Preferences: the menu is
announced as in a vault, and the last setting on the screen can still be scrolled to above the
menu.

**Acceptance Scenarios**:

1. **Given** TalkBack is on, **When** focus reaches the bottom menu on a settings screen, **Then**
   each place is announced with its name and its disabled state, and none is announced as selected.
2. **Given** the largest text size, **When** a long settings screen is scrolled to its end,
   **Then** its last element is fully visible above the bottom menu.

---

### Edge Cases

- A settings screen opened when there is no vault to go back to (for example from the vault list
  before a vault is opened): the bottom menu has no vault to open, so it is not shown.
- Switching the vault is not possible from a settings screen (the vault switcher is not there);
  the bottom menu always leads to the vault the person came from.
- The settings menu opened from a settings screen, then another settings screen picked: the bottom
  menu stays and still leads to the same vault.
- Offline: the bottom menu works the same; the places it opens already handle being offline.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: Every settings screen the app has (Profile, Preferences, Logs, and the list of every
  email sent opened from Logs), and every one added later, MUST show the bottom menu when a vault is
  known.
- **FR-002**: The bottom menu on a settings screen MUST look, be named and be announced as in a
  vault, including Add and Things shown disabled.
- **FR-003**: Tapping Dashboard, People or Knowledge on a settings screen MUST open that place of the
  vault the person came from.
- **FR-004**: No place MUST be shown or announced as the current one on a settings screen.
- **FR-005**: When no vault is known, the settings screen MUST be shown without the bottom menu and
  without a gap where it would be.
- **FR-006**: The bottom menu MUST NOT hide any content or action of the settings screen at any text
  size; the content MUST stay reachable by scrolling.
- **FR-007**: Back, the settings menu and everything else on the settings screens MUST work as before.
- **FR-008**: The change MUST apply in English and French without new visible text.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: 100% of the settings screens opened from inside a vault show the bottom menu.
- **SC-002**: From any settings screen, a person reaches Dashboard, People or Knowledge in one tap.
- **SC-003**: At the largest text size, 0 elements of a settings screen are hidden behind the bottom
  menu.
- **SC-004**: With TalkBack, 100% of the five places are announced with a name and their state.

## Assumptions

- "The pages of the settings" means the screens opened from the settings menu: Profile, Preferences,
  Logs and its list of emails sent. The settings menu itself is unchanged.
- The vault used is the one the person was in when they opened the settings menu (the screen
  underneath); settings belong to the account, so no vault is highlighted as current.
- The top bar of the settings screens is unchanged (no vault switcher is added).
- The bottom menu itself (places, icons, order, names) is unchanged and reused as is.
