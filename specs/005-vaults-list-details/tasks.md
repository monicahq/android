---

description: "Task list for Vault Card Details"
---

# Tasks: Vault Card Details

**Input**: Design documents from `specs/005-vaults-list-details/`

**Prerequisites**: plan.md, spec.md, research.md, data-model.md, contracts/vault-card.md, quickstart.md

**Tests**: Required by the constitution (principles III and IV): every ViewModel, repository and non-UI
class has JVM tests with fakes, every screen state has Compose UI tests with accessibility checks.
Within each story, tests are written first and must fail before the code they cover.

**Organization**: Tasks are grouped by user story to enable independent implementation and testing of each story.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies)
- **[Story]**: Which user story this task belongs to (US1, US2, US3)
- Paths are relative to the repository root; `main/` stands for `app/src/main/java/com/monicahq/android/`,
  `test/` for `app/src/test/java/com/monicahq/android/`, `androidTest/` for
  `app/src/androidTest/java/com/monicahq/android/`

---

## Phase 1: Setup (Shared Infrastructure)

**Purpose**: Strings and the shared relative time formatter

- [X] T001 [P] Add the six keys of research.md R9 (`vault_opened`, `vault_not_opened`, `vault_nobody_yet`, plurals `vault_more_faces`, `vault_dates_this_month`, plurals `vault_dates_this_month_spoken`) in English to `app/src/main/res/values/strings.xml` and in French to `app/src/main/res/values-fr/strings.xml`, with a comment on each spoken-only key
- [X] T002 [P] Move the private `relativeTime(since, now)` from `main/ui/StaleNotice.kt` to an internal composable in a new `main/ui/RelativeTime.kt` (research.md R8), clamping a future `since` to now; `StaleNotice` calls it; `androidTest/ui/StaleNoticeTest.kt` still passes unchanged

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: The vault model carries the new values for every story

**⚠️ CRITICAL**: No user story work can begin until this phase is complete

- [X] T003 Add `Face(id, name, avatarUrl)` and the fields `lastVisitedAt`, `faces`, `upcomingReminderCount` (all defaulting to null) to `main/vault/Vault.kt`, per data-model.md `Vault.lastVisitedAt`, `Vault.faces`, `Vault.upcomingReminderCount`, `Face.id`, `Face.name`, `Face.avatarUrl`, with KDoc saying that `faces == null` means an older instance
- [X] T004 Write failing tests in `test/vault/VaultRepositoryTest.kt`: an answer with `last_visited_at` (seconds → `Vault.lastVisitedAt` in milliseconds), `faces` (order kept, `avatar_url` null or set → `Face.avatarUrl`) and `upcoming_reminder_count` is parsed; an answer without these three attributes (older instance) gives `faces`, `lastVisitedAt`, `upcomingReminderCount` all null; `last_visited_at: null` with `faces: []` gives `lastVisitedAt` null and `faces` empty; the same holds for `vault(id)`
- [X] T005 Parse the three attributes in `main/vault/VaultRepository.kt` (`VaultAttributes`, a private `FaceObject`, `toVault()`), per research.md R2, until T004 passes
- [X] T006 [P] Keep the three new fields in `test/offline/FakeOfflineCopy.kt`, dropping `Face.avatarUrl` on write as the real copy will (data-model.md `Face.avatarUrl`), so ViewModel tests see what the real copy returns

**Checkpoint**: the app reads the new values; nothing is shown yet

---

## Phase 3: User Story 1 - See which vaults I use and what is coming up (Priority: P1) 🎯 MVP

**Goal**: web order, opened line, "Dates this month" footer, extended spoken label

**Independent Test**: with three vaults (opened minutes ago, yesterday, never; dates this month on
one), the list shows the web order, each opened line and date count as on the web vaults page, and
TalkBack reads each card as one control (quickstart.md, manual checks 1, 2, 4, 5)

### Tests for User Story 1 ⚠️

- [X] T007 [P] [US1] Failing test in `test/vault/VaultRepositoryTest.kt`: every page request carries `sort=recent` with `page` and `per_page=100`, and the list and the copy keep the instance's order (research.md R1)
- [X] T008 [P] [US1] Failing UI tests in `androidTest/vault/VaultsScreenTest.kt`, with a fixed `now`: "Opened 2 hours ago" for `Vault.lastVisitedAt` two hours before now; "Not opened yet" for `lastVisitedAt` null with `faces` set; "Opened now" for a visit in the future; footer "2" and "Dates this month"; footer "0"; no footer when `Vault.upcomingReminderCount` is null; an older-instance vault (`Vault.faces` null) shows today's card (contacts line, no opened line, no footer); the card's spoken label is "name, opened line, Default vault, N contacts, N dates this month" with absent parts left out (contracts/vault-card.md); the same in French; accessibility checks on in every test, in light and dark, and at the largest font size

### Implementation for User Story 1

- [X] T009 [US1] Request `sort=recent` on every page in `main/vault/VaultRepository.kt` until T007 passes
- [X] T010 [US1] In `main/vault/VaultsScreen.kt`: `VaultsScreen` takes `now: () -> Long` (default system clock) and passes it down; when `Vault.faces` is not null, `VaultCard` shows the opened line under the name instead of the contacts line, and a footer separated by a line with `Vault.upcomingReminderCount` and "Dates this month" (left out when null); the card's spoken label follows contracts/vault-card.md; previews updated with the new fields
- [X] T011 [US1] Make T008 pass; check contrast of the footer and opened line in light and dark with the `accessibility` skill

**Checkpoint**: User Story 1 works on its own (faces still absent from the card)

---

## Phase 4: User Story 2 - Recognise a vault by the people in it (Priority: P1)

**Goal**: up to four faces (photo or initials), "and N more", "Nobody in it yet"; photos fetched with
the session and held in memory only

**Independent Test**: a vault of six contacts, two with a photo, shows four faces (two photos, two
initials) and "and 2 more"; an empty vault says "Nobody in it yet" (quickstart.md, manual check 3)

### Tests for User Story 2 ⚠️

- [X] T012 [P] [US2] Failing tests in `test/network/ApiClientTest.kt` for `getImage(url)`: 200 returns the exact bytes with `Accept: image/*` and the bearer token; an address on another origin returns `NotFound` without any request and without the token; 404 → `NotFound`; 401 renews once then retries, as for `get`; a discarded session → `Discarded`; existing `get`/`post` tests still pass
- [X] T013 [P] [US2] Failing tests in a new `test/contact/AvatarRepositoryTest.kt`, with a fake clock and a fake fetcher: a second request within one hour is served from memory; after one hour it is fetched again; an owner change empties the memory; `NotFound` and failures are not kept; past 200 entries the oldest goes; data-model.md `Avatar.bytes` equality is by content
- [X] T014 [P] [US2] Failing tests in `test/vault/VaultsViewModelTest.kt`: after a list is shown, the photo of every face with a `Face.avatarUrl` is requested once and lands in `VaultsUiState.avatars` (data-model.md `VaultsUiState.avatars`); faces without an address are not requested; a failed photo leaves the map without it; a reload does not request again a photo already in the map; clearing the ViewModel cancels the loads

### Implementation for User Story 2

- [X] T015 [US2] Keep the body as bytes in `HttpAnswer` (`main/network/HttpClients.kt`); `get` and `post` in `main/network/ApiClient.kt` decode it to text as before; add `getImage(url: String): ApiResult<ByteArray>` per research.md R3, until T012 passes
- [X] T016 [US2] Create `main/contact/AvatarRepository.kt` (`Avatar` with content equality, and the memory cache of data-model.md: one hour, 200 entries, per owner), taking `SessionManager` and a clock, fetching with `apiClient()?.getImage(url)` at each call, until T013 passes
- [X] T017 [US2] Build `AvatarRepository` in `main/MonicaApplication.kt` and pass it to `VaultsViewModel.Factory`; update `test/TestGraph.kt` if it builds the graph
- [X] T018 [US2] Add `avatars: Map<String, Avatar>` to `VaultsUiState` and load the missing photos after each list shown, in `main/vault/VaultsViewModel.kt` (research.md R5), until T014 passes
- [X] T019 [US2] Failing UI tests in `androidTest/vault/VaultsScreenTest.kt`: six contacts → four faces in the given order and "and 2 more"; three contacts → three faces, no "and N more"; `faces` empty → "Nobody in it yet"; a face with a photo in `avatars` (a small valid WebP or PNG built in the test) draws the image; a face whose bytes do not decode, or with no entry, shows its initials; a name without letters shows the person shape; faces are not separate TalkBack nodes; French "et 2 de plus" and "Personne dedans pour l’instant"; accessibility checks in light and dark and at the largest font size (faces wrap, nothing cut off)
- [X] T020 [US2] In `main/vault/VaultsScreen.kt`: `VaultsScreen` takes `avatars`; the faces row of 30 dp circles (photo decoded in `remember(avatar)`, else `personInitials`, else a person shape), "and N more" from `contactCount - 4`, "Nobody in it yet", all hidden from TalkBack individually (research.md R6); until T019 passes

**Checkpoint**: User Stories 1 and 2 work together online

---

## Phase 5: User Story 3 - The same card offline (Priority: P2)

**Goal**: the copy keeps the order, opened time, faces (without address) and date count; offline,
faces show initials

**Independent Test**: load online, go offline, relaunch: same order, opened lines still relative to
now, initials instead of photos, the "Not up to date" notice (quickstart.md, manual check 7)

### Tests for User Story 3 ⚠️

- [X] T021 [P] [US3] Failing tests in `androidTest/offline/OfflineDatabaseTest.kt`: a version 1 database with a vault migrates to version 2 with `MigrationTestHelper` and reads back with the three new columns null; a vault with `Vault.lastVisitedAt`, `Vault.faces` and `Vault.upcomingReminderCount` written through `RoomOfflineCopy` reads back equal except `Face.avatarUrl`, which is null; `faces` null stays null; `faces` empty stays empty; erasure still empties the table
- [X] T022 [P] [US3] Failing test in `test/vault/VaultsViewModelTest.kt`: a list shown from the copy (offline answer) requests no photo, and the state keeps `staleSince`
- [X] T023 [P] [US3] Failing UI test in `androidTest/vault/VaultsScreenTest.kt`: a stale list whose faces have no address shows initials, the opened line computed against the given `now`, the footer and the stale notice

### Implementation for User Story 3

- [X] T024 [US3] In `main/offline/OfflineDatabase.kt`: add `last_visited_at`, `upcoming_reminder_count` and `faces` (TEXT) to `VaultEntity` per data-model.md (vaults table, version 1 → 2), bump to version 2 with `autoMigrations = [AutoMigration(from = 1, to = 2)]`; build to export `app/schemas/com.monicahq.android.offline.OfflineDatabase/2.json`
- [X] T025 [US3] In `main/offline/RoomOfflineCopy.kt`: map the new fields in `toEntity`/`toVault`, faces as JSON `[{"id","name"}]` without `Face.avatarUrl` (research.md R7), an unreadable `faces` value read as null; until T021 passes
- [X] T026 [US3] Make T022 and T023 pass (no code expected beyond T018 and T020 if they already skip faces without an address)

**Checkpoint**: all three stories work, online and offline

---

## Phase 6: Polish & Cross-Cutting Concerns

- [X] T027 [P] Update `docs/architecture.md`: the `ApiClient` row gains `getImage`; a line under "Offline copy" saying photos live in memory only, never on disk or in the copy
- [X] T028 [P] Add the feature to `docs/FEATURES.md` with the `feature-documentator` skill
- [X] T029 Run the `accessibility-reviewer` agent on the change and fix what it reports in `main/vault/VaultsScreen.kt`
- [ ] T030 Follow the `definition-of-done` skill: `./gradlew spotlessApply lintDebug testDebugUnitTest koverVerifyDebug assembleDebug`, then `./gradlew connectedDebugAndroidTest` on an emulator; walk through quickstart.md against an instance with Monica PR #8062

---

## Dependencies & Execution Order

### Phase Dependencies

- **Setup (Phase 1)**: none; T001 and T002 in parallel
- **Foundational (Phase 2)**: after Setup; T003 → T004 → T005; T006 after T003
- **US1 (Phase 3)**: after Foundational
- **US2 (Phase 4)**: after Foundational; independent of US1 except that both edit `VaultsScreen.kt` and `VaultsScreenTest.kt` (do T010/T020 one after the other)
- **US3 (Phase 5)**: after Foundational; T022, T023 and T026 assume US2's `avatars` (T018, T020)
- **Polish (Phase 6)**: after the stories delivered

### Within Each User Story

- Tests first, failing, then the code that makes them pass
- Repository and network before ViewModel, ViewModel before screen

### Parallel Opportunities

- T001 ∥ T002
- T006 ∥ T004/T005
- US1: T007 ∥ T008
- US2: T012 ∥ T013 ∥ T014; T015 ∥ T016 (different files)
- US3: T021 ∥ T022 ∥ T023
- Polish: T027 ∥ T028

---

## Parallel Example: User Story 2

```text
Task: "Failing tests for getImage in test/network/ApiClientTest.kt"            (T012)
Task: "Failing tests for the memory cache in test/contact/AvatarRepositoryTest.kt" (T013)
Task: "Failing tests for avatars in test/vault/VaultsViewModelTest.kt"          (T014)
```

---

## Implementation Strategy

### MVP First (User Story 1)

1. Phases 1 and 2
2. Phase 3: order, opened line, dates
3. Stop and validate with quickstart.md checks 1, 2, 4, 5

### Incremental Delivery

1. Setup + Foundational → values read, nothing shown
2. US1 → order and counts on the card
3. US2 → faces and photos
4. US3 → the same card offline (needed before merging: principle VIII)
5. Polish → docs, accessibility review, definition of done

All three stories ship in one pull request: the offline copy must read the new card before it
reaches `main`.
