# Implementation Plan: Vault switcher menu opens under the vault name, almost full width

**Branch**: `2026-12-14-vault-switcher-popover` | **Date**: 2026-12-14 | **Spec**: [spec.md](spec.md)

## Summary

`VaultChrome.kt` shows the vault menu in a `Popup` whose position provider (`VaultMenuPosition`)
pins it to x = 0 and whose content is `fillMaxWidth()` in a square-cornered `Surface` (spec 45, "full
width"). Change it to a floating card: the content gets an explicit width (screen width minus a 16dp
margin on each side, capped at 560dp), rounded corners and keeps its shadow; the position provider
centres the card horizontally and still puts it at the bottom edge of the top bar. The width rule is
a small pure function so it is unit tested.

## Technical Context

**Language/Version**: Kotlin, Jetpack Compose, Material 3

**Primary Dependencies**: none added

**Storage**: N/A

**Testing**: JVM tests `VaultMenuPositionTest` (centred x, y at the bar's bottom edge, RTL) and a new
`VaultMenuWidthTest` (margin, cap, small screens); previews (portrait, dark, large font, wide window);
check by hand with TalkBack

**Target Platform**: Android, minSdk 28

**Project Type**: mobile-app

**Constraints**: WCAG 2.2 AA (content and semantics unchanged), English and French, no new text

**Scale/Scope**: `VaultChrome.kt`, `VaultMenuPositionTest.kt`, new `VaultMenuWidthTest.kt`,
`docs/FEATURES.md`

## Constitution Check

- I Simple: no new abstraction beyond one width function; same popup.
- II Official practices: stateless composables, state unchanged.
- III Unit tested: position and width rules covered by JVM tests.
- IV No UI tests: respected; previews and hand check.
- V Native / VI Multilingual: no text added or changed.
- VII Accessible: semantics, 48dp rows, scrolling unchanged; check TalkBack, largest font, landscape, RTL.
- VIII Offline: presentation only, no instance data added.

No violation, so no Complexity Tracking.

## Project Structure

```text
specs/028-vault-switcher-popover/
├── spec.md  plan.md  research.md  data-model.md  quickstart.md  tasks.md (next step)

app/src/main/java/com/monicahq/android/vault/VaultChrome.kt            # edit: width, shape, centred position
app/src/test/java/com/monicahq/android/vault/VaultMenuPositionTest.kt  # edit
app/src/test/java/com/monicahq/android/vault/VaultMenuWidthTest.kt     # new
docs/FEATURES.md                                                       # new entry
```

**Structure Decision**: existing single `app` module; no contracts (no external interface change).
