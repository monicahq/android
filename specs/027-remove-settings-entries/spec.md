# Feature Specification: Remove Notifications, Export and import, and Billing from the settings menu

**Feature Branch**: `2026-12-14-remove-settings-tabs`

**Created**: 2026-12-14

**Status**: Draft

**Input**: User description: "enleve dans les settings, l'onglet Notifications, export and import. enleve billing aussi"

## User Scenarios & Testing *(mandatory)*

### User Story 1 - A settings menu that only lists what works (Priority: P1)

A person opens the settings menu. Today it lists Notifications, Export and import and Billing,
greyed out with "Coming soon", next to the screens that really exist. With this change those three
entries are gone, so the menu does not promise things the app does not offer.

**Why this priority**: It is the whole request.

**Independent Test**: Open the settings menu: Notifications, Export and import and Billing are not
listed, and no empty "Account" heading is left behind.

**Acceptance Scenarios**:

1. **Given** the settings menu, **When** it is opened, **Then** Notifications and Export and import
   are not listed in the "You" group.
2. **Given** the settings menu, **When** it is opened, **Then** Billing is not listed, and the
   "Account" group, which held only Billing, is not shown either.
3. **Given** the settings menu, **When** it is opened, **Then** every other entry (Profile,
   Security and access, Preferences, Logs and all the entries of the other groups) is listed in the
   same order, with the same state (available or "Coming soon") as before.
4. **Given** a person who opens Profile, Preferences or Logs, **When** they use them, **Then** they
   work as before.

---

### User Story 2 - Still correct for screen readers and large text (Priority: P1)

The shortened menu is read in order by TalkBack, group headings stay headings, and nothing is
announced or shown for the removed entries or the removed group.

**Why this priority**: Accessibility is mandatory in this project.

**Independent Test**: With TalkBack on, swipe through the settings menu: the three removed entries
and the "Account" heading are never reached; the last entry is reachable at the largest text size.

**Acceptance Scenarios**:

1. **Given** TalkBack is on, **When** the menu is read, **Then** the removed entries and the
   "Account" heading are not announced and the remaining headings are still announced as headings.
2. **Given** the largest text size, **When** the menu is scrolled to its end, **Then** its last
   entry is fully visible.

---

### Edge Cases

- A group that ends up with no entry is not shown (no heading without entries).
- The wording of the three entries no longer appears anywhere in the app, in English or French.
- Nothing else of the web app's settings is touched: the other "Coming soon" entries stay.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: The settings menu MUST NOT list Notifications.
- **FR-002**: The settings menu MUST NOT list Export and import.
- **FR-003**: The settings menu MUST NOT list Billing.
- **FR-004**: A group of the settings menu with no entry left (the "Account" group) MUST NOT be shown.
- **FR-005**: Every other entry, group, order, state and behaviour of the settings menu and of the
  settings screens MUST stay as before.
- **FR-006**: The texts of the removed entries and of the removed group MUST be removed from the
  English and French texts of the app.
- **FR-007**: The shortened menu MUST stay accessible: headings announced as headings, no gap or
  empty heading, content reachable at any text size.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: 0 of the three removed entries, and 0 empty group headings, appear in the settings menu.
- **SC-002**: 100% of the other settings menu entries keep their position relative to each other and
  their state.
- **SC-003**: With TalkBack, 0 stops on removed entries or on an empty group.

## Assumptions

- "Settings tabs" means the entries of the settings menu opened from the vault screens; the three
  entries are currently shown disabled, "Coming soon".
- Billing is removed because the app will not handle subscriptions; Notifications and Export and
  import are removed from the menu only: they can come back in a later feature.
- Reminders keep working as they do; this does not change how reminders are created or shown.
- Removing the entries is permanent for now: no setting hides or restores them.
