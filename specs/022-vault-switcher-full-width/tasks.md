# Tasks: Full-width vault switcher menu

**Input**: Design documents from `specs/022-vault-switcher-full-width/`

**Prerequisites**: plan.md, spec.md, research.md, data-model.md, quickstart.md

**Tests**: Required by the constitution (Principle III) for non-UI logic: the position provider is
unit tested, written first and failing. The screen itself has no UI tests (Principle IV): previews
and a check by hand.

**Organization**: One file changes, `app/src/main/java/com/monicahq/android/vault/VaultChrome.kt`.
US1 makes the menu full width; US2 makes it hold up at every size and setting.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies)
- **[Story]**: Which user story this task belongs to (US1, US2)

## Phase 1: Setup

No setup: no new dependency, module, string or configuration. `data-model.md`: no data change.

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: The pure position of the menu, as in `research.md` R2 and R5.

- [X] T001 Write a failing test in `app/src/test/java/com/monicahq/android/vault/VaultMenuPositionTest.kt`:
  `the menu starts at the left edge of the window` (x is 0 for any anchor x and window width) and
  `the menu opens at the bottom edge of the top bar` (y equals the anchor's top, whatever the popup
  size and the layout direction)
- [X] T002 Implement in `app/src/main/java/com/monicahq/android/vault/VaultChrome.kt` a public
  `VaultMenuPosition` class implementing `PopupPositionProvider` (x = 0, y = `anchorBounds.top`) so
  T001 passes

---

## Phase 3: User Story 1 - Pick a vault from a menu as wide as the screen (Priority: P1) 🎯 MVP

**Goal**: The menu spans the window width, right under the top bar, with the same content and actions.

**Independent Test**: Open a vault, tap the switcher: the menu touches both edges, in portrait and
landscape (`quickstart.md` steps 1 to 4).

- [X] T003 [US1] In `app/src/main/java/com/monicahq/android/vault/VaultChrome.kt`, remove the
  `DropdownMenu` from `VaultSwitcher` and emit, as the last child of the `Column` in `VaultTopBar`
  (after the divider), a `Popup(popupPositionProvider = VaultMenuPosition(), onDismissRequest =
  switcher.onClose, properties = PopupProperties(focusable = true, usePlatformDefaultWidth =
  false))` shown only while `switcher.open` and `switcher.vault` is not null
- [X] T004 [US1] In the same file, extract the menu content into a private `VaultMenu(vault,
  switcher)` composable: a `Surface` with `Modifier.fillMaxWidth()`, the background colour and the
  bottom border of the current menu, no rounded top corners; same entries and order (heading, vaults
  with the current one marked, divider, "All vaults"); entries use `fillMaxWidth()`. Choosing a
  vault or "All vaults" calls the same lambdas as today
- [X] T005 [US1] In the same file, add `@Preview` functions of the open menu in light and dark with
  three vaults (one current, one default), following the previews already in the vault package

**Checkpoint**: US1 works on its own: full-width menu, same actions.

---

## Phase 4: User Story 2 - Works at every size and setting (Priority: P2)

**Goal**: Readable, scrollable and accessible at the largest font, with long names, many vaults and
TalkBack.

**Independent Test**: `quickstart.md` steps 2 and 5 to 7.

- [X] T006 [US2] In `VaultMenu` of `app/src/main/java/com/monicahq/android/vault/VaultChrome.kt`,
  put the entries in a `Column` with `verticalScroll(rememberScrollState())` and `heightIn(max =
  0.6f × LocalConfiguration.current.screenHeightDp.dp)`, so many vaults or large fonts scroll
  instead of overflowing (FR-005)
- [X] T007 [US2] In `VaultMenuItem` of the same file, let the vault name wrap on 2 lines with
  `TextOverflow.Ellipsis` and keep the trailing check visible and the `selected` semantics (FR-004,
  FR-006)
- [X] T008 [P] [US2] Add previews in the same file: a very long vault name, and many vaults with
  `fontScale = 2f`

---

## Phase 5: Polish & Cross-Cutting Concerns

- [X] T009 Run `./gradlew spotlessApply lintDebug testDebugUnitTest koverVerifyDebug assembleDebug`
  and fix what it reports
- [ ] T010 Check by hand on an emulator following `specs/022-vault-switcher-full-width/quickstart.md`
  (portrait, landscape, largest font, dark theme, TalkBack, Accessibility Scanner) on the home,
  people and knowledge screens
- [ ] T011 Run the `accessibility-reviewer` agent on `VaultChrome.kt` and fix its findings
- [X] T012 [P] Add the entry to `docs/FEATURES.md` with the `feature-documentator` skill

---

## Dependencies & Execution Order

- Phase 2 (T001 then T002) blocks US1. T003 to T005 are sequential (same file).
- US2 (T006 to T008) builds on US1's `VaultMenu`. T008 can run alongside T006 and T007 in
  principle but edits the same file, so do it last.
- Polish after both stories. T012 is independent of the others.

## Implementation Strategy

- **MVP**: Phase 2 and US1 (T001 to T005): a full-width menu with the same behaviour.
- Then US2 for large fonts, long names and scrolling, then Polish and the pull request.
