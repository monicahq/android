---
description: "Task list for the APK artifact feature"
---

# Tasks: APK Artifact

**Input**: Design documents from `specs/022-apk-artifact/`

**Prerequisites**: plan.md, spec.md, research.md, data-model.md, contracts/ci-apk.md, quickstart.md

**Tests**: None to write. The feature adds no Kotlin (plan.md, Complexity Tracking). Each story is
verified on real CI runs and a phone with the scenarios of quickstart.md, listed in each story's
phase and in the Rollout phase.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies on incomplete tasks)
- **[Story]**: Which user story the task belongs to (US1, US2)

---

## Phase 1: Setup

No setup: the project, the `Build` job and the pinned `actions/upload-artifact` v7.0.2 already exist.

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: signing and the debug application id, which both stories rely on: Story 1 for in-place
updates of the debug file, Story 2 for the signed release file.

- [X] T001 In `app/build.gradle.kts`, read `MONICA_SIGNING_STORE_FILE`, `MONICA_SIGNING_STORE_PASSWORD`, `MONICA_SIGNING_KEY_ALIAS` and `MONICA_SIGNING_KEY_PASSWORD` from the environment (`System.getenv`, names from contracts/ci-apk.md "Build environment variables"); only when all four are non-empty, create a `testing` signing config and assign it to both the `debug` and `release` build types, otherwise change nothing (research R1, R2; data-model.md `App file.signature`, `Testing key.keystore`, `Testing key.used for`). Add a one-line comment saying why it is optional.
- [X] T002 In the same `buildTypes` block of `app/build.gradle.kts`, add `debug { applicationIdSuffix = ".debug" }` (research R8; data-model.md `App file.application id`)
- [X] T003 [P] Create `app/src/debug/res/values/strings.xml` overriding `app_name` with `Monica Debug`, `translatable="false"` like the main one (research R8; contracts/ci-apk.md "Installed apps")
- [X] T004 Run `./gradlew spotlessApply assembleDebug assembleRelease` without the variables: both pass, `app/build/outputs/apk/release/` holds `app-release-unsigned.apk`, and `app/build/outputs/apk/debug/output-metadata.json` shows `applicationId` `com.monicahq.android.debug`
- [X] T005 Create a throwaway keystore under `$TMPDIR` with `keytool`, export the four variables, run `./gradlew assembleDebug assembleRelease`, and check both APKs are signed with it (`apksigner verify --print-certs` from the SDK build-tools); then delete the keystore

**Checkpoint**: the build signs both kinds when the variables are set, and is unchanged without them.

---

## Phase 3: User Story 1 - Install the app of a pull request or of `main` (Priority: P1) 🎯 MVP

**Goal**: every run offers `monica-<version>-<commit>-debug.apk` on its summary page, unzipped,
documented, updating the previous debug app in place when the run can read the secrets.

**Independent Test**: quickstart.md scenarios 2, 3 and 6 (scenario 3 needs the secrets of T015).

- [X] T006 [US1] In the `Build` job of `.github/workflows/ci.yml`, add the job-level `env` `HAS_TESTING_KEY: ${{ secrets.ANDROID_TESTING_KEYSTORE != '' }}` and a step before the Gradle step, `if: env.HAS_TESTING_KEY == 'true'`, that decodes `ANDROID_TESTING_KEYSTORE` with `base64 -d` into `$RUNNER_TEMP/testing.jks` and appends `MONICA_SIGNING_STORE_FILE=$RUNNER_TEMP/testing.jks` to `$GITHUB_ENV` (research R3, R4; contracts/ci-apk.md "Repository secrets"; data-model.md `Testing key.keystore`). The secret goes in through the step's `env`, never inline in `run`.
- [X] T007 [US1] On the existing `Build debug and release` step of `.github/workflows/ci.yml`, pass `MONICA_SIGNING_STORE_PASSWORD`, `MONICA_SIGNING_KEY_ALIAS` and `MONICA_SIGNING_KEY_PASSWORD` from the three other `ANDROID_TESTING_*` secrets through the step's `env` (contracts/ci-apk.md "Build environment variables")
- [X] T008 [US1] Add a step after the Gradle step in `.github/workflows/ci.yml` that sets `version` from `jq -r '.elements[0].versionName' app/build/outputs/apk/debug/output-metadata.json` and `commit` from the first 7 characters of `${{ github.event.pull_request.head.sha || github.sha }}`, then moves `app/build/outputs/apk/debug/app-debug.apk` to `app/build/outputs/apk/debug/monica-$version-$commit-debug.apk` (research R5, R6; data-model.md `App file.kind`, `App file.version`, `App file.commit`, `App file.name`). Pass the SHA expression through `env`, not inline in the script.
- [X] T009 [US1] Replace the `Upload debug APK` step of `.github/workflows/ci.yml` (artifact `app-debug`) with an upload of `app/build/outputs/apk/debug/monica-*-debug.apk` using `archive: false` and `if-no-files-found: error`, with no `name` and no `retention-days` (research R7, R13; data-model.md `App file.kept for`). Keep the job's name `Build` (research R4).
- [X] T010 [P] [US1] Add a "Ready-made app files" section to `README.md`: where the files of a pull request and of `main` are (Checks → the run → the summary page), what the name says (version, commit of the last push; a pull request's file is built from its merge with `main`), that the download is the `.apk` itself, how long files are kept and how to build one by hand (`./gradlew assembleDebug`), how to install, and the update rules: a newer file of the same kind updates in place, files of runs without secrets (forks, Dependabot) and builds made by hand need an uninstall first, Monica Debug and Monica sit side by side, and the sign-in prompt when both are installed (pick the app that started the sign-in). Sources: spec.md Edge Cases, research R5, R8, R9, R10, R13.
- [X] T011 [P] [US1] In `.claude/skills/take-screenshot/SKILL.md`, change the launch command to `adb shell am start -n com.monicahq.android.debug/com.monicahq.android.MainActivity` (research R8). The sandbox denies writes to `.claude/skills`: do it outside the sandbox, or ask the user.

**Checkpoint**: a pull request's run offers the named debug file; with the secrets, debug files
update each other in place.

---

## Phase 4: User Story 2 - Install the release version of a change (Priority: P2)

**Goal**: runs that can read the secrets also offer `monica-<version>-<commit>-release.apk`, signed
with the testing key; runs that cannot offer nothing more and stay green.

**Independent Test**: quickstart.md scenarios 1, 4 and 5.

- [X] T012 [US2] Extend the rename step of T008 in `.github/workflows/ci.yml`: when `app/build/outputs/apk/release/app-release.apk` exists (signed; the unsigned build is `app-release-unsigned.apk` and is left alone), move it to `app/build/outputs/apk/release/monica-$version-$commit-release.apk` (data-model.md `App file.kind`, `App file.name`, `App file.signature`)
- [X] T013 [US2] Add an upload step after the debug upload in `.github/workflows/ci.yml`, `if: env.HAS_TESTING_KEY == 'true'`, of `app/build/outputs/apk/release/monica-*-release.apk` with `archive: false` and `if-no-files-found: error` (research R4, R7; FR-007)
- [X] T014 [P] [US2] Add to the README section of T010 in `README.md` the release file (offered only with the secrets, signed with a testing key never used to publish) and the maintainer setup of research R14: create the keystore with `keytool`, the four secrets with `base64 -w0`, delete the local copy, what happens until they exist, and that setting only some of the four secrets makes `Build` fail until the others are added (contracts/ci-apk.md "Repository secrets"; data-model.md `Testing key.lifetime`)

**Checkpoint**: both files on runs with secrets; the debug file only, and green, without them.

---

## Phase 5: Polish & Cross-Cutting Concerns

- [ ] T015 Ask a maintainer to do `specs/022-apk-artifact/research.md` R14 (keystore and the four `ANDROID_TESTING_*` secrets in the repository settings). Do not create or store a key yourself.
- [X] T016 [P] Add the feature to `docs/FEATURES.md` with the `feature-documentator` skill
- [X] T017 [P] Update the sentence on CI in `CLAUDE.md` only if it names the uploaded files (it lists checks only today; leave it otherwise) Checked: it lists checks only, no change needed.
- [X] T018 Run the `definition-of-done` checklist: `./gradlew spotlessApply lintDebug testDebugUnitTest koverVerifyDebug assembleDebug`, plus `assembleRelease` without secrets

---

## Phase 6: Rollout (on the pull request)

- [ ] T019 quickstart.md scenario 1: install the signed release, sign in, open a contact. A crash is fixed in `app/proguard-rules.pro` before going on (research R11).
- [ ] T020 quickstart.md scenarios 2, 3 and 4 on a phone or emulator (API 28 and the newest)
- [ ] T021 quickstart.md scenario 5 (rerun before the secrets exist, or a fork), and the failing-build half of scenario 6 on a draft pull request, closed afterwards
- [ ] T022 quickstart.md scenarios 7 and 8 (README alone, `Build` duration within one minute of `main`)
- [ ] T023 After the merge: the half of scenario 6 that checks `main`'s run offers both files named with the merged commit, and that its debug file installs over the pull request's

---

## Dependencies & Execution Order

- **Foundational (T001–T005)** blocks both stories: T002 and T003 can be done in either order;
  T004 and T005 need T001–T003.
- **US1 (T006–T011)** needs Phase 2. T006 → T007 → T008 → T009 touch the same job in order; T010
  and T011 are independent of them.
- **US2 (T012–T014)** needs T008 (rename step) and T009 (upload order); T014 needs T010.
- **Polish**: T015 can happen at any time; it gates T019, T020 (in-place part) and T023.
- **Rollout** needs everything above pushed on the pull request.

### Parallel Opportunities

```text
Phase 2:  T003 alongside T001/T002 (different files)
US1:      T010 (README) and T011 (skill) alongside T006–T009 (ci.yml)
US2:      T014 (README) alongside T012–T013 (ci.yml)
Polish:   T016, T017 alongside each other
```

## Implementation Strategy

- **MVP = Phase 2 + US1**: every run offers a named, unzipped debug file, documented. Without the
  secrets it already beats today's `app-debug` zip. With them, it also updates in place.
- **Then US2**: two steps in `ci.yml` and a README paragraph. Release files appear as soon as the
  maintainer adds the secrets (T015).
- One pull request carries both stories. Rollout runs on that pull request, release first (T019):
  it is the only part never run on a phone before.
