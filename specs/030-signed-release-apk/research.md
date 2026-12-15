# Research: Signed App File for Releases

Every decision below was checked on 2026-12-15 against the repository, its public GitHub settings and
the source code of the release tools it uses.

## R1. Three jobs: version, build, publish

- **Decision**: `release.yml` runs three jobs in a row.
  1. **version**: semantic-release in dry run gives the next version. Nothing is pushed.
  2. **build**: writes that version into `app/build.gradle.kts`, builds, signs and checks the app, and
     hands the file over as a workflow artifact. The only job that can read the release key.
  3. **publish**: semantic-release for real. It writes the same version, pushes the commit and the tag,
     and publishes the release with the file.
- **Rationale**: the first push happens in the last job, so a build or signature that fails leaves
  nothing behind (FR-009). The key never shares a machine with semantic-release and its npm plugins
  (FR-007, clarified on 2026-12-15). A stolen token can be revoked; a stolen signing key would force
  everybody to uninstall.
- **Checked in the sources**: a dry run returns the next version and the action sets
  `new_release_version` from it (`semantic-release-action` v8.1.4, `windUpJob.task.js`); with nothing
  to release the output stays empty, so the next jobs are skipped and the run is green. A dry run still
  needs a token that can push.
- **Same code**: both jobs check out the commit the run started on and apply the same version script,
  so the file is built from what the tag will name (FR-002).
- **Alternatives considered**: building inside semantic-release's prepare step (one job, but the npm
  packages run beside the key: first proposed, then rejected); building from the tag after the release
  (a failure leaves a published release without its file).

## R2. Nothing is published without the file

- **Decision**: two scripts and two guards.
  - `tools/release/set-version.sh <version>` holds the `sed` now in `.releaserc`. Both jobs call it.
  - `tools/release/build-apk.sh <version>` builds, signs and checks. It fails, each time with its own
    message, unless: the four secrets are set (it names the missing ones); the build produced
    `app-release.apk`; `versionName` in `output-metadata.json` is the version asked for; the signer is
    the one published in `README.md` (R4).
  - In `publish`, the `prepareCmd` of `@semantic-release/exec` checks that the file named after
    `${nextRelease.version}` is there. `exec` comes before `@semantic-release/git`, which makes the
    first push.
  - A last step of `publish` fails the run when semantic-release published nothing.
- **Rationale**:
  - `@semantic-release/github` only logs "cannot be read, and will be ignored" for a missing file, and
    publishes without it (`lib/publish.js`). Without a key, `assembleRelease` succeeds and writes
    `app-release-unsigned.apk` (specs/022, R2).
  - When `main` moved since the run started, semantic-release logs that the branch is behind, publishes
    nothing and **succeeds** (`@semantic-release/core`, `isBranchUpToDate`). The build job makes that
    window longer. Without the last step, a maintainer would see a green run and no release.
- **Alternatives considered**: handing the modified `build.gradle.kts` from `build` to `publish` (the
  published source would then come from a file, not from the checked-out commit).

## R3. A release key of its own, read as the testing key is

- **Decision**: a new keystore held in four secrets of a new environment, `android-signing` (R6):
  `ANDROID_RELEASE_KEYSTORE` (base64), `ANDROID_RELEASE_KEYSTORE_PASSWORD`, `ANDROID_RELEASE_KEY_ALIAS`,
  `ANDROID_RELEASE_KEY_PASSWORD`. The script writes the keystore under `$RUNNER_TEMP` and passes it to
  Gradle through the existing `MONICA_SIGNING_*` variables. `app/build.gradle.kts` does not change,
  except for its comment and the name `testing`, which become neutral.
- **Rationale**: specs/022 FR-008 forbids the testing key here. The variables only say "sign with
  this", so a second set would duplicate the block. The code tagged `v0.1.0` already reads them, so it
  can be signed without being touched (R5). The build runs with `--no-configuration-cache`, so that
  Gradle does not write the passwords to disk.
- **Alias**: `monica-android`. GitHub and semantic-release replace secret values in the logs; an alias
  such as `release` would hide that word everywhere.
- **Alternatives considered**: signing with `apksigner` after the build (a second way to sign, beside
  the one that exists).

## R4. The public fingerprint lives in `README.md`, and only there

- **Decision**: the README gives the SHA-256 digest of the certificate as `apksigner` prints it
  (64 lowercase hexadecimal characters). The script compares the built file with it.
- **Rationale**: it is the only check that catches a valid but wrong key, such as the testing one
  (story 3, scenario 2). With one copy, what people compare with (FR-012) and what the release enforces
  cannot differ.
- **Checked locally**: a release build signed with a throwaway key prints
  `Signer #1 certificate SHA-256 digest: <64 hex>`, and another key prints another digest. The file has
  a v3 signature only (minSdk 28), so `keytool -printcert -jarfile` cannot read it: the documentation
  gives `apksigner verify --print-certs`. `apksigner` is not on the `PATH`: it is in
  `$ANDROID_HOME/build-tools/<version>/`.
- **Consequence**: the key exists before the fingerprint. Until it is written in the README, a release
  fails and says so.

## R5. One more input completes a release that has no file

- **Decision**: `release.yml` gets an optional input, `tag`. Empty, it releases as today. With a tag, it
  skips `version`; `build` checks out that tag in a separate folder and runs the same script there;
  `publish` attaches the file with `gh release upload` instead of running semantic-release. If the
  release is still a draft, it is then published.
- **Rationale**: it serves both `v0.1.0` and a failed upload (FR-013). Once a tag is pushed, running the
  release again finds nothing new and does nothing. With a file to attach, the GitHub plugin creates a
  draft, uploads, then publishes: a failed upload leaves a tag and a draft.
  - `gh release upload` refuses a file name that exists unless given `--clobber`, which is the
    "not replaced" edge case.
  - The script comes from `main`, the source from the tag: `v0.1.0` has no script, but has the
    signing variables, `versionName` 0.1.0 and `versionCode` 1.
  - A release that is not a draft is not edited: editing could mark an older version as the latest.
- **Only tags of `main`**: the `build` job refuses a tag whose commit is not on `main`. Otherwise anybody
  who can push a tag could have unreviewed code built beside the key, around the limit of R6.
- **Left by hand**: if GitHub failed before creating even the draft, a maintainer creates the release
  from the tag on the releases page, then uses the input.
- **Alternatives considered**: a separate workflow (it repeats the token, setup and secrets);
  signing `v0.1.0` on a maintainer's machine (no help for a failed upload, and FR-008 is harder to keep).

## R6. Two environments, both limited to `main`

- **Finding**: the `android-release` environment has no protection today (`protection_rules: []`,
  `deployment_branch_policy: null`). Any workflow pushed on any branch of the repository can name it and
  read its secrets.
- **Decision**: the key goes in a new environment, `android-signing`, that only the `build` job names.
  `version` and `publish` keep `android-release`. A maintainer limits both to `main`, the new one
  **before** adding the key (FR-007).
- **Rationale**: a separate environment makes the split of R1 hold even if a later change to the other
  jobs is careless. `android-release` needs the same limit: its token can push to `main`, where the
  build reads its code.

## R7. Updates between releases

- **Decision**: nothing to add.
- **Rationale**: the `versionCode` is the number of `v*` tags before the release: 1 for `v0.1.0`, 2 for
  the next. Same key, higher code: Android updates in place (FR-005). `versionCode` is the same when a
  failed run is started again, since no tag was pushed.

## R8. What the split does not cover

- **Gradle**: the build's own plugins and dependencies run beside the key. That cannot be avoided: they
  make the file.
- **The release token**: a compromised npm package could still push to `main` with it, and the next
  release would build that code. It would leave a visible commit, and the token cannot change
  workflows (it has no `workflows` permission).
- **The handed-over file**: `publish` could replace it with another one, but not sign it. Android would
  refuse it as an update, and the fingerprint would differ.
- **The version**: `build` takes it from a job that runs npm packages, so `set-version.sh` accepts only
  `X.Y.Z`, and the workflow passes it through the environment, never inside a command.

## R9. Risks to check on the first real run

- The version commit and its push to `main` have never run: `v0.1.0` changed nothing in
  `app/build.gradle.kts`, so its tag sits on an ordinary commit. The next release is the first to push.
- `app/proguard-rules.pro` has no rule of ours. Whether the optimised build was ever opened on a phone
  is not recorded (specs/022, R11). The first quickstart scenario signs in and opens a contact with it.

## R10. Time

- The whole CI took about 3 to 8 minutes in its last runs, and the last release about 2. One more dry
  run and one release build stay under the 20 minutes of SC-006. Limits: 10 minutes for `version` and
  `publish`, 20 for `build`.
