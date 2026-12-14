# Implementation Plan: Bottom menu without labels

**Branch**: `2026-12-14-remove-bottom-nav-labels` | **Date**: 2026-12-14 | **Spec**: [spec.md](spec.md)

## Summary

Drop the visible text under the five icons of the vault's bottom menu. Each item keeps its name for
TalkBack through the icon's content description (same strings as the old labels), keeps its
selected/disabled state, and the current place stays marked by Material's indicator pill (a shape,
not only a colour). Only `VaultChrome.kt` changes, plus previews, the features list.

## Technical Context

**Language/Version**: Kotlin, Jetpack Compose, Material 3 (`NavigationBar`, `NavigationBarItem`)

**Primary Dependencies**: none added

**Storage**: N/A

**Testing**: no logic changes, so no new unit test; previews plus a check by hand (constitution IV)

**Target Platform**: Android, minSdk 28

**Project Type**: mobile-app

**Performance Goals**: N/A

**Constraints**: WCAG 2.2 AA (name, role, state, 48dp targets, largest font), English and French

**Scale/Scope**: one composable file, used by 5 screens

## Constitution Check

- I Simple: yes, a few lines removed; no new abstraction.
- II Official practices: stays a stateless composable.
- III Unit tested: no ViewModel, repository or non-UI logic changes; nothing to test on the JVM.
  The bar is already excluded from the coverage gate (`c5ddf69`).
- IV No UI tests: respected; previews and hand check.
- V Native only / VI Multilingual: no new string; the existing `dashboard_tab_*` strings in
  English and French are reused as accessible names.
- VII Accessible: name moves to the icon's content description; role Tab and selected/disabled
  come from `NavigationBarItem`; run `accessibility-reviewer`, Accessibility Scanner, TalkBack.
- VIII Offline: no instance data; not applicable.

No violation, so no Complexity Tracking.

## Project Structure

```text
specs/024-remove-bottom-nav-labels/
├── spec.md  plan.md  research.md  data-model.md  quickstart.md  tasks.md (next step)

app/src/main/java/com/monicahq/android/vault/VaultChrome.kt   # edit: items without label, previews
docs/FEATURES.md                                              # new entry
```

**Structure Decision**: existing single `app` module; no contracts (no external interface changes).
