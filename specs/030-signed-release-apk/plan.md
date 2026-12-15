# Implementation Plan: Signed App File for Releases

**Branch**: `2026-12-15-signed-release-apk` | **Date**: 2026-12-15 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `specs/030-signed-release-apk/spec.md`

## Summary

Every release offers one signed app file on its page, `v0.1.0` included, and each version updates the
previous one. Publishing stays one action, and a release whose file cannot be built or signed is not
published.

Technically: the release workflow becomes three jobs. The first asks the release tool for the next
version without publishing. The second builds and signs the app with a new release key, and checks its
version and signer; it is the only one that can read the key. The third publishes as today, with the
file. An optional `tag` input adds the file to a release that has none. No Kotlin source, no app
dependency.

## Technical Context

**Language/Version**: YAML (GitHub Actions), JSON (`.releaserc`), Bash. No Kotlin source is written.

**Primary Dependencies**: existing semantic-release 26 with its `exec`, `git` and `github` plugins,
existing AGP signing variables, `gh`, `jq` and `apksigner` from the runner, and the artifact actions CI
already uses. Nothing new.

**Storage**: the file on the GitHub release, the key in environment secrets
([data-model.md](data-model.md))

**Testing**: no JVM test applies (no Kotlin logic). The script is run locally with throwaway keys, the
rest on real runs and phones ([quickstart.md](quickstart.md)).

**Target Platform**: GitHub Actions (`ubuntu-latest`) and Android 9 (API 28) or newer phones

**Project Type**: mobile-app (single `app` module); this feature touches its release and docs

**Performance Goals**: under 20 minutes from the action to the downloadable file (SC-006, research R10)

**Constraints**: nothing is pushed before the file is signed and checked (R1, R2); the key is readable
by the `build` job on `main` only (R1, R6) and never in logs; `v0.1.0` is built from its own code (R5); CI's files do not
change

**Scale/Scope**: 1 workflow of 3 jobs, 1 settings file, 2 scripts (about 10 and 40 lines), 1 comment and
1 name in the build script, README; 1 environment, 4 secrets and 2 environment rules set by a maintainer

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-checked after Phase 1 design.*

| Principle | Check | Status |
|---|---|---|
| Product context | The app's behaviour and the Monica API are untouched. | ✅ |
| I. Simplicity | No new tool or workflow. Three jobs instead of one, for the key's safety: see Complexity Tracking. The signing variables are reused (R3). | ✅ |
| II. Android practices | Signing stays AGP's documented signing config. | ✅ |
| III. Unit tested | No ViewModel, repository or Kotlin logic. See Complexity Tracking. | ⚠️ justified |
| IV. No UI tests | No screen. | n/a |
| V. Native only | Unchanged. | n/a |
| VI. Multilingual | No text in the app. | n/a |
| VII. Accessible | No screen. | n/a |
| VIII. Offline | No screen. | n/a |
| Tech standards | No key in the repository: secrets only, public fingerprint in the README. Actions stay pinned by commit. | ✅ |
| Workflow & gates | CI is unchanged. README updated (FR-010 to FR-012). | ✅ |

Re-check after design: unchanged.

## Design

### `tools/release/set-version.sh` (new)

Refuses anything but `X.Y.Z`, then the `sed` now in `.releaserc`, unchanged.

### `tools/release/build-apk.sh` (new)

`set -euo pipefail`, with the licence notice. Behaviour and messages: [contract](contracts/release-apk.md).

1. List the empty `ANDROID_RELEASE_*` variables; fail if any.
2. Decode the keystore into `$RUNNER_TEMP/release.jks`, removed when the script exits. Export the
   `MONICA_SIGNING_*` variables.
3. `./gradlew assembleRelease --no-configuration-cache` in the current folder. Not `assembleDebug`: the
   signing config applies to both kinds.
4. Check `app-release.apk` exists, then `.elements[0].versionName` of `output-metadata.json`.
5. `apksigner verify --print-certs`, from the newest `$ANDROID_HOME/build-tools`. Extract the SHA-256,
   fail if it is empty (an empty search matches any file), then look for it in the README beside the
   script.
6. Rename to `monica-<version>.apk`.

### `.releaserc`

- `prepareCmd`: `tools/release/set-version.sh ${nextRelease.version} && test -f
  release-apk/monica-${nextRelease.version}.apk`. `exec` stays before `@semantic-release/git` (R2).
- `@semantic-release/github` gets `assets: ["release-apk/monica-*.apk"]`.

### `.github/workflows/release.yml`

`workflow_dispatch` gets the optional input `tag`: "Leave empty to release. An existing tag adds the app
file to its release."

**`version`**, `if: inputs.tag == ''`, environment `android-release`: today's steps, with
`dry_run: true`. Output: `new_release_version`.

**`build`**, needs `version`, environment `android-signing`, `contents: read`, 20 minutes:

1. `if: !cancelled() && (inputs.tag != '' || needs.version.outputs.version != '')`: `version` is skipped
   when a tag is given, which would otherwise skip this job too.
2. Checkout with all tags, `./.github/actions/setup`.
3. Without a tag: `set-version.sh`, then `build-apk.sh`, in the checkout. With a tag: `git worktree add`
   of `refs/tags/$TAG` under `$RUNNER_TEMP`, and from there `main`'s `build-apk.sh` with `${TAG#v}`.
   A tag whose commit is not on `main` is refused (R5). The version and the tag come through `env`. Only the step that runs `build-apk.sh` gets the secrets.
4. Upload the file as the artifact `release-apk`, `retention-days: 1`, `if-no-files-found: error`.

**`publish`**, needs `build`, `if: !cancelled() && needs.build.result == 'success'`, environment
`android-release`:

1. App token, checkout, download `release-apk` into `release-apk/`.
2. Without a tag: today's semantic-release step, then a step that fails with "main changed during the
   release: run it again" unless `new_release_published` is `true` (R2).
3. With a tag: `gh release upload` without `--clobber`, then publish the release only if it is a draft
   (R5).

### `app/build.gradle.kts`

- The comment says the variables also sign releases; `testing` and `testingSigning` become neutral
  names. No behaviour change.

### Documentation

- `README.md`, "Releases": where the file is, how to install and update, when to uninstall first (a CI
  release build was installed), the fingerprint and how to check it, the `tag` input, and "Release key
  setup" (environments, creation, backup, secrets, leak or loss).
- `README.md`, "Ready-made app files": point people who only want the app to the releases page.
- `docs/FEATURES.md`: one entry (`feature-documentator` skill).
- No store changelog: the app itself does not change.

### Requirement coverage

| Requirement | Met by |
|---|---|
| FR-001 | `assets`, and the `tag` input for `v0.1.0` |
| FR-002 | `assembleRelease`; built from the commit and version being released, or from the tag (R1, R5) |
| FR-003 | version check and file name (R2) |
| FR-004 | one file with every processor kind, `minSdk` 28; quickstart 2 |
| FR-005 | one key, rising `versionCode` (R7); quickstart 4 |
| FR-006 | fingerprint check (R4) |
| FR-007 | separate job and environment, limited to `main` (R1, R6); quickstart 3 |
| FR-008 | secrets through `env`, keystore in `$RUNNER_TEMP`, no configuration cache (R3) |
| FR-009 | build in a job before the first push, checks with named causes, guard on an empty publication (R1, R2) |
| FR-010 to FR-012 | README |
| FR-013 | `tag` input (R5) |

### Outside the repository

A maintainer does the setup at the top of [quickstart.md](quickstart.md). The key must exist before the
pull request is finished, because the README needs its fingerprint. If it is merged without, releases
fail with a clear message until it is there. After the merge: run the workflow for `v0.1.0`.

## Project Structure

### Documentation (this feature)

```text
specs/030-signed-release-apk/
├── plan.md
├── research.md
├── data-model.md
├── quickstart.md
├── contracts/
│   └── release-apk.md
└── tasks.md             # /speckit-tasks, not created here
```

### Source Code (repository root)

```text
tools/release/set-version.sh    # new: the version, for both jobs
tools/release/build-apk.sh      # new: build, sign, check, name
.releaserc                      # call set-version.sh, require and attach the file
.github/workflows/release.yml   # three jobs, tag input
app/build.gradle.kts            # comment and neutral names only
app/proguard-rules.pro          # only if quickstart 2 finds a crash
README.md                       # releases, fingerprint, key setup
docs/FEATURES.md                # feature entry
```

**Structure Decision**: no source tree change. `app/src` is not touched.

## Complexity Tracking

| Violation | Why Needed | Simpler Alternative Rejected Because |
|-----------|------------|-------------------------------------|
| No unit test tasks per user story (Development Workflow) | The feature adds no Kotlin: no class to test. | Tests of the YAML would test GitHub and semantic-release. The script's failures are run by hand with throwaway keys (quickstart 1), as in `specs/022-apk-artifact`. |
| Three release jobs instead of one (Principle I) | The release key must not be readable by the npm packages that publish (FR-007, decided on 2026-12-15): once stolen, it cannot be revoked without everybody uninstalling. | Building inside semantic-release is one job and one script less, but runs those packages beside the key. |
