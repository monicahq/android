# Implementation Plan: Vault Dashboard

**Branch**: `2026-12-02-vault-detail` | **Date**: 2026-12-02 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `specs/006-vault-detail/spec.md`

## Summary

Replace the placeholder vault screen with the vault dashboard of the design ("Android · Vault
sections (v2)"). The screen shows the web's four sections: Timeline, Needs your attention, Favourite
people and Recently viewed. Each is a collapsible card with a count and up to three rows. The screen
also has a working vault switcher and the account initials, and the rest of the design's chrome (search,
"see all", bottom bar) is present but disabled.

Each section comes from one documented vault endpoint, loaded in parallel. It is kept per section in
a new `vault_sections` table of the encrypted offline copy (Room 3, auto-migration), as JSON without
photo addresses. Recently viewed needs a single Monica API change first: `sort=last-viewed` on the
contact list. On an instance without it, that card is left out.

## Technical Context

**Language/Version**: Kotlin 2.4 (built into AGP 9.5), JDK 21

**Primary Dependencies**: Jetpack Compose (BOM 2026.11.01), Material 3, Lifecycle ViewModel 2.11,
Navigation Compose 2.10, OkHttp 5, kotlinx.serialization 1.13, Room 2.8 + SQLCipher. **No new
dependency.**

**Storage**: offline copy (Room + SQLCipher), version 2 → 3 with the new table `vault_sections`. Photos
are held in memory only (existing `AvatarRepository`).

**Testing**: JUnit 4, kotlinx-coroutines-test and fakes on the JVM (`src/test`), MockWebServer through
the existing repository tests, and Room `MigrationTestHelper` on a device (`src/androidTest`, non-UI).
No UI tests (constitution IV).

**Target Platform**: Android, minSdk 28, targetSdk 37

**Project Type**: mobile app (single `app` module)

**Performance Goals**: content from the copy in under one second (SC-003); five requests per opening,
in parallel; photos arrive after the rows, which have a fixed size, so the layout does not move

**Constraints**: readable offline; no photo on disk; WCAG 2.2 AA; English and French; the server's
counts and orders are shown as answered (FR-011); within sixty requests per minute

**Scale/Scope**: one screen replaced, about 3 rows × 4 sections per vault, one table, one repository,
one Monica pull request

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| Principle | How this plan meets it | Status |
|---|---|---|
| Product context | Same four sections, words and data as the web dashboard; only documented endpoints; the missing ordering is added to the Monica API first (R1), with no workaround | ✅ |
| I. Simple | No library; one repository for the four endpoints of one screen (R3); sections kept as JSON rows, not four tables (R4); icons as vector drawables (R11); colours from the existing vault palette (R12); the photo fetch loop is repeated rather than abstracted (R7) | ✅ |
| II. Official practices | `VaultViewModel` exposes one `StateFlow<VaultUiState>` and takes events as functions; stateless `VaultScreen` and route; repository as the source of truth; injected dispatcher in the copy; strings in resources; no `!!` | ✅ |
| III. Unit tested | JVM tests for `VaultDashboardRepository` (each answer, 422, copy), `VaultViewModel` (every section state, fold, switcher, refresh, offline, not found), the wording functions of `VaultDashboard.kt`, and the copy's new rules in `FakeOfflineCopy`/`SessionOfflineCopyTest`; Kover ≥ 80 % | ✅ |
| IV. Thin UI, no UI tests | Every decision (what a card shows, counts, see all, wording) is in `VaultDashboard.kt` or the view model and tested there; previews in light and dark for each state; checked by hand (quickstart) | ✅ |
| V. Native only | Compose and Material 3 | ✅ |
| VI. Multilingual | Every new text in `values` and `values-fr`, from the web's `lang/fr_FR.json` where it exists (R13); plurals for counts and "in N days"; ICU and `DateTimeFormatter` for times and dates | ✅ |
| VII. Accessible | Headings with counts, expanded or collapsed state, merged rows, a menu with selected state, navigation bar with the current tab, platform disabled state for inactive controls (R9), 48 dp targets, no colour-only meaning ("Overdue" in words), no animation when animations are removed (R10); `accessibility-reviewer` and Accessibility Scanner before the pull request | ✅ |
| VIII. Readable offline | Each section kept in the encrypted copy with its own time; shown at once, then replaced; one notice with its date; photos never kept; erased with the copy; tests for the copy shown, the notice, the update and the erasure | ✅ |

No violation: Complexity Tracking left empty.

**Post-design re-check**: unchanged. The new class (`VaultDashboardRepository`) and the new table each
have one concrete need. The Monica change is the constitution's required path for missing data.

## Project Structure

### Documentation (this feature)

```text
specs/006-vault-detail/
├── spec.md
├── plan.md              # This file
├── research.md          # R1–R13
├── data-model.md
├── quickstart.md
├── contracts/
│   └── vault-dashboard.md
├── checklists/
│   └── requirements.md
└── tasks.md             # /speckit-tasks
```

### Source Code

```text
../monica (separate pull request, first)
├── app/Enums/ContactSortEnum.php                    # + LastViewed = 'last-viewed'
├── resources/docs/api/06-contacts.php               # documents it
└── tests/…                                          # sort test, like last-spoke

app/src/main/java/com/monicahq/android/
├── SignedInApp.kt                  # VaultRoute gets initials, account, switch and all-vaults callbacks
├── MonicaApplication.kt            # builds VaultDashboardRepository
├── vault/
│   ├── VaultDashboardSection.kt    # NEW: SectionKind, SectionContent and rows (data-model)
│   ├── VaultDashboardRepository.kt # NEW: the four endpoints, their JSON, the copy of sections
│   ├── VaultDashboard.kt           # NEW: pure functions: sectionCard, timelineAgo, attentionWhen, viewedWhen, participantsLine
│   ├── VaultViewModel.kt           # rewritten: VaultUiState with sections, folded, switcher, refresh, avatars
│   ├── VaultScreen.kt              # rewritten: top bar, switcher menu, cards, bottom bar, previews
│   └── VaultCard.kt                # face drawing shared with the rows if it is not already reusable
├── offline/
│   ├── OfflineCopy.kt              # + SectionCopy
│   ├── OfflineDatabase.kt          # version 3, AutoMigration(2, 3), VaultSectionEntity + DAO
│   └── RoomOfflineCopy.kt          # sections; vault removal and replaceAll delete orphan sections
└── ui/RelativeTime.kt              # + day-based formatting used by the dashboard

app/src/main/res/
├── drawable/ic_*.xml               # R11
├── values/strings.xml, values-fr/strings.xml   # R13
app/schemas/com.monicahq.android.offline.OfflineDatabase/3.json

app/src/test/java/com/monicahq/android/
├── vault/VaultDashboardRepositoryTest.kt   # NEW
├── vault/VaultDashboardTest.kt             # NEW (pure functions)
├── vault/VaultViewModelTest.kt             # rewritten
├── offline/FakeOfflineCopy.kt              # + sections
└── auth/SessionOfflineCopyTest.kt          # sections erased with the session

app/src/androidTest/java/com/monicahq/android/
└── offline/OfflineDatabaseTest.kt          # + migration 2 → 3, sections round trip, orphan deletion
```

**Structure Decision**: the existing single `app` module, `vault/` package. The dashboard is the vault
screen. Its endpoints move to `lifeevent/`, `reminder/` and `contact/` repositories when their own
screens arrive (R3).

## Order of work

1. Monica pull request (`sort=last-viewed`), merged before the app's pull request. The app work can
   start in parallel against a local instance.
2. Domain, repository and copy (no UI), with their tests.
3. View model, with its tests.
4. Screen, strings, icons and previews; navigation.
5. Accessibility review, Accessibility Scanner, TalkBack, quickstart by hand.

## Documentation to update

- `docs/architecture.md`: the vault dashboard repository and the `vault_sections` table of the copy.
- `docs/FEATURES.md` via the `feature-documentator` skill.
- `README.md`: the minimum Monica version, if the README states one.

## Complexity Tracking

None.
