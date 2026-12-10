# Implementation Plan: Default instance address my.monicahq.com

**Branch**: `2026-12-10-default-instance-url` | **Date**: 2026-12-10 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `specs/021-default-instance-url/spec.md`

## Summary

Release builds default to the hosted service `https://my.monicahq.com`; debug builds keep the local
`https://monica.test`. The default lives in one place, `instance/Instance.kt`: a pure function
`defaultInstanceUrl(debug: Boolean)` picks the address, and `DEFAULT_INSTANCE_URL` becomes
`defaultInstanceUrl(BuildConfig.DEBUG)`. Every current user of the constant (instance repository,
welcome state, instance sheet "Reset to default", empty field in `normalizeInstanceUrl`) follows
without change. Examples naming `app.monicahq.com` in comments, previews and tests become
`my.monicahq.com`.

## Technical Context

**Language/Version**: Kotlin (AGP 9 built-in), JDK 21

**Primary Dependencies**: none new (Android Gradle Plugin's `BuildConfig`, already enabled)

**Storage**: DataStore Preferences key `instance_url`, unchanged; absent means the default

**Testing**: JUnit 4 JVM tests in `app/src/test` (`testDebugUnitTest`)

**Target Platform**: Android, minSdk 28, targetSdk 37

**Project Type**: mobile app (single `app` module)

**Performance Goals**: N/A (a constant)

**Constraints**: release builds never use `monica.test`; addresses already saved are not touched

**Scale/Scope**: 1 source file changed for behaviour, a few comments/previews/tests, docs entry

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| Principle | Status | Notes |
|-----------|--------|-------|
| I. Simplicity | PASS | One function and one value; no new module, library, flavour or abstraction. |
| II. Android practices | PASS | Repository stays the source of truth; `BuildConfig.DEBUG` is the standard build-type switch, already used for `allowHttp`. |
| III. Unit tested | PASS | `defaultInstanceUrl` tested for both build types; existing repository/ViewModel tests keep asserting `DEFAULT_INSTANCE_URL`. |
| IV. No UI tests | PASS | No screen change. |
| V. Native only | PASS | — |
| VI. Multilingual | PASS | No new text; the address is shown through existing strings. Only a translator comment example changes. |
| VII. Accessible | PASS | No UI change; nothing for TalkBack. |
| VIII. Offline | N/A | No instance data shown; the address is a device setting. |

Post-design re-check: PASS, nothing added.

## Project Structure

### Documentation (this feature)

```text
specs/021-default-instance-url/
├── plan.md
├── research.md
├── data-model.md
├── quickstart.md
├── contracts/
│   └── default-instance.md
└── tasks.md             # /speckit-tasks
```

### Source Code (repository root)

```text
app/src/main/java/com/monicahq/android/
├── instance/Instance.kt              # defaultInstanceUrl(), DEFAULT_INSTANCE_URL, KDoc
├── welcome/InstanceSheet.kt          # preview example address
└── account/SettingsMenuDrawer.kt     # preview example address
app/src/main/res/values/strings.xml   # translator comment example
app/src/test/java/com/monicahq/android/
├── instance/InstanceTest.kt          # default per build type, examples
└── welcome/HighlightTest.kt          # example address
docs/FEATURES.md                      # new entry
```

**Structure Decision**: single `app` module as today; the change stays inside the `instance` package.

## Complexity Tracking

None.
