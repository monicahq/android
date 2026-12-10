# Research: Default instance address my.monicahq.com

## R1. Where the default differs per build type

- **Decision**: A pure function `defaultInstanceUrl(debug: Boolean): String` in
  `instance/Instance.kt`, and `val DEFAULT_INSTANCE_URL = defaultInstanceUrl(BuildConfig.DEBUG)`.
- **Rationale**: Keeps the instance rules in one Kotlin file. The release value is unit tested even
  though `testDebugUnitTest` runs the debug variant. `BuildConfig.DEBUG` already decides
  `allowHttp` in `MonicaApplication`, so the switch is consistent.
- **Alternatives considered**:
  - `buildConfigField` per build type in `app/build.gradle.kts`: the release value could not be
    asserted by the debug unit tests, and instance knowledge would be split between Gradle and Kotlin.
  - A `src/debug` / `src/release` source set each defining the constant: two files for one string.
  - Injecting the default into `InstanceRepository`, `WelcomeUiState`, `InstanceSheetViewModel` and
    `normalizeInstanceUrl`: four signatures changed for no test that needs it.

## R2. `const val` no longer possible

- **Decision**: `DEFAULT_INSTANCE_URL` becomes a top-level `val`.
- **Rationale**: `BuildConfig.DEBUG` is not a compile-time constant. No caller uses the value in an
  annotation or a `when` constant, so nothing else changes.

## R3. People who saved an address before

- **Decision**: Nothing to migrate.
- **Rationale**: `InstanceRepository` stores only what the person saved (`instance_url`) and falls
  back to the default when the key is absent. Saved addresses and sessions stay as they are (FR-004).
  A device that never saved one switches to `my.monicahq.com` in release builds, which is the goal.

## R4. Hosted address

- **Decision**: `https://my.monicahq.com`, already in normalised form (lowercase host, no trailing
  slash), so typing `my.monicahq.com` by hand saves the same string.
- **Rationale**: The Monica repo names `my.monicahq.com` its hosted service (README, changelog of
  2026-12-06). The instance check (`/api/v1/status`, OAuth discovery) is the same as for any
  instance (FR-005).

## R5. Older specs naming app.monicahq.com

- **Decision**: Leave `specs/001-*` and `specs/002-*` as history; this spec supersedes their default.
  Update live examples only (translator comment, previews, tests, KDoc).
