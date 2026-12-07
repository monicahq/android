---

description: "Task list for opening a contact from the vault dashboard"
---

# Tasks: Open a Contact from the Vault Dashboard

**Input**: Design documents from `specs/013-vault-home-contact-links/`

**Prerequisites**: plan.md, spec.md, research.md, data-model.md, contracts/dashboard-contact-navigation.md, quickstart.md

**Tests**: The constitution asks for unit test tasks per story. This feature adds no logic (research R4):
the test tasks check that the contact id each row opens is already asserted, and add the assertion if
it is missing. No UI test (Principle IV).

**Organization**: US1 (Favourite people) and US2 (Recently viewed) share the same row composable; the
foundational phase threads the action once, then each story turns its rows on.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies)
- **[Story]**: US1 or US2

---

## Phase 1: Setup

No setup: no dependency, module or resource to add.

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: the `onContact` action exists from the navigation graph down to the rows, doing nothing yet.

- [X] T001 Add `onContact: (String) -> Unit = {}` to `VaultActions` and an `onContact: (String) -> Unit` parameter to `VaultRoute`, passed into `VaultActions`, as in contracts/dashboard-contact-navigation.md (data-model.md `VaultActions.onContact`) in app/src/main/java/com/monicahq/android/vault/VaultScreen.kt
- [X] T002 Wire `onContact` in the `composable<VaultDestination>` block: `entry.ifOnTop { navController.navigate(ContactDestination(vaultId, contactId)) }`, the vault id read from `entry.toRoute<VaultDestination>().id`, as People's `onContact` (research R1, R2) in app/src/main/java/com/monicahq/android/SignedInApp.kt
- [X] T003 Give the private `Row` composable an `onClick: (() -> Unit)? = null` parameter: when set, add `.clickable(role = Role.Button, onClick = onClick)` after `heightIn` and before `padding`, keep `semantics(mergeDescendants = true)` and the cleared leading face; update its KDoc ("read as one item, a button when it opens something") (research R3) in app/src/main/java/com/monicahq/android/vault/VaultScreen.kt
- [X] T004 Pass `actions.onContact` from `Sections` to `SectionCardView` and on to `SectionRows` as an `onContact: (String) -> Unit` parameter in app/src/main/java/com/monicahq/android/vault/VaultScreen.kt

**Checkpoint**: the app builds; nothing is tappable yet.

---

## Phase 3: User Story 1 - Open a favourite contact from the dashboard (Priority: P1) 🎯 MVP

**Goal**: a row of Favourite people opens that contact's screen; back returns to the dashboard as left.

**Independent Test**: tap Phoebe Buffay in Favourite people → her contact screen; back → the dashboard,
same folded cards and scroll (quickstart steps 1, 3, 5).

### Tests for User Story 1

- [X] T005 [P] [US1] Check that app/src/test/java/com/monicahq/android/vault/VaultDashboardRepositoryTest.kt asserts the Favourite people rows' `PersonRow.id` (data-model.md `PersonRow.id`) from the instance and from the offline copy; add the assertion to the existing favourites test if missing

### Implementation for User Story 1

- [X] T006 [US1] In `SectionRows`, call `PersonRowView(row, avatars, now, onClick = { onContact(row.id) })`, and make `PersonRowView` forward `onClick` to `Row`; Timeline and Needs your attention rows pass none (FR-001, FR-003, FR-008) in app/src/main/java/com/monicahq/android/vault/VaultScreen.kt
- [X] T007 [US1] Update the `VaultScreen` KDoc: Favourite people and Recently viewed rows open the contact; other rows and "See all" are still disabled in app/src/main/java/com/monicahq/android/vault/VaultScreen.kt

**Checkpoint**: US1 works on its own (quickstart steps 1, 3, 4, 5).

---

## Phase 4: User Story 2 - Open a recently viewed contact from the dashboard (Priority: P1)

**Goal**: a row of Recently viewed opens that contact; TalkBack reads its name and when it was viewed.

**Independent Test**: open Chandler Bing on the web, refresh the dashboard, tap him in Recently viewed →
his contact screen (quickstart steps 2, 8).

### Tests for User Story 2

- [X] T008 [P] [US2] Check that app/src/test/java/com/monicahq/android/vault/VaultDashboardRepositoryTest.kt asserts the Recently viewed rows' `PersonRow.id` and `PersonRow.viewedAt` (data-model.md `PersonRow.id`) from the instance and from the offline copy; add the assertion to the existing recent test if missing

### Implementation for User Story 2

- [X] T009 [US2] Confirm the Recently viewed card goes through the same `PersonRow` branch of `SectionRows` as T006 (one code path for both cards) and that the merged label reads "name, when viewed" with the button role (FR-002, FR-004); no extra code expected in app/src/main/java/com/monicahq/android/vault/VaultScreen.kt

**Checkpoint**: both stories work.

---

## Phase 5: Polish & Cross-Cutting Concerns

- [X] T010 Run `./gradlew spotlessApply lintDebug testDebugUnitTest koverVerifyDebug assembleDebug` and fix anything it reports
- [ ] T011 Check the existing dashboard previews still render (light and dark, largest font) in app/src/main/java/com/monicahq/android/vault/VaultScreen.kt
- [X] T012 Run the `accessibility-reviewer` agent on the change and fix its findings
- [ ] T013 Walk through specs/013-vault-home-contact-links/quickstart.md by hand on an emulator: taps, double tap, folded card, offline copy, deleted contact, TalkBack, keyboard, Accessibility Scanner
- [X] T014 [P] Add the feature to docs/FEATURES.md with the `feature-documentator` skill

**Notes from implementation**

- T004: `SectionCardView` takes `actions` instead of its `onToggle` and `onTryAgain` lambdas, so its parameter count does not grow.
- T005: already asserted. T008: the Recently viewed copy was not asserted; added `recently viewed is kept with the contacts to open and when they were viewed`.
- T011: the previews compile; they were not opened in Android Studio.
- T013, done on the `monica-phone` emulator at the largest font: favourite and recently viewed rows open the contact; a double tap opens one screen; back keeps Timeline folded; Timeline and attention rows are not clickable; each row is one clickable node about 75 dp high. Not done: TalkBack by voice, keyboard and Switch Access, Accessibility Scanner, offline, a deleted contact.

---

## Dependencies & Execution Order

- Phase 2 (T001–T004) blocks both stories. T001 before T002 (`VaultRoute` signature); T003 and T004
  touch the same file as T001, so they run in sequence.
- US1 (T005–T007) then US2 (T008–T009): T009 only verifies what T006 enables.
- Polish after both stories; T014 can run any time after T006.

## Parallel Opportunities

- T005 and T008 (test file) can run alongside Phase 2 and T006 (main sources).
- T014 (docs) alongside T010–T013.

```text
# Example
T005 [US1] VaultDashboardRepositoryTest.kt   ‖   T006 [US1] VaultScreen.kt
```

## Implementation Strategy

1. Phase 2, then US1: the MVP, favourites open from the dashboard.
2. US2 comes with it for free (same rows); verify it.
3. Polish: definition of done, accessibility review, check by hand, features list.
