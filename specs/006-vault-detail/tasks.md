---

description: "Task list for the vault dashboard"
---

# Tasks: Vault Dashboard

**Input**: Design documents from `specs/006-vault-detail/`

**Prerequisites**: plan.md, spec.md, research.md, data-model.md, contracts/vault-dashboard.md, quickstart.md

**Tests**: Required by the constitution (principles III, IV and VIII): JVM unit tests with fakes for
every repository, view model and pure function, covering every screen state and journey. There are no
UI tests. Device tests are only for the copy (SQLCipher, Room migration). Write each test before its
code and see it fail.

**Organization**: Tasks are grouped by user story, so each story can be built and checked on its own.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies on incomplete tasks)
- **[Story]**: The user story the task belongs to (US1 to US5)
- Paths are relative to the repository root. `app/…/android/` stands for
  `app/src/main/java/com/monicahq/android/`, and `test/…/android/` for
  `app/src/test/java/com/monicahq/android/`.

---

## Phase 1: Setup

**Purpose**: The one API change Recently viewed needs (research R1), made in the Monica repository
first.

- [ ] T001 In `../monica`, on a dated branch: add `LastViewed = 'last-viewed'` to `app/Enums/ContactSortEnum.php` (column `last_consulted_at`, chronological, can be unknown so never-viewed contacts come last), document it in `resources/docs/api/06-contacts.php` next to `last-spoke`, and test it like `last-spoke` (order, nulls last, descending default); open the Monica pull request (contracts/vault-dashboard.md §0) — code, docs and tests done on branch `2026-12-02-contacts-sort-last-viewed` (commit 6bcd1b2b8); push and pull request awaiting approval

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: The domain types and the repository's online reading, which every story uses.

**⚠️ CRITICAL**: No user story work can begin until this phase is complete

- [X] T002 Create `app/…/android/vault/VaultDashboardSection.kt` with `SectionKind` (on-screen order) and the `@Serializable` sealed `SectionContent` with `TimelineSection`, `AttentionSection`, `FavouritesSection` and `RecentSection`, plus `TimelineEntry`, `DatePrecision`, `AttentionDate`, `AttentionCategory`, `Subject`, `SubjectType` and `PersonRow`, as defined in data-model.md (Domain: `SectionContent.total`, `SectionContent.rows`, `TimelineEntry.precision`, `AttentionDate.id`, `AttentionDate.subject`, `AttentionDate.category`, `Subject.type`, `PersonRow.avatarUrl`, `PersonRow.viewedAt`)
- [X] T003 [P] Write `test/…/android/vault/VaultDashboardRepositoryTest.kt` against the fake instance used by `VaultRepositoryTest`: each of the four requests has the exact path and query of contracts/vault-dashboard.md §2–§5; parsing of each answer; unknown `date_precision`, `category` and `subject.type` values fall back as data-model.md says; a row missing a required field is dropped; the total is raised to the number of rows; Recent keeps only rows with `last_consulted_at`, at most 5, the first 3 as rows (data-model.md `RecentSection.total`); `avatarUrl` is built only when `avatar` is not null (data-model.md `PersonRow.avatarUrl`); 422 on Recent, 404, 401, network error and unparseable body map to the results table of the contract
- [X] T004 Create `app/…/android/vault/VaultDashboardRepository.kt` (research R3): `timeline`, `attention`, `favourites` and `recent` for a vault id, each returning `ApiResult<SectionContent>`, with its private JSON classes; the client is taken from `SessionManager` on each call, as in `VaultRepository`; a distinct result (`ApiResult.Invalid`, as the 422 arrives) lets the view model mark Recent unavailable; make T003 pass
- [X] T005 Build `VaultDashboardRepository` in `app/…/android/MonicaApplication.kt` next to `vaultRepository`

**Checkpoint**: the four sections can be read from the instance; the user stories can start.

---

## Phase 3: User Story 1 - See what is going on in a vault (Priority: P1) 🎯 MVP

**Goal**: Tapping a vault opens its dashboard with the four sections, their counts and up to three rows,
in the design's look.

**Independent Test**: For a vault with life events, reminders due this week, favourites and contacts
viewed on the web, the four counts and first rows match the web dashboard (quickstart step 1); an empty
vault shows each empty text and 0 (step 2).

### Tests for User Story 1

- [X] T006 [P] [US1] Write `test/…/android/vault/VaultDashboardTest.kt` for the pure functions of research R6: `sectionCard` (title, count, at most three rows, the empty text when there are no rows, "see all" only when the total exceeds the rows shown, the label per section), `timelineAgo` for every unit boundary and every `DatePrecision` (month never in days or weeks, year only in years, unknown gives nothing, future gives today), `attentionWhen` (Overdue, Today, in N days from the instance's category), `viewedWhen` (Today, Yesterday, a date without the year in the current year and with it otherwise, at midnight boundaries and in another time zone), `participantsLine`
- [X] T007 [P] [US1] Rewrite `test/…/android/vault/VaultViewModelTest.kt` for the online journey: the vault and the four sections load in parallel into `VaultUiState` (data-model.md UI state: `VaultUiState.vault`, `VaultUiState.sections`); each section goes Loading → Loaded; one failing section leaves the other three loaded and becomes `Failed` (FR-023); Try again on that section reloads only it; Recent becomes `Unavailable` on a 422; a 404 on the vault gives `NotFound`; a session that ends shows nothing new; photos of the person rows are fetched once through a fake `AvatarRepository` and land in `avatars`

### Implementation for User Story 1

- [X] T008 [P] [US1] Create `app/…/android/vault/VaultDashboard.kt` with `sectionCard`, `timelineAgo`, `attentionWhen`, `viewedWhen` and `participantsLine` (research R6): they return values and resource ids, never formatted text; make T006 pass
- [X] T009 [US1] Rewrite `app/…/android/vault/VaultViewModel.kt`: `VaultUiState` with `vault`, `sections` and `avatars` (data-model.md UI state), `SectionState` (`Loading`, `Loaded`, `Failed`, `Unavailable`), loading the vault through `VaultRepository.vault` and each section through `VaultDashboardRepository` in its own coroutine, `tryAgain()` and `tryAgainSection(kind)`, and the photo fetch loop of `VaultsViewModel` (research R7); the factory takes both repositories and `AvatarRepository`; make T007 pass
- [X] T010 [P] [US1] Add the icons of research R11 as vector drawables in `app/src/main/res/drawable/` (`ic_search`, `ic_chevron_down`, `ic_chevron_right`, `ic_timeline`, `ic_reminder`, `ic_star`, `ic_clock`, `ic_life_event`, `ic_people`, `ic_things`, `ic_knowledge`, `ic_dashboard`, `ic_group`), rounded Material Symbols like the existing `ic_*`
- [X] T011 [P] [US1] Add every string of research R13 for the sections (titles, empty texts, "see all" labels, "With %s", "Overdue", "Today", "Yesterday", the "in %d days" plural, the count and heading descriptions) to `app/src/main/res/values/strings.xml` and `app/src/main/res/values-fr/strings.xml`, copying the French from `../monica/lang/fr_FR.json` where it exists
- [X] T012 [US1] Rewrite the content of `app/…/android/vault/VaultScreen.kt`: a scrolling column of section cards in the design's look (round tinted icon per research R12, title, count, chevron, up to three rows, a divider), timeline rows with the life event icon, "With …" and the relative time; attention rows with the subject's initials or the group/entity icon, the reminder name, the subject name and when, "Overdue" in words; person rows with the face (photo from `avatars`, else `personInitials`, else the person shape) and, for Recent, when; an error with Try again inside a failed card; the Recent card left out when `Unavailable`; the existing "vault not found" and full-screen error states kept; ICU and `DateTimeFormatter` in the screen's locale for every time and date
- [X] T013 [US1] Make the screen accessible in `app/…/android/vault/VaultScreen.kt` (FR-024, FR-026): each card title a heading read with its count, each row merged into one item with no click action, faces and decorative icons hidden, 48 dp targets, text that wraps at the largest font size
- [X] T014 [US1] Add previews in light and dark to `app/…/android/vault/VaultScreen.kt` for: every section loaded, every section empty, one section failed, Recent unavailable, loading, not found, French

**Checkpoint**: the dashboard shows the four sections online; US1 can be demonstrated alone.

---

## Phase 4: User Story 2 - Fold the sections I do not need (Priority: P2)

**Goal**: Each card header folds and unfolds its card, without animation when animations are removed.

**Independent Test**: Fold Timeline and Favourite people, rotate: they stay folded (quickstart step 3).

- [X] T015 [P] [US2] Add to `test/…/android/vault/VaultViewModelTest.kt`: cards start unfolded; `toggle(kind)` folds then unfolds one card and leaves the others (data-model.md `VaultUiState.folded`); folding survives a reload of the sections
- [X] T016 [US2] Add `folded` and `toggle(kind)` to `app/…/android/vault/VaultViewModel.kt` (research R10); make T015 pass
- [X] T017 [US2] Make each card header in `app/…/android/vault/VaultScreen.kt` a button that calls `toggle`, with `AnimatedVisibility` for the rows and an animated chevron rotation that both follow the system animator scale (FR-013), and the expanded or collapsed state with its expand and collapse actions for TalkBack (FR-024); add a preview with folded cards

**Checkpoint**: US1 and US2 work together.

---

## Phase 5: User Story 3 - Switch to another vault (Priority: P2)

**Goal**: The top bar's vault name opens "Your vaults"; choosing one opens its dashboard; "All my vaults"
returns to the list; the initials open the account sheet.

**Independent Test**: From Personal, choose Family, then Back to the list; open a vault and choose "All
my vaults" (quickstart step 4).

- [X] T018 [P] [US3] Add to `test/…/android/vault/VaultViewModelTest.kt`: `openSwitcher()` fills `vaults` from `VaultRepository.cachedVaults()` and asks `vaults()` only when there is no copy (research R8); `closeSwitcher()` closes it; the current vault is identified by id (data-model.md `VaultUiState.switcherOpen`, `VaultUiState.vaults`)
- [X] T019 [US3] Add `switcherOpen`, `vaults`, `openSwitcher()` and `closeSwitcher()` to `app/…/android/vault/VaultViewModel.kt`; make T018 pass
- [X] T020 [P] [US3] Add the switcher strings ("Your vaults", "All my vaults", "Switch vault", the contacts plural if not already there, "Default") to `app/src/main/res/values/strings.xml` and `app/src/main/res/values-fr/strings.xml`
- [X] T021 [US3] Add the top bar to `app/…/android/vault/VaultScreen.kt`: the account initials button (`onAccountClick`), the vault button (coloured square from `VaultSquare`, name, chevron) opening a dropdown menu titled "Your vaults" that lists each vault (square, name, "N contacts · Default", tick on the current one) and ends with "All my vaults"; read by TalkBack as a menu with the selected state (FR-025); calls `onOpenVault(id)`, `onAllVaults()` or `closeSwitcher()`; add a preview with the menu open
- [X] T022 [US3] Wire it in `app/…/android/SignedInApp.kt` (research R8): `VaultRoute` receives `accountInitials`, `onAccountClick`, `onOpenVault` (navigate to `VaultDestination(id)` popping up to `VaultsDestination`) and `onAllVaults` (pop back to `VaultsDestination`), each behind `ifOnTop`

**Checkpoint**: people move between vaults from the dashboard.

---

## Phase 6: User Story 4 - The same dashboard offline (Priority: P2)

**Goal**: Each section is kept in the encrypted copy and shown at once, then replaced; offline it shows
with the "not up to date" notice; a pull down reloads.

**Independent Test**: Load a vault online, relaunch offline: the four sections show with the notice;
a vault never opened shows the connection error (quickstart step 5).

### Tests for User Story 4

- [X] T023 [P] [US4] Extend `test/…/android/offline/FakeOfflineCopy.kt` with an in-memory `SectionCopy` that follows the same rules as the Room one (owner check, stored without photo addresses, removal with its vault, orphans deleted by `replaceAll`)
- [X] T024 [P] [US4] Add to `test/…/android/vault/VaultDashboardRepositoryTest.kt`: a successful section is written to the copy with every `avatarUrl` null (data-model.md `PersonRow.avatarUrl`); `cachedSection` reads it back with its time; a failure leaves the copy as it was; an answer arriving after the owner changed is not written
- [X] T025 [P] [US4] Add to `test/…/android/vault/VaultViewModelTest.kt`: the copy shows at once as `Loaded(fromCopy = true)` before the answer; the answer replaces it and clears `staleSince`; a failure with a copy keeps it and sets `staleSince` to the oldest copy shown (data-model.md `VaultUiState.staleSince`); a failure without one gives `Failed`; `refresh()` reloads every section, keeps the content and sets `refreshing`, then `refreshError` once on failure; offline person rows have no photo
- [X] T026 [P] [US4] Add to `test/…/android/auth/SessionOfflineCopyTest.kt`: the sections are erased with the copy at sign-out, instance switch, session ended and renewal refused
- [X] T027 [P] [US4] Add to `app/src/androidTest/java/com/monicahq/android/offline/OfflineDatabaseTest.kt`: migration 2 → 3 keeps the vaults and creates `vault_sections`; a section round-trips through SQLCipher; removing a vault and a `replaceAll` without it delete its sections

### Implementation for User Story 4

- [X] T028 [US4] Add `SectionCopy` (`one(vaultId, kind)`, `replace(owner, vaultId, content, now)`) and `val sections: SectionCopy` to `app/…/android/offline/OfflineCopy.kt` (data-model.md, Offline copy)
- [X] T029 [US4] In `app/…/android/offline/OfflineDatabase.kt`: version 3, `AutoMigration(from = 2, to = 3)`, `VaultSectionEntity` with the columns of data-model.md (`vault_sections`: `local_id`, `server_id`, `sync_state`, `server_updated_at`, `synced_at`, `vault_id`, `kind`, `content`) and its DAO; build once to export `app/schemas/com.monicahq.android.offline.OfflineDatabase/3.json`
- [X] T030 [US4] Implement `sections` in `app/…/android/offline/RoomOfflineCopy.kt` (research R4): JSON with every `avatarUrl` cleared, `planOne` for replacement, content that cannot be read back treated as no copy; make `vaults.remove` delete the vault's sections and `vaults.replaceAll` delete the sections of vaults no longer listed; make T027 pass
- [X] T031 [US4] Write each successful section to the copy in `app/…/android/vault/VaultDashboardRepository.kt` (the `Owner` taken before the call) and add `cachedSection(vaultId, kind)`; make T024 pass
- [X] T032 [US4] In `app/…/android/vault/VaultViewModel.kt`: show each section's copy before its answer, keep it with `staleSince` on failure, add `staleSince`, `refresh()`, `refreshing`, `refreshError` and `refreshErrorShown()`; make T025 and T026 pass
- [X] T033 [US4] In `app/…/android/vault/VaultScreen.kt`: the existing `StaleNotice` under the top bar, pull to refresh with the Refresh accessibility action as on `VaultsScreen`, the refresh error said once; add a preview of the offline state

**Checkpoint**: the dashboard reads offline and meets constitution VIII.

---

## Phase 7: User Story 5 - The rest of the design, inactive for now (Priority: P3)

**Goal**: Search, "see all" and the bottom bar are shown as in the design and disabled.

**Independent Test**: Tap search, a "see all", a row and each tab: nothing happens, TalkBack says
"disabled"; Dashboard is the current tab (quickstart step 6).

- [X] T034 [P] [US5] Add the strings "Search", "Dashboard", "People", "Add contact", "Things", "Knowledge" and the "see all" labels not yet added to `app/src/main/res/values/strings.xml` and `app/src/main/res/values-fr/strings.xml` (research R13)
- [X] T035 [US5] In `app/…/android/vault/VaultScreen.kt` (research R9): a disabled search `IconButton` in the top bar; a disabled `TextButton` "see all" under each card whose `sectionCard` says so; a Material 3 `NavigationBar` with Dashboard selected and People, Add contact (primary pill as in the design), Things and Knowledge disabled; each keeps its label for TalkBack (FR-017, FR-018); update the previews

**Checkpoint**: the screen matches the design; every story works on its own.

---

## Phase 8: Polish & Cross-Cutting Concerns

- [X] T036 Run the `accessibility-reviewer` agent on the changed screen and fix its findings in `app/…/android/vault/VaultScreen.kt`
- [X] T037 [P] Update `docs/architecture.md`: `VaultDashboardRepository` and the `vault_sections` table of the offline copy; the minimum Monica version in `README.md` if it states one
- [X] T038 [P] Add the feature to `docs/FEATURES.md` with the `feature-documentator` skill
- [X] T039 Run `./gradlew spotlessApply lintDebug testDebugUnitTest koverVerifyDebug assembleDebug`, then `./gradlew connectedDebugAndroidTest` on a device, and fix what fails
- [ ] T040 Walk through `specs/006-vault-detail/quickstart.md` by hand on an emulator, including TalkBack, Accessibility Scanner, the largest font, dark mode and French, and note in the pull request how TalkBack was checked

---

## Dependencies & Execution Order

### Phase Dependencies

- **Setup (T001)**: independent of the app; must be merged in Monica before the app's pull request
  merges, not before work starts (a local instance with the branch is enough).
- **Foundational (T002–T005)**: blocks every story.
- **US1 (T006–T014)**: after Foundational. It is the MVP.
- **US2, US3, US4**: after US1 (they extend its view model and screen), independent of each other in
  logic, but they edit the same files, so run them one after another.
- **US5**: after US1; it touches only the screen and strings.
- **Polish**: after the stories that ship.

### Within Each Story

Tests first, then code. The view model goes before the screen, and strings and icons before the
screen.

### Parallel Opportunities

- T001 (Monica) runs alongside all app work.
- T003 runs alongside T002.
- US1: T006, T007, T010 and T011 together, then T008 alongside T009.
- US4: T023 to T027 together.
- Polish: T037 and T038 together.

## Parallel Example: User Story 1

```text
Task: "T006 VaultDashboardTest for the pure functions"
Task: "T007 VaultViewModelTest for the online journey"
Task: "T010 icons in res/drawable"
Task: "T011 section strings in English and French"
```

## Implementation Strategy

### MVP First (User Story 1 Only)

1. T001 started in Monica.
2. Phase 2, then Phase 3.
3. **Stop and validate**: quickstart steps 1–2 against a local instance.

### Incremental Delivery

US1, then US4 (offline is required by the constitution before shipping), then US3, US2 and US5. A
single pull request holds them all. Every story keeps the tests green, so the work can stop after any
of them.
