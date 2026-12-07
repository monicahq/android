# Implementation Plan: Open a Contact from the Vault Dashboard

**Branch**: `2026-12-07-vault-home-contact-links` | **Date**: 2026-12-07 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `specs/013-vault-home-contact-links/spec.md`

## Summary

The vault dashboard's Favourite people and Recently viewed rows become buttons that open the contact
screen of `specs/009-contact-page`, as the web's rows link to the contact page. The dashboard already
holds each row's contact id (`PersonRow.id`, kept in the offline copy too), and the navigation graph
already has `ContactDestination(vaultId, contactId)`. The change is one new action, `onContact`,
threaded from `SignedInApp` through `VaultRoute` and `VaultActions` to the person rows, which become
clickable with the button role. No API, repository, view model or string change (research R1–R4).

## Technical Context

**Language/Version**: Kotlin (built into AGP 9), JDK 21

**Primary Dependencies**: Jetpack Compose, Material 3, Navigation Compose (type-safe routes); all
already in the project, nothing added

**Storage**: none new; the dashboard's encrypted offline copy already holds the contact ids

**Testing**: JUnit + `kotlinx-coroutines-test` on the JVM; no UI tests (Principle IV)

**Target Platform**: Android, minSdk 28, targetSdk 37

**Project Type**: mobile app (single `app` module)

**Performance Goals**: the contact screen opens on tap as from People (spec 009 SC: under 1 s with a
copy)

**Constraints**: WCAG 2.2 AA (48 dp targets, button role, one TalkBack item per row); offline rows stay
tappable; one screen per burst of taps

**Scale/Scope**: two cards, up to three rows each; three Kotlin files touched

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| Principle | Check | Status |
|---|---|---|
| Product context | Same behaviour as the web (rows link to the contact page); same API, no new endpoint; the API's contact read records the visit as the web's does | Pass |
| I. Simplicity | One lambda added to existing actions; the shared private `Row` composable gains an optional `onClick`, no new abstraction, no library | Pass |
| II. Android practices | Stateless `VaultScreen` forwards the event; navigation stays in `SignedInApp`, as for People and Search | Pass |
| III. Unit tested | No new non-UI logic: the row's id is already produced and tested by `VaultDashboardRepositoryTest`, and the double-tap guard (`ifOnTop`) is the existing one. Nothing new to cover; Kover unchanged (R4) | Pass |
| IV. No UI tests | No UI test added; previews already cover the cards; checked by hand on an emulator | Pass |
| V. Native only | Compose | Pass |
| VI. Multilingual | No new text: TalkBack reads the row's own texts merged, with the button role, as People's rows (R3) | Pass |
| VII. Accessible | Whole row is the target, ≥ 56 dp high and full width; role Button; merged label; focusable by keyboard and Switch Access through `clickable`; `accessibility-reviewer` and Accessibility Scanner before the PR | Pass |
| VIII. Offline | No new data shown; the dashboard and the contact screen already read offline; no exception used | Pass |

Post-design re-check: unchanged, all pass. No Complexity Tracking entry.

## Project Structure

### Documentation (this feature)

```text
specs/013-vault-home-contact-links/
├── plan.md              # This file
├── research.md          # Phase 0
├── data-model.md        # Phase 1
├── quickstart.md        # Phase 1
├── contracts/
│   └── dashboard-contact-navigation.md
└── tasks.md             # Phase 2 (/speckit-tasks)
```

### Source Code (repository root)

```text
app/src/main/java/com/monicahq/android/
├── SignedInApp.kt              # VaultDestination: onContact → ContactDestination(vaultId, contactId), guarded by ifOnTop
└── vault/
    └── VaultScreen.kt          # VaultRoute(onContact), VaultActions.onContact, SectionCardView/SectionRows pass it,
                                # Row(onClick = …) clickable with Role.Button, PersonRowView uses it
docs/FEATURES.md                # feature-documentator entry
```

**Structure Decision**: single `app` module, existing `vault` package. Only `VaultScreen.kt` and
`SignedInApp.kt` change in code; the `VaultScreen` KDoc saying rows lead nowhere is updated.

## Complexity Tracking

No violation to justify.
