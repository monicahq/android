# Implementation Plan: APK Artifact

**Branch**: `2026-12-09-apk-artifact` | **Date**: 2026-12-09 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `specs/022-apk-artifact/spec.md`

## Summary

Every run of CI offers an installable app file that anyone can download from the run's summary page.
The file is named with its version and commit. Runs that can read the repository's secrets also
offer a signed release file. Newer files update the app in place, and the debug and release apps
can be installed side by side.

Technically: the `Build` job already compiles both kinds. It gains a step that decodes a testing
keystore from secrets, then renames each APK `monica-<version>-<commit>-<kind>.apk` and uploads it
unzipped. `app/build.gradle.kts` signs both build types with that keystore when four environment
variables are set, and gives debug the `.debug` application id suffix. A debug-only `app_name`
names it "Monica Debug". No Kotlin source, no dependency, no new job.

## Technical Context

**Language/Version**: YAML (GitHub Actions), Gradle Kotlin DSL (AGP 9 with built-in Kotlin), one
Android resource file. No Kotlin source is written.

**Primary Dependencies**: existing `actions/upload-artifact` v7.0.2 (its `archive: false` input,
research R7), existing AGP signing DSL. Nothing new.

**Storage**: N/A. The files are CI artifacts and the key is a set of repository secrets
([data-model.md](data-model.md)).

**Testing**: no JVM test applies (no Kotlin logic). Verified by the scenarios of
[quickstart.md](quickstart.md) on real pull requests and a phone; the existing checks keep running.

**Target Platform**: GitHub Actions (`ubuntu-latest`) and Android 9 (API 28) or newer phones

**Project Type**: mobile-app (single `app` module); this feature touches its build, CI and docs

**Performance Goals**: `Build` grows by at most one minute (SC-004): one decode, two renames, two
uploads of a few megabytes (research R12)

**Constraints**: `Build` keeps its name and always reports (required check, research R4); the release
build stays green without secrets (R2); keys only in secrets and never in logs (R3); the sign-in
return address stays `com.monicahq.android:/oauth/callback` (R9)

**Scale/Scope**: 1 job changed, about 20 lines of build script, 1 resource file, 1 README section,
1 skill command, 4 secrets created by a maintainer

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-checked after Phase 1 design.*

| Principle | Check | Status |
|---|---|---|
| Product context | No behaviour of the app changes; nothing touches the Monica API. The sign-in return address is the one the server accepts (R9). | ✅ |
| I. Simplicity | No plugin, script, module or job. One keystore for both kinds (R1), metadata read with `jq` (R6), the existing upload action. | ✅ |
| II. Android practices | Signing configs and `applicationIdSuffix` are the documented AGP way. No app code. | ✅ |
| III. Unit tested | No ViewModel, repository or logic added; the Kover gate is untouched. Test tasks per story cannot apply: see Complexity Tracking. | ⚠️ justified |
| IV. No UI tests | No screen. Instrumented tests still run on the debug build (its new application id changes nothing for them). | n/a |
| V. Native only | Unchanged. | n/a |
| VI. Multilingual | The only text is the debug app's name, `translatable="false"` like `app_name`. | ✅ |
| VII. Accessible | No screen. | n/a |
| VIII. Offline | No screen. An older file over a newer one is already handled by the offline copy (R10). | n/a |
| Tech standards | No keystore in the repository (security standard); actions stay pinned by commit; no version outside `libs.versions.toml`. | ✅ |
| Workflow & gates | Debug and release builds still run and pass in CI, with or without secrets. README updated (FR-005). | ✅ |

Re-check after design: unchanged.

## Design

### `app/build.gradle.kts`

- Read `MONICA_SIGNING_STORE_FILE`, `MONICA_SIGNING_STORE_PASSWORD`, `MONICA_SIGNING_KEY_ALIAS`,
  `MONICA_SIGNING_KEY_PASSWORD` from the environment. When all four are set, create one signing
  config `testing` and assign it to `debug` and `release` (R1, R2). Otherwise leave both alone.
- `debug { applicationIdSuffix = ".debug" }` (R8).

### `app/src/debug/res/values/strings.xml` (new)

- `app_name` = `Monica Debug`, `translatable="false"` (R8).

### `.github/workflows/ci.yml`, job `Build`

1. Job-level `env`: `HAS_TESTING_KEY: ${{ secrets.ANDROID_TESTING_KEYSTORE != '' }}` (R4).
2. New step, `if: env.HAS_TESTING_KEY == 'true'`: decode `ANDROID_TESTING_KEYSTORE` into
   `$RUNNER_TEMP/testing.jks` and export `MONICA_SIGNING_STORE_FILE` (R3).
3. The existing `./gradlew assembleDebug assembleRelease` step gets the three other secrets as
   `MONICA_SIGNING_*` environment variables (empty without secrets: no signing config).
4. New step: compute `<version>` (R6) and `<commit>` (R5), rename the debug APK, and the signed
   release APK when present, to `monica-<version>-<commit>-<kind>.apk`.
5. Replace the `app-debug` upload with an upload of the debug file, `archive: false`,
   `if-no-files-found: error` (R7).
6. New upload of the release file, same settings, `if: env.HAS_TESTING_KEY == 'true'`.

### Documentation

- `README.md`: new section "Ready-made app files". Where the files are (run summary, three clicks),
  what the names mean, that a pull request's file is built from its merge with `main`, how long they
  are kept, how to install them, side by side and update rules, the sign-in prompt with both apps
  (R9), and the maintainer setup (R14).
- `.claude/skills/take-screenshot/SKILL.md`: launch
  `com.monicahq.android.debug/com.monicahq.android.MainActivity` (R8).
- `docs/FEATURES.md`: one entry (`feature-documentator` skill).

### Requirement coverage

| Requirement | Met by |
|---|---|
| FR-001 | debug upload on every `Build` run, unconditionally |
| FR-002 | rename step (R5, R6) |
| FR-003 | AGP output, `minSdk` 28; release checked first by quickstart 1 (R11) |
| FR-004 | run summary lists the artifacts; no comment step |
| FR-005 | README section |
| FR-006 | uploads come after the Gradle step, which fails the job first |
| FR-007 | signing config only with all four variables; release upload behind `HAS_TESTING_KEY` (R2, R4) |
| FR-008 | secrets in environment variables only, keystore under `$RUNNER_TEMP` (R3); key never used to publish (contract) |
| FR-009 | one stable key + `.debug` suffix (R1, R8); runs without secrets are the spec's edge case |
| FR-010 | R12, checked by quickstart 8 |

### Outside the repository

A maintainer does research R14 (keystore, four secrets) before or after the merge; until then every
run behaves like a fork's and stays green. Nothing changes in the ruleset: `Build` keeps its name.

## Project Structure

### Documentation (this feature)

```text
specs/022-apk-artifact/
├── plan.md
├── research.md
├── data-model.md
├── quickstart.md
├── contracts/
│   └── ci-apk.md
└── tasks.md             # /speckit-tasks, not created here
```

### Source Code (repository root)

```text
.github/workflows/ci.yml                   # Build job: keystore, rename, two uploads
app/build.gradle.kts                       # testing signing config, debug id suffix
app/src/debug/res/values/strings.xml       # new: "Monica Debug"
app/proguard-rules.pro                     # only if quickstart 1 finds a crash (R11)
README.md                                  # new "Ready-made app files" section
.claude/skills/take-screenshot/SKILL.md    # debug package name
docs/FEATURES.md                           # feature entry
```

**Structure Decision**: no source tree change. Build settings, CI and documentation; `app/src/main`
is not touched.

## Complexity Tracking

| Violation | Why Needed | Simpler Alternative Rejected Because |
|-----------|------------|-------------------------------------|
| No unit test tasks per user story (Development Workflow) | The feature adds no Kotlin: no class to test. | Tests of the YAML or the build script would test GitHub and AGP, not this project. The stories are verified on real pull requests and a phone with `quickstart.md`, as in `specs/004-sonarqube-analysis`. |
