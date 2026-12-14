# Research: Faster screen transitions

## Cause

`SignedInNavHost` (`app/src/main/java/com/monicahq/android/SignedInApp.kt`) calls `NavHost` with no
transition. Navigation Compose 2.10.2 (`gradle/libs.versions.toml`) then applies its default: a
cross-fade of about 700 ms (fade out of the old screen, then fade in of the new one). That is the
"super slow" feeling.

## Decision 1: set the transitions once, on the `NavHost`

`NavHost` accepts `enterTransition`, `exitTransition`, `popEnterTransition` and `popExitTransition`
for every destination (Android docs, "Animate while navigating to different destinations"). A pop
transition that is not given falls back to the enter / exit one, so two lambdas cover both directions.

- **Rationale**: one place, same effect everywhere (FR-002), no per-destination code.
- **Alternatives**: per-destination transitions (repetition, no need); `EnterTransition.None`
  (abrupt, rejected by spec story 2); a slide (more movement, the spec asks for subtler).

## Decision 2: a short cross-fade of 150 ms

`fadeIn(tween(150))` on enter, `fadeOut(tween(90))` on exit, so the old screen is gone before the
new one is fully there. Both are under the 300 ms target (SC-001).

- **Rationale**: same family as today's effect, only shorter; no movement, so nothing to disorient.
- **Alternatives**: keep 700 ms (the problem); 300 ms (at the limit, still feels slow on a long list).

## Decision 3: reduced motion needs no code

Compose animations follow the system "animator duration scale": with animations turned off, every
`tween` ends at once (FR-004, SC-003). Checked by hand with the developer setting.

## Decision 4: no new unit test

The change is two animation specs in UI code; there is no ViewModel, repository or logic to test, and
the constitution forbids UI tests. Verification is by hand (quickstart). No coverage is lost.
