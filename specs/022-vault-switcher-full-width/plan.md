# Implementation Plan: Full-width vault switcher menu

**Branch**: `2026-12-14-vault-switcher-full-width` | **Date**: 2026-12-14 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `specs/022-vault-switcher-full-width/spec.md`

## Summary

The vault menu is a Material `DropdownMenu` anchored to the switcher pill, so it is a small card
(`minWidth = 280.dp`) hanging under it. It becomes a `Popup` placed at the bottom of the top bar,
at the left edge of the window, with `usePlatformDefaultWidth = false` and a content that fills the
width. A tiny pure `PopupPositionProvider` (x = 0, y = the anchor's top) is unit tested. Content,
order, actions and semantics stay the same; only `VaultChrome.kt` changes.

## Technical Context

**Language/Version**: Kotlin (AGP 9 built-in), JDK 21, Compose BOM 2026.11.01, Material 3

**Primary Dependencies**: none new (`androidx.compose.ui.window.Popup`, already in Compose UI)

**Storage**: N/A

**Testing**: JUnit 4 JVM tests in `app/src/test` (`testDebugUnitTest`)

**Target Platform**: Android, minSdk 28, targetSdk 37

**Project Type**: mobile app (single `app` module)

**Constraints**: no UI tests (constitution IV); every vault screen shares `VaultTopBar`

**Scale/Scope**: 1 source file (`vault/VaultChrome.kt`), 1 new unit test, previews, docs entry

## Constitution Check

| Principle | Status | Notes |
|-----------|--------|-------|
| I. Simplicity | PASS | A standard `Popup` and a 3-line position provider; no library, no new module. |
| II. Android practices | PASS | Stateless composables; the state (`VaultSwitcherState`) and the ViewModels are unchanged. |
| III. Unit tested | PASS | The position provider is a pure class tested on the JVM; open/choose/close behaviour stays covered by the existing ViewModel tests. |
| IV. No UI tests | PASS | Previews (light, dark, large font) and a check by hand; no Compose tests. |
| V. Native only | PASS | — |
| VI. Multilingual | PASS | No new text. |
| VII. Accessible | PASS | Heading, selected state, 48 dp targets and focus kept; checked with TalkBack, Accessibility Scanner and `accessibility-reviewer`. |
| VIII. Offline | PASS | The vault list shown is unchanged; same data as today. |

Post-design re-check: PASS.

## Project Structure

### Documentation (this feature)

```text
specs/022-vault-switcher-full-width/
├── plan.md
├── research.md
├── data-model.md
├── quickstart.md
└── tasks.md             # /speckit-tasks
```

No `contracts/`: no API or external interface changes.

### Source Code (repository root)

```text
app/src/main/java/com/monicahq/android/vault/VaultChrome.kt   # Popup menu, position provider, previews
app/src/test/java/com/monicahq/android/vault/VaultMenuPositionTest.kt
docs/FEATURES.md                                              # new entry
```

## Complexity Tracking

None.
