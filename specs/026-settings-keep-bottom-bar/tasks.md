# Tasks: Keep the bottom menu in the settings screens

**Input**: Design documents from `specs/026-settings-keep-bottom-bar/`

**Prerequisites**: plan.md, spec.md, research.md, data-model.md, quickstart.md

**Tests**: One JVM unit test, for the only logic (`vaultIdOf`, T001 to T003). No UI tests
(Principle IV): previews and a check by hand.

**Organization**: US1 (the bar on every settings screen and what its taps do) and US2 (accessibility
and large text of that bar) touch the same files, so US2 is a verification phase run in the same
change as US1.

## Format: `[ID] [P?] [Story] Description`

## Phase 1: Setup

No setup: no new dependency, string or configuration.

## Phase 2: Foundational (blocks US1)

- [X] T001 Create `app/src/main/java/com/monicahq/android/SettingsVault.kt` with
  `internal fun vaultIdOf(route: Any): String?` returning `VaultDestination.id` or the `vaultId` of the
  People, Search, Contact, ContactEdit, ContactSectionEdit, ContactTimeline, Knowledge, Note and the four
  settings routes; null for anything else (`data-model.md`: `vaultIdOf(route)`).
- [X] T002 In `app/src/main/java/com/monicahq/android/SignedInApp.kt`, turn `ProfileDestination`,
  `PreferencesDestination`, `LogsDestination` and `EmailsSentDestination` from `data object` into
  `data class (val vaultId: String? = null)` (`data-model.md`: Settings route). Keep the `hasRoute`
  checks working.
- [X] T003 [P] Create `app/src/test/java/com/monicahq/android/SettingsVaultTest.kt` (fakes-free, plain
  assertions, follow `.claude/skills/tests`): every route type above returns its vault, the settings
  routes return theirs or null, `VaultsDestination` and `NewVaultDestination` return null.
- [X] T004 [P] In `app/src/main/java/com/monicahq/android/vault/VaultChrome.kt`, make
  `VaultNavigationBar(current: VaultTab?, ...)` so null selects no place; add a preview with no place
  selected (light, dark) next to the existing ones.

**Checkpoint**: `./gradlew testDebugUnitTest` passes; vault screens look the same.

---

## Phase 3: User Story 1 - Move on from a settings screen in one tap (Priority: P1) 🎯 MVP

**Goal**: Profile, Preferences, Logs and Emails sent show the vault's bottom menu, with no tab
selected, whose taps open the place of the vault the person came from.

**Independent Test**: `quickstart.md` steps 1 to 4.

- [X] T005 [P] [US1] In `app/src/main/java/com/monicahq/android/account/PreferencesScreen.kt`, add a
  `bottomBar: @Composable () -> Unit = {}` parameter to `PreferencesRoute` and the stateless screen and
  pass it to the `Scaffold`; add `vaultId`-free preview with a bar.
- [X] T006 [P] [US1] Same for `app/src/main/java/com/monicahq/android/account/ProfileScreen.kt`.
- [X] T007 [P] [US1] Same for `app/src/main/java/com/monicahq/android/account/LogsScreen.kt`
  (`LogsRoute`, the screen and `LogsScaffold`) and `account/EmailsSentScreen.kt` (`EmailsSentRoute`,
  which uses `LogsScaffold`).
- [X] T008 [US1] In `SignedInApp.kt`, add a private `SettingsBottomBar(vaultId, navController)` composable:
  empty when `vaultId` is null, else `VaultNavigationBar(null, ...)` whose taps call
  `navController.showVault(vaultId)` (Dashboard) and `showPlace(vaultId, PeopleDestination(vaultId))` /
  `KnowledgeDestination(vaultId)`, each wrapped in the entry's `ifOnTop` (research R2).
- [X] T009 [US1] In `SignedInApp.kt`, add `private fun NavBackStackEntry.vaultId(): String?` (a `when` of
  `hasRoute`/`toRoute` over the route types of T001, passed to `vaultIdOf`); in the settings menu
  `onEntry`, navigate to `ProfileDestination(vault)`, `PreferencesDestination(vault)`,
  `LogsDestination(vault)` with `vault = navController.currentBackStackEntry?.vaultId()` (research R1).
- [X] T010 [US1] In the nav host of `SignedInApp.kt`, read each settings route's `vaultId` with `toRoute`,
  pass `bottomBar = { SettingsBottomBar(vaultId, navController) }` to the four Routes, and open
  `EmailsSentDestination(vaultId)` from Logs.

**Checkpoint**: each settings screen shows the bar inside a vault, and none from the vault list.

---

## Phase 4: User Story 2 - Accessible, with large text (Priority: P1)

**Goal**: The bar on settings screens is announced and sized as in a vault and hides no content.

**Independent Test**: `quickstart.md` steps 5 to 7.

- [ ] T011 [US2] Check on an emulator, at the largest font and display size, in French and English, that
  the last element of Profile, Preferences and Logs scrolls fully above the bar; fix any content
  padding in the three screens if not (FR-006).
- [ ] T012 [US2] Run the `accessibility-reviewer` agent on the changed files, Accessibility Scanner and
  TalkBack on Preferences (five places named, Add and Things unavailable, none selected); fix findings.

---

## Phase 5: Polish

- [X] T013 [P] Add the entry to `docs/FEATURES.md` with the `feature-documentator` skill.
- [X] T014 Run the `definition-of-done` skill: `./gradlew spotlessApply lintDebug testDebugUnitTest
  koverVerifyDebug assembleDebug`.

## Dependencies

T001, T002 → T003, T008, T009, T010. T004 → T008. T005 to T007 → T010. US1 → US2 → Polish.

## Parallel example

After T001 and T002: T003, T004, T005, T006, T007 touch different files and can run together.

## Implementation strategy

Do Phase 2 and US1 together as one change (the MVP: bar on every settings screen), then verify US2
by hand and with the reviewer before the pull request.
