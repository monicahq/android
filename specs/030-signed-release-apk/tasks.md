---
description: "Task list for the signed app file of releases"
---

# Tasks: Signed App File for Releases

**Input**: Design documents from `specs/030-signed-release-apk/`

**Prerequisites**: plan.md, spec.md, research.md, data-model.md, contracts/release-apk.md, quickstart.md

**Tests**: No JVM test to write: the feature adds no Kotlin (plan.md, Complexity Tracking). The scripts
are run locally with throwaway keys (T006, T013). The rest is checked on real runs and phones with
quickstart.md, in the Rollout phase.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies on incomplete tasks)
- **[Story]**: Which user story the task belongs to (US1 to US4)
- **(maintainer)**: needs access to the repository's settings, or a phone; nobody else can do it

---

## Phase 1: Setup

**Purpose**: the release key, which only a maintainer can create. The code of the next phases does not
wait for it; T008 and the Rollout do.

- [X] T001 (maintainer) In the repository's GitHub settings, create the `android-signing` environment and limit it and `android-release` to the `main` branch, as in `specs/030-signed-release-apk/quickstart.md` setup step 1 (research R6). Do it before T002.
- [ ] T002 (maintainer) Create the release key, back it up outside GitHub, and add the four `ANDROID_RELEASE_*` secrets to the `android-signing` environment, as in `specs/030-signed-release-apk/quickstart.md` setup steps 2 to 4 (research R3). Keep the public fingerprint for T008.

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: the script that builds, signs and checks a file. Every story relies on it.

- [X] T003 [P] In `app/build.gradle.kts`, rename the `testing` signing config and `testingSigning` to neutral names (`ci`, `ciSigning`), and make the comment say that the variables carry the testing key in CI and the release key in releases (research R3). No behaviour change.
- [X] T004 [P] In the "Releases" section of `README.md`, add the line that holds the release key's SHA-256, 64 lowercase hexadecimal characters without colons, with a visible placeholder that is not 64 hexadecimal characters until T008 (research R4; data-model.md `Release key.Certificate fingerprint`)
- [X] T005 Create `tools/release/build-apk.sh`, executable, with the SPDX licence notice and the six steps of plan.md "`tools/release/build-apk.sh`": inputs, output and one message per failure as in contracts/release-apk.md (research R2, R3, R4; data-model.md `Release app file.Name`, `Release app file.versionName`, `Release app file.Signer`). Fail on an empty fingerprint before searching for it in the README, find the README from the script's own folder, and remove the decoded keystore on exit.
- [X] T006 Run the `build-apk.sh` table of `specs/030-signed-release-apk/quickstart.md` scenario 1 with two throwaway keystores under `$TMPDIR` and the first one's fingerprint put in `README.md` for the test: every row gives its expected result and no secret is printed. Then delete the keystores and restore `README.md`. `git diff` shows no leftover.

**Checkpoint**: one command turns a source folder and a key into a checked `monica-<version>.apk`.

---

## Phase 3: User Story 1 - Install a published version (Priority: P1) 🎯 MVP

**Goal**: a published release can be given its signed file, starting with `v0.1.0`, and people know
where to find it.

**Independent Test**: quickstart.md scenario 2 (after the merge, T019).

- [X] T007 [US1] In `.github/workflows/release.yml`, add the optional `tag` input and the `build` job for a given tag: environment `android-signing`, `permissions: contents: read`, 20 minutes, checkout with all tags and `persist-credentials: false`, `./.github/actions/setup`, refusal of a tag that is not on `main` (research R5), `git worktree add` of `refs/tags/$TAG` under `$RUNNER_TEMP`, then `main`'s `tools/release/build-apk.sh` from that folder with `${TAG#v}`, then the upload of the artifact `release-apk` with `retention-days: 1` and `if-no-files-found: error` (plan.md "`release.yml`", `build`; research R5). The tag goes through `env`, never inside `run`; only the step that runs the script gets the secrets. Reuse the action pins of `.github/workflows/ci.yml`.
- [X] T008 [US1] Replace the placeholder of T004 in `README.md` with the fingerprint of T002. Until then every release fails with the fingerprint message, which is expected.
- [X] T009 [US1] In `.github/workflows/release.yml`, add the `publish` job for a given tag: `needs: build`, `if: ${{ !cancelled() && needs.build.result == 'success' }}`, environment `android-release`, the existing app token step, the download of `release-apk` into `release-apk/`, then `gh release upload "$TAG"` without `--clobber`, and `gh release edit --draft=false` only when the release is a draft (research R5; contracts/release-apk.md "Outcomes"). The job has its own `permissions` and never names an `ANDROID_RELEASE_*` secret.
- [X] T010 [P] [US1] In `README.md`, "Releases": say where a release's file is, that no account is needed, how to install it (Android's permission to install from the browser, Android 9 or newer), and how a maintainer adds a file to a release that has none with the `tag` input, including when GitHub created no draft at all (research R5). In "Ready-made app files", send people who only want the app to the releases page (FR-011).

**Checkpoint**: the workflow can complete `v0.1.0`. Publishing a new version still works as before.

---

## Phase 4: User Story 2 - Update to a newer version without losing anything (Priority: P1)

**Goal**: each version installs over the previous one. The guarantees come from T005 (one key) and T012
(rising internal number); this phase tells people about them.

**Independent Test**: quickstart.md scenario 4, its phone steps (after the merge, T021). It needs two
releases with a file: `v0.1.0` from story 1 and the next one from story 3.

- [X] T011 [US2] In `README.md`, "Releases": say that a newer file installs over the older one and keeps the sign-in and settings, that Android refuses an older file, that the release build of the project's checks must be uninstalled first because it is signed with another key, and that Monica Debug sits beside it (spec.md Edge Cases; FR-005, FR-011)

**Checkpoint**: people know what to expect from an update.

---

## Phase 5: User Story 3 - Publish a release with its file (Priority: P2)

**Goal**: the usual single action publishes the next version with its file, or publishes nothing.

**Independent Test**: quickstart.md scenarios 4 (first two points), 5 and 6 (after the merge, T021 to
T023).

- [X] T012 [US3] Create `tools/release/set-version.sh`, executable, with the SPDX licence notice: refuse anything but `X.Y.Z`, then run the `sed` now in `.releaserc`, unchanged, on `app/build.gradle.kts` (contracts/release-apk.md; research R2, R7, R8; data-model.md `Release app file.versionCode`)
- [X] T013 [US3] Run the `set-version.sh` checks of `specs/030-signed-release-apk/quickstart.md` scenario 1, then restore `app/build.gradle.kts`
- [X] T014 [US3] In `.releaserc`, set `prepareCmd` to `tools/release/set-version.sh ${nextRelease.version} && test -f release-apk/monica-${nextRelease.version}.apk`, keep `@semantic-release/exec` before `@semantic-release/git`, and give `@semantic-release/github` the `assets` `release-apk/monica-*.apk` (plan.md "`.releaserc`"; research R2)
- [X] T015 [US3] In `.github/workflows/release.yml`, add the `version` job (`if: inputs.tag == ''`, environment `android-release`, today's steps with `dry_run: true`, output `new_release_version`), make `build` need it with the condition of plan.md and run `set-version.sh` then `build-apk.sh` in the checkout when no tag is given, and give `publish` the real semantic-release step when no tag is given, followed by a step that fails with "main changed during the release: run it again" unless `new_release_published` is `true` (research R1, R2; contracts/release-apk.md "Jobs"). The version goes through `env`. Update the comment at the top of the file.
- [X] T016 [US3] In `README.md`, "Releases", update how a release is made (three jobs, what each failure leaves behind, what to do) and add "Release key setup": the two environments, creating the key, the backup, the four secrets, what to do if the key leaks or is lost (contracts/release-apk.md "Outcomes"; quickstart.md setup; FR-010)

**Checkpoint**: the workflow is complete.

---

## Phase 6: User Story 4 - Check that a file is genuine (Priority: P3)

**Goal**: anybody can compare a file with the project's public fingerprint.

**Independent Test**: quickstart.md scenario 2, third point, with a release's file and with a file from
the checks.

- [X] T017 [US4] In `README.md`, beside the fingerprint, explain how to check a file: `apksigner verify --print-certs <file>`, where `apksigner` is in the Android SDK, and that the SHA-256 must be the one given (research R4: `keytool` cannot read these files; FR-012)

**Checkpoint**: all the stories are written.

---

## Phase 7: Before the pull request

- [X] T018 Check the whole change: `.github/workflows/release.yml` parses as YAML and names `ANDROID_RELEASE_*` in the `build` job only; `.releaserc` parses as JSON; `bash -n` passes on both files of `tools/release/`; add the entry of `docs/FEATURES.md` with the `feature-documentator` skill; follow the `definition-of-done` skill. No store changelog: the app does not change (plan.md "Documentation").

---

## Phase 8: Rollout (after the merge, on `main`)

Each task reports its result in the pull request. A failure is fixed in a new pull request.

- [ ] T019 (maintainer) Run quickstart.md scenario 2 of `specs/030-signed-release-apk/quickstart.md`: give `v0.1.0` its file, download it without an account, check its fingerprint, install it, sign in and open a contact on Android 9 and on a recent version. A crash is fixed in `app/proguard-rules.pro` (research R9).
- [ ] T020 (maintainer) Run scenario 3 of `specs/030-signed-release-apk/quickstart.md`: a job on another branch is refused both environments
- [ ] T021 (maintainer) When there is something to release, run scenario 4 of `specs/030-signed-release-apk/quickstart.md`: publish the next version, then update the phone of T019 in place
- [ ] T022 (maintainer) Run scenario 5 of `specs/030-signed-release-apk/quickstart.md`: nothing to release
- [ ] T023 (maintainer) Run scenario 6 of `specs/030-signed-release-apk/quickstart.md` on a fork, or write in the pull request that it was not run

---

## Dependencies & Execution Order

- **T001 → T002 → T008**: the key, then its fingerprint. They can happen while the code is written.
- **T004 → T005 → T006**: the script reads the README line, then is tested. They block the stories.
- **US1**: T007 → T009, both in `release.yml`. T008 needs T002 and T004.
- **US2**: T011 only needs US1's section of the README. Its check needs US3.
- **US3**: T012 → T013, T014 → T015. T015 builds on the jobs of T007 and T009.
- **US4**: T017 needs T004.
- **T018** needs everything except T001, T002 and T008. **T019 to T023** need the merge, the key and T008;
  T021 needs T019, and T022 needs T021.

`README.md` is touched by T004, T008, T010, T011, T016 and T017: one at a time.

### Parallel opportunities

- T001 and T002 (maintainer) beside all the code.
- T003 and T004.
- T010 beside T007 and T009 (README and workflow).

```text
Maintainer: T001, T002
Code:       T003 and T004 together, then T005, T006
Story 1:    T007, T009 in release.yml, with T010 in README.md
```

## Implementation Strategy

1. **MVP**: phases 2 and 3. Once merged with the key in place, `v0.1.0` can be installed by anybody.
2. **Then** stories 2, 3 and 4. Between the MVP and story 3, a new release would still come out without
   its file, so one pull request for phases 2 to 7 is simpler, with one commit per story.
3. **Rollout** in order: `v0.1.0` first, since it proves the key, the script and the app on a phone
   before a new version is published.
