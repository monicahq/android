# Tasks: Bottom menu without labels

**Input**: Design documents from `specs/024-remove-bottom-nav-labels/`

**Prerequisites**: plan.md, spec.md, research.md, data-model.md, quickstart.md

**Tests**: No new unit test: no ViewModel, repository or non-UI logic changes (plan.md, Constitution
Check). No UI tests (Principle IV): previews and a check by hand.

**Organization**: One file changes, `app/src/main/java/com/monicahq/android/vault/VaultChrome.kt`.
US1 removes the visible text; US2 keeps the names for screen readers. Both edit the same file, so
they run in order, and US2 must land in the same commit as US1 (never ship icons without names).

## Format: `[ID] [P?] [Story] Description`

## Phase 1: Setup

No setup: no new dependency, string or configuration. `data-model.md`: no data change.

## Phase 2: Foundational

None.

---

## Phase 3: User Story 1 - Navigate with icons only (Priority: P1) 🎯 MVP

**Goal**: The bottom menu shows five icons and no text.

**Independent Test**: `quickstart.md` steps 1 to 4.

- [X] T001 [US1] In `app/src/main/java/com/monicahq/android/vault/VaultChrome.kt`, remove the `label`
  argument of every `NavigationBarItem` in `VaultNavigationBar`, `Place` and `Disabled` (including the
  Add item), and the now unused `label` parameters, `FontWeight`/`Text` imports if unused. Keep the
  indicator pill, the `if (!selected) onClick()` behaviour and the disabled items as they are.
- [X] T002 [US1] In the same file, add previews of `VaultNavigationBar` inside `MonicaTheme`: light,
  dark, and `fontScale = 2f`, with People as the current place (follow the existing preview style at
  the end of the file).

**Checkpoint**: the menu is icon-only and still navigates.

---

## Phase 4: User Story 2 - Still understandable with a screen reader (Priority: P1)

**Goal**: Each place keeps its name, role and state for TalkBack.

**Independent Test**: `quickstart.md` step 5.

- [X] T003 [US2] In `VaultChrome.kt`, give each icon of `Place` and `Disabled` the existing string as
  its `contentDescription` (`stringResource(label)`, strings `dashboard_tab_*` from
  `app/src/main/res/values/strings.xml` and `values-fr/strings.xml`, no new string). Keep the `label`
  parameter of those two functions for this purpose.
- [X] T004 [US2] In the same file, give the Add item's plus icon the `dashboard_tab_add` string as its
  `contentDescription` instead of `null`.
- [X] T005 [US2] Add a French preview of the bar (`locale = "fr"`) to check the names and the layout.

**Checkpoint**: the same previews, names present, nothing visible beyond icons.

---

## Phase 5: Polish & Cross-Cutting Concerns

- [X] T006 Add an entry to `docs/FEATURES.md` following the `feature-documentator` skill.
- [X] T007 Run `./gradlew spotlessApply lintDebug testDebugUnitTest koverVerifyDebug assembleDebug`
  and fix what fails.
- [ ] T008 Run the `accessibility-reviewer` agent on `VaultChrome.kt`, then do the by-hand checks of
  `quickstart.md` (emulator: English, French, largest font; TalkBack; Accessibility Scanner).

## Dependencies & Order

T001 → T002 → T003 → T004 → T005 → T006 → T007 → T008. All in one file, nothing parallel.

## Implementation Strategy

Do US1 and US2 together in one commit: MVP is the whole feature, because removing the text without
the names would break TalkBack.
