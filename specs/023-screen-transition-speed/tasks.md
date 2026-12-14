# Tasks: Faster screen transitions

**Input**: Design documents from `/specs/023-screen-transition-speed/`
**Tests**: none (UI configuration only, see research.md decision 4); checked by hand.

## Phase 1: User Story 1 - Moving between screens feels instant (P1) 🎯 MVP

**Goal**: new screen readable in 300 ms or less, forward and back.
**Independent test**: quickstart steps 3 and 4.

- [x] T001 [US1] Set `enterTransition = { fadeIn(tween(150)) }` and `exitTransition = { fadeOut(tween(90)) }` on the `NavHost` of `SignedInNavHost` in app/src/main/java/com/monicahq/android/SignedInApp.kt, with the imports; pop transitions fall back to them

## Phase 2: User Story 2 - Same soft effect everywhere (P2)

**Independent test**: quickstart steps 3, 4 and 6.

- [x] T002 [US2] Check that no destination in app/src/main/java/com/monicahq/android/SignedInApp.kt overrides the transitions, and that the `dialog` destinations are unaffected

## Phase 3: User Story 3 - Reduced motion (P2)

**Independent test**: quickstart step 5.

- [ ] T003 [US3] Run quickstart step 5 on a device or emulator with animations off; no code expected (research.md decision 3)

## Phase 4: Polish

- [x] T004 Add an entry to docs/FEATURES.md following the `feature-documentator` skill
- [x] T005 Run `./gradlew spotlessApply lintDebug testDebugUnitTest koverVerifyDebug assembleDebug`

## Dependencies

T001 → T002 → T003 → T004 → T005. Nothing runs in parallel (one file).

**MVP**: T001.
