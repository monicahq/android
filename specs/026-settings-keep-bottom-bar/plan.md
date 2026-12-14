# Implementation Plan: Keep the bottom menu in the settings screens

**Branch**: `2026-12-14-keep-bottom-bar-settings` | **Date**: 2026-12-14 | **Spec**: [spec.md](spec.md)

## Summary

Show the vault's bottom menu (`VaultNavigationBar`) on Profile, Preferences, Logs and Emails sent.
Those four destinations are opened from the settings menu on the same back stack, above whatever
screen was open, but know nothing of a vault. Each now carries an optional `vaultId`, taken at the
moment the menu entry is picked from the screen underneath (a vault screen, or a settings screen
that already carries it). Each settings screen takes a `bottomBar` slot for its `Scaffold`; the
nav host fills it with the vault menu when `vaultId` is set, with no tab selected. A tap uses the
navigation helpers the vault screens already use (`showVault`, `showPlace`), which also drop the
settings screen from the back stack.

## Technical Context

**Language/Version**: Kotlin, Jetpack Compose, Material 3, Navigation Compose (type-safe routes)

**Primary Dependencies**: none added

**Storage**: N/A (the vault id lives in the navigation route; nothing persisted)

**Testing**: JVM unit test of the pure function that finds the vault of a screen
(`vaultIdOf(route)`) and of the tab-less bar state; previews; check by hand

**Target Platform**: Android, minSdk 28

**Project Type**: mobile-app

**Performance Goals**: N/A

**Constraints**: WCAG 2.2 AA (bar unchanged; content not hidden behind it), English and French,
no new string

**Scale/Scope**: `SignedInApp.kt`, `VaultChrome.kt`, four settings screens in `account/`

## Constitution Check

- I Simple: reuses `VaultNavigationBar` and the existing navigation helpers; one optional argument
  per route and one slot per screen; no new abstraction.
- II Official practices: stateless screens, a slot for the bar (the Scaffold's own `bottomBar`).
- III Unit tested: the only logic (which vault a screen belongs to) is a pure function in its own
  file with a JVM test; ViewModels are untouched.
- IV No UI tests: respected; previews and hand check.
- V Native / VI Multilingual: no new text; existing `dashboard_tab_*` strings are reused.
- VII Accessible: the bar is the same composable (name, tab role, disabled state, 48dp); no tab
  selected; Scaffold content padding keeps the last element above the bar; run
  `accessibility-reviewer`, Accessibility Scanner and TalkBack.
- VIII Offline: no instance data added; not applicable.

No violation, so no Complexity Tracking.

## Project Structure

```text
specs/026-settings-keep-bottom-bar/
├── spec.md  plan.md  research.md  data-model.md  quickstart.md  tasks.md (next step)

app/src/main/java/com/monicahq/android/
├── SignedInApp.kt              # edit: vaultId on the 4 settings routes, bottom bar helper, tab actions
├── SettingsVault.kt            # new: vaultIdOf(route), pure
├── vault/VaultChrome.kt        # edit: current becomes VaultTab? (null = none), previews
└── account/                    # edit: ProfileScreen, PreferencesScreen, LogsScreen (+ LogsScaffold,
                                #       so EmailsSentScreen): bottomBar slot, preview with the bar
app/src/test/java/com/monicahq/android/SettingsVaultTest.kt   # new
docs/FEATURES.md                                              # new entry
```

**Structure Decision**: existing single `app` module; no contracts (no external interface changes).
