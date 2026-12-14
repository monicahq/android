# Implementation Plan: Remove Notifications, Export and import, and Billing from the settings menu

**Branch**: `2026-12-14-remove-settings-tabs` | **Date**: 2026-12-14 | **Spec**: [spec.md](spec.md)

## Summary

The settings menu is built from the `SettingsEntry` and `SettingsGroup` enums
(`account/SettingsMenu.kt`); the drawer draws whatever `settingsMenu()` returns. Delete the three
entries (`Notifications`, `ExportAndImport`, `Billing`) and the `Account` group, which only held
Billing, so no empty heading can appear. Delete the strings and the drawable only these entries
used. Update the menu test and the features list.

## Technical Context

**Language/Version**: Kotlin, Jetpack Compose, Material 3

**Primary Dependencies**: none added

**Storage**: N/A

**Testing**: JVM unit test `SettingsMenuTest` (groups, entries, order, built entries); lint
(unused resources); preview and check by hand

**Target Platform**: Android, minSdk 28

**Project Type**: mobile-app

**Constraints**: WCAG 2.2 AA (menu unchanged apart from fewer rows), English and French, no new text

**Scale/Scope**: `SettingsMenu.kt`, `strings.xml` (en, fr), `ic_coin.xml`, `SettingsMenuTest.kt`,
`docs/FEATURES.md`

## Constitution Check

- I Simple: pure deletion; the drawer already skips nothing and shows no group without entries
  because the group itself is removed.
- II Official practices: no change to the architecture.
- III Unit tested: `SettingsMenuTest` is updated to the new groups and entries.
- IV No UI tests: respected.
- V Native / VI Multilingual: strings removed in both languages, none added.
- VII Accessible: same composables, fewer rows; check with TalkBack and the largest text.
- VIII Offline: no instance data; not applicable.

No violation, so no Complexity Tracking.

## Project Structure

```text
specs/027-remove-settings-entries/
├── spec.md  plan.md  research.md  data-model.md  quickstart.md  tasks.md (next step)

app/src/main/java/com/monicahq/android/account/SettingsMenu.kt   # edit: 3 entries and Account group removed
app/src/main/res/values/strings.xml                              # edit: 4 strings removed
app/src/main/res/values-fr/strings.xml                           # edit: 4 strings removed
app/src/main/res/drawable/ic_coin.xml                            # delete: only Billing used it
app/src/test/java/com/monicahq/android/account/SettingsMenuTest.kt  # edit
docs/FEATURES.md                                                 # new entry
```

**Structure Decision**: existing single `app` module; no contracts (no external interface change).
