# Implementation Plan: Faster screen transitions

**Branch**: `2026-12-14-screen-transition-speed` | **Date**: 2026-12-14 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `/specs/023-screen-transition-speed/spec.md`

## Summary

The signed-in `NavHost` has no transition set, so it uses the library default, a cross-fade of about
700 ms. Set shorter fades once on the `NavHost` (enter 150 ms, exit 90 ms). See [research.md](research.md).

## Technical Context

**Language/Version**: Kotlin, JDK 21

**Primary Dependencies**: Navigation Compose 2.10.2, Compose animation (already in use)

**Storage**: N/A

**Testing**: no unit test applies (UI configuration only, no logic); checked by hand, see [quickstart.md](quickstart.md)

**Target Platform**: Android, minSdk 28

**Project Type**: mobile-app

**Performance Goals**: new screen fully visible in 300 ms or less

**Constraints**: respects the system setting that removes animations; no new string

**Scale/Scope**: one file, `SignedInApp.kt`

## Constitution Check

- I Simplicity: four lines on the existing `NavHost`, no abstraction. Pass.
- II Official practices: documented `NavHost` parameters. Pass.
- III Unit tested: no logic added; justified in research.md decision 4. Pass.
- IV No UI tests: none added. Pass.
- V Native only. Pass.
- VI Multilingual: no text. Pass.
- VII Accessible: reduced-motion setting respected (decision 3); less motion overall. Pass.
- VIII Offline: no instance data touched. Pass.

## Project Structure

```text
specs/023-screen-transition-speed/
├── plan.md
├── research.md
├── data-model.md
├── quickstart.md
└── tasks.md          # /speckit-tasks

app/src/main/java/com/monicahq/android/SignedInApp.kt   # only source file changed
docs/FEATURES.md                                          # new entry
```

**Structure Decision**: existing single `app` module; no new file.

## Complexity Tracking

No violation.
