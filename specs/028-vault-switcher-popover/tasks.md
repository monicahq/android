# Tasks: Vault switcher menu opens under the vault name, almost full width

**Input**: Design documents from `specs/028-vault-switcher-popover/`

**Prerequisites**: plan.md, spec.md, research.md, data-model.md, quickstart.md

**Tests**: JVM tests first (`VaultMenuPositionTest`, new `VaultMenuWidthTest`). No UI tests (Principle IV).

**Organization**: US1 (the card) and US2 (accessibility) touch the same file, so US2 is a verification
phase run in the same change as US1.

## Format: `[ID] [P?] [Story] Description`

## Phase 1: Setup

No setup: no new dependency, string or configuration.

## Phase 2: Foundational

None: nothing blocks US1.

## Phase 3: User Story 1 - A vault menu that looks like a menu, not a bar (P1)

**Goal**: The menu is a rounded floating card under the top bar, almost full width, centred.

**Independent Test**: `./gradlew testDebugUnitTest --tests '*VaultMenu*'`, then open the menu.

- [X] T001 [US1] Create `app/src/test/java/com/monicahq/android/vault/VaultMenuWidthTest.kt`:
  `vaultMenuWidthDp(screenWidthDp)` returns screen − 32 on phones (e.g. 360 → 328, 411 → 379), caps at
  560 on wide windows (800 → 560, 1280 → 560), never negative. Run it: it does not compile or fails.
- [X] T002 [US1] Update `app/src/test/java/com/monicahq/android/vault/VaultMenuPositionTest.kt`: x is
  `(window width − content width) / 2` for any anchor and for LTR and RTL; y stays the anchor's top
  (research R1). Run it: it fails.
- [X] T003 [US1] In `app/src/main/java/com/monicahq/android/vault/VaultChrome.kt` add
  `vaultMenuWidthDp` (16dp margins, 560dp cap, research R1/R2) and centre the card in
  `VaultMenuPosition`. Run the tests: they pass.
- [X] T004 [US1] In `VaultChrome.kt`, `VaultMenu`: size the `Surface` with
  `Modifier.width(vaultMenuWidthDp(screenWidthDp).dp)` instead of `fillMaxWidth()`, use
  `RoundedCornerShape(16.dp)`, keep `shadowElevation`, remove the closing bottom `HorizontalDivider`,
  update the KDoc ("as wide as the window" → almost full width) (research R3).
- [X] T005 [P] [US1] In `VaultChrome.kt` add a preview of the open menu on a wide window
  (`widthDp = 840`) next to the existing portrait, dark and large-font previews.

## Phase 4: User Story 2 - Still correct for screen readers, large text and small screens (P1)

**Goal**: The card is as accessible as the full-width menu.

- [X] T006 [US2] Check the previews and run the steps of `quickstart.md` (English, French, RTL,
  TalkBack, largest font, landscape). Run the `accessibility-reviewer` agent.

## Phase 5: Polish

- [X] T007 Add the entry to `docs/FEATURES.md` (`feature-documentator` skill).
- [X] T008 Run `./gradlew spotlessApply lintDebug testDebugUnitTest koverVerifyDebug assembleDebug`
  and fix what it reports.

## Dependencies

T001, T002 (tests first) → T003 → T004 → T005 (parallel with T006) → T006 → T007 → T008.

## Implementation strategy

One small change, one pull request: US1 delivers the feature, US2 and Polish verify it.
