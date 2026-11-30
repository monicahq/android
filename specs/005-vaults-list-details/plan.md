# Implementation Plan: Vault Card Details

**Branch**: `2026-11-30-vaults-list-details` | **Date**: 2026-11-30 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `specs/005-vaults-list-details/spec.md`

## Summary

Complete the vault cards with what Monica PR #8062 now returns: the web order (`sort=recent`), when
each vault was last opened, up to four faces with "and N more", and the dates awaiting an answer this
month. Photos are fetched with the session through `ApiClient`, held in memory only, and never kept
offline (faces show initials there). The offline copy gains three nullable columns through a Room
auto-migration. An instance that does not return the details yet keeps today's card.

## Technical Context

**Language/Version**: Kotlin 2.4 (built into AGP 9.5), JDK 21

**Primary Dependencies**: Jetpack Compose (BOM 2026.11.01), Material 3, Lifecycle ViewModel,
OkHttp 5, kotlinx.serialization, Room 2.8 + SQLCipher. **No new dependency.**

**Storage**: offline copy (Room + SQLCipher), `vaults` table version 1 → 2; photos in memory only

**Testing**: JUnit 4 + kotlinx-coroutines-test + fakes (JVM, `src/test`), MockWebServer for
`ApiClient`, Compose UI tests with accessibility checks and Room `MigrationTestHelper`
(`src/androidTest`)

**Target Platform**: Android, minSdk 28, targetSdk 37

**Project Type**: mobile app (single `app` module)

**Performance Goals**: cards appear as fast as today (SC-002); photos arrive after, without moving the
layout (faces have a fixed size)

**Constraints**: no photo on disk; token sent only to the instance's origin; readable offline; WCAG
2.2 AA; English and French

**Scale/Scope**: up to a few hundred vaults (4 faces each); one screen changed, one class added

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| Principle | How this plan meets it | Status |
|---|---|---|
| I. Simple | No library (no Coil): one `getImage` in `ApiClient`, one small memory cache, faces as a JSON column rather than a table, auto-migration, reuse of `personInitials` and the stale notice's formatter | ✅ |
| II. Official practices | `VaultsViewModel` keeps one `StateFlow<VaultsUiState>` (adds `avatars`); stateless `VaultsScreen` (takes `now`); repositories own endpoints and JSON; strings in resources; no `!!` | ✅ |
| III. Unit tested | JVM tests for `VaultRepository` (parsing, `sort`, copy), `AvatarRepository` (cache, expiry, owner change, origin), `ApiClient.getImage`, `VaultsViewModel` (avatars), via fakes | ✅ |
| IV. UI tested | Compose tests for each card state: photos, initials, nobody yet, "and N more", footer, older instance, offline copy, French | ✅ |
| V. Native only | Compose only | ✅ |
| VI. Multilingual | Six new keys in English and French, from Monica's own translations (research R9) | ✅ |
| VII. Accessible | Card stays one control with an extended spoken label; faces hidden; contrast checked in light and dark; largest font; automated checks in every UI test | ✅ |
| VIII. Readable offline | New fields kept in the encrypted copy (migration + test); opened line computed against now; photos deliberately not kept (clarification), initials offline | ✅ |

No violation: Complexity Tracking left empty.

**Post-design re-check**: unchanged. The one new class (`AvatarRepository`) has a concrete need (photos
need the token and must stay off disk); the JSON column avoids a table; the copy holds no photo and
no address, so the offline guarantees need no new code.

## Project Structure

### Documentation (this feature)

```text
specs/005-vaults-list-details/
├── spec.md
├── plan.md              # This file
├── research.md          # R1–R9
├── data-model.md
├── quickstart.md
├── contracts/
│   └── vault-card.md
├── checklists/
│   └── requirements.md
└── tasks.md             # /speckit-tasks
```

### Source Code (repository root)

```text
app/src/main/java/com/monicahq/android/
├── network/
│   ├── HttpClients.kt          # HttpAnswer keeps bytes
│   └── ApiClient.kt            # + getImage(url): same origin only, Accept image/*
├── contact/
│   └── AvatarRepository.kt     # NEW: photos in memory, 1 h, 200 entries, per owner
├── vault/
│   ├── Vault.kt                # + lastVisitedAt, faces, upcomingReminderCount; + Face
│   ├── VaultRepository.kt      # sort=recent; parse the three attributes
│   ├── VaultsViewModel.kt      # + avatars in VaultsUiState, loads missing photos
│   └── VaultsScreen.kt         # opened line, faces row, footer, spoken label; takes now
├── offline/
│   ├── OfflineDatabase.kt      # version 2, AutoMigration(1, 2), three columns
│   └── RoomOfflineCopy.kt      # faces JSON in and out, without address
├── ui/
│   ├── RelativeTime.kt         # NEW home of relativeTime (moved from StaleNotice.kt)
│   └── StaleNotice.kt
└── MonicaApplication.kt        # builds AvatarRepository, passes it to VaultsViewModel

app/src/main/res/values{,-fr}/strings.xml   # six keys (research R9)
app/schemas/com.monicahq.android.offline.OfflineDatabase/2.json   # exported

app/src/test/java/com/monicahq/android/
├── contact/AvatarRepositoryTest.kt          # NEW
├── network/ApiClientTest.kt                 # + getImage
├── vault/VaultRepositoryTest.kt             # + attributes, sort, older instance, copy
├── vault/VaultsViewModelTest.kt             # + avatars
└── offline/FakeOfflineCopy.kt               # keeps the new fields

app/src/androidTest/java/com/monicahq/android/
├── offline/OfflineDatabaseTest.kt           # + migration 1 → 2, faces round trip
└── vault/VaultsScreenTest.kt                # + every card state, French, dark
```

**Structure Decision**: the existing single `app` module. `contact/` starts the contacts package
with the one class it needs now (docs/architecture.md: one package per resource).

## Documentation to update

- `docs/architecture.md`: `ApiClient` row gains `getImage`; a line on photos (memory only, never on
  disk, never in the offline copy).
- `docs/FEATURES.md` via the `feature-documentator` skill.
- `specs/003-vaults-list/spec.md` stays as written (history); this spec says what changed.

## Testing after constitution 2.0.0

Constitution 2.0.0 (merged while this feature was in review) removed every UI test. The Compose UI
tests listed in tasks.md (T008, T019, T023) were deleted with `VaultsScreenTest`; what they checked
on screen is now decided by the pure function `vault/VaultCard.kt` (`vaultCardContent`) and tested
on the JVM in `VaultCardTest`. The device tests that remain are the offline copy's (SQLCipher,
migration 1 → 2), which bring `room-testing` back as `docs/testing.md` asks.

## Complexity Tracking

None.
