# Tasks: Remove Notifications, Export and import, and Billing from the settings menu

**Input**: Design documents from `specs/027-remove-settings-entries/`

**Prerequisites**: plan.md, spec.md, research.md, data-model.md, quickstart.md

**Tests**: `SettingsMenuTest` (JVM) is updated first to the new menu. No UI tests (Principle IV).

**Organization**: US1 (the menu lists only what works) and US2 (accessibility of the shortened
menu) touch the same files, so US2 is a verification phase run in the same change as US1.

## Format: `[ID] [P?] [Story] Description`

## Phase 1: Setup

No setup: no new dependency, string or configuration.

## Phase 2: Foundational

None: nothing blocks US1.

## Phase 3: User Story 1 - A settings menu that only lists what works (P1)

**Goal**: Notifications, Export and import, Billing and the Account group are gone.

**Independent Test**: `./gradlew testDebugUnitTest --tests '*SettingsMenuTest'`, then open the menu.

- [X] T001 [US1] Update `app/src/test/java/com/monicahq/android/account/SettingsMenuTest.kt`: three
  groups (You, ContactsAndTypes, Possessions); You = Profile, SecurityAndAccess, Preferences, Logs;
  14 entries in total; no `Account` group; built entries unchanged (`data-model.md`). Run it: it fails.
- [X] T002 [US1] In `app/src/main/java/com/monicahq/android/account/SettingsMenu.kt` remove the
  entries `Notifications`, `ExportAndImport`, `Billing` and the group `Account`. Run the test: it passes.
- [X] T003 [P] [US1] Remove `settings_notifications`, `settings_export_import`, `settings_billing`
  and `settings_group_account` from `app/src/main/res/values/strings.xml` and
  `app/src/main/res/values-fr/strings.xml` (research R2).
- [X] T004 [P] [US1] Delete `app/src/main/res/drawable/ic_coin.xml` (only Billing used it).

## Phase 4: User Story 2 - Still correct for screen readers and large text (P1)

**Goal**: The shortened menu is as accessible as before.

- [X] T005 [US2] Check the `SettingsMenuDrawer.kt` preview and run the steps of `quickstart.md`
  (English, French, TalkBack, largest text). Run the `accessibility-reviewer` agent.

## Phase 5: Polish

- [X] T006 Add the entry to `docs/FEATURES.md` (`feature-documentator` skill).
- [X] T007 Run `./gradlew spotlessApply lintDebug testDebugUnitTest koverVerifyDebug assembleDebug`
  and fix what it reports.

## Dependencies

T001 → T002 → T003/T004 (parallel) → T005 → T006 → T007.

## Implementation strategy

One small change, one pull request: US1 delivers the feature, US2 and Polish verify it.
