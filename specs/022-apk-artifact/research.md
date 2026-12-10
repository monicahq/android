# Research: APK Artifact

Every decision below was checked against the repository, the Monica server and the documentation of
the actions used, on 2026-12-09.

## R1. One testing keystore signs both kinds

- **Decision**: a single testing keystore, held in four repository secrets, signs the debug file and
  the release file of every run that can read secrets. Without them, the debug file falls back to
  the runner's throwaway debug key and the release file stays unsigned.
- **Rationale**: side by side (FR-009) needs two application ids, not two keys. A stable key is
  what makes a debug file update the previous one in place. One key halves the secrets a maintainer
  creates and rotates. The spec's "debug key" is therefore the same testing key (spec Key Entities).
  It is never used to publish (FR-008).
- **Alternatives considered**: a separate debug keystore (twice the secrets, no gain); committing a
  debug keystore to the repository, as some projects do (forbidden by the constitution's security
  standard, and anyone could then sign an update of the debug app).

## R2. Gradle reads the key from the environment, and only if it is there

- **Decision**: `app/build.gradle.kts` reads four environment variables, `MONICA_SIGNING_STORE_FILE`,
  `MONICA_SIGNING_STORE_PASSWORD`, `MONICA_SIGNING_KEY_ALIAS` and `MONICA_SIGNING_KEY_PASSWORD`. When
  all four are set, one `testing` signing config is created and given to both build types. When any
  is missing, nothing changes: debug keeps the default debug key, release has no signing config.
- **Rationale**: the release build must stay green without secrets: on forks, on Dependabot and on a
  developer's machine. The constitution requires the debug and release builds in CI. With no signing
  config, `assembleRelease` still succeeds and writes `app-release-unsigned.apk`, which is not
  uploaded.
- **Alternatives considered**: Gradle properties (`-P...` on the command line, which risks the
  values showing in logs and scans); `keystore.properties` written by CI (one more file to create and
  clean, for no gain).

## R3. The keystore file lives in the runner's temporary folder

- **Decision**: one step decodes the base64 secret into `$RUNNER_TEMP/testing.jks`, only when the
  secret is not empty. The four secrets are passed as environment variables to that step and to the
  Gradle step, never written into a command line.
- **Rationale**: GitHub masks secret values in logs (FR-008). `$RUNNER_TEMP` is emptied at the end of
  every job, and is outside the checkout, so `upload-artifact` can never pick the file up.
- **Alternatives considered**: decoding into the checkout (one wrong path glob away from uploading
  the key).

## R4. Runs without secrets skip quietly

- **Decision**: the same pattern as `specs/004-sonarqube-analysis` research R9. A job-level variable
  says whether the keystore secret is set, and the signing and release upload steps test it with a
  step-level `if:`. They never test the job.
- **Rationale**: forks and Dependabot get empty secrets. The `Build` job must still run, pass and
  upload the debug file (FR-007, SC-005). `Build` is a required check of the `main` ruleset (checked
  with `gh api`: Format, Lint, Unit tests, Build, Instrumented tests), so the job keeps its name and
  must always report.

## R5. The commit in the name is the pull request's last push

- **Decision**: the short commit is the first 7 characters of
  `github.event.pull_request.head.sha || github.sha`.
- **Rationale**: on `pull_request` events, `github.sha` is the merge commit GitHub creates with
  `main`, which no person has seen. The spec promises the commit of the last push (Story 1,
  acceptance 3). The file is still built from the merge with `main`, like every other check of the
  pull request: the documentation says so.

## R6. The version comes from the build's own metadata

- **Decision**: read `versionName` from `app/build/outputs/apk/<kind>/output-metadata.json`
  (`.elements[0].versionName`) with `jq`, which the Ubuntu runners include.
- **Rationale**: the file is written by the Android Gradle Plugin next to the APK (checked locally:
  `"versionName": "0.1.0"`). It is the version the APK carries, so the name can never disagree with
  it, unlike parsing `build.gradle.kts`.

## R7. One bare APK per kind, named after its version and commit

- **Decision**: rename each APK to `monica-<version>-<commit>-<kind>.apk` (for example
  `monica-0.1.0-ab12cd3-debug.apk`) and upload it with `actions/upload-artifact` (already pinned at
  v7.0.2) and `archive: false`. Uploads use `if-no-files-found: error`.
- **Rationale**: `archive: false` uploads a single file as is, under its own file name, which becomes
  the artifact's name (upload-artifact v7 README). The tester downloads an `.apk` that the phone
  opens directly, not a zip to extract first (SC-002). The run's summary page lists both files by name
  (FR-004, SC-001, three clicks: Checks, the run, the file). `error` makes a missing file fail the
  job, rather than letting a run pretend it offered one.
- **Alternatives considered**: the current zipped `app-debug` (the name carries nothing, and phones
  do not install from a zip).

## R8. Debug and release side by side

- **Decision**: the debug build type gets `applicationIdSuffix = ".debug"`. Its launcher name comes
  from `app/src/debug/res/values/strings.xml`, overriding `app_name` with `Monica Debug`.
- **Rationale**: two different application ids are what Android needs to install both (FR-009).
  The FileProvider authority is already `${applicationId}.files`, and the code reads it through
  `context.packageName`, so it follows. `app_name` is `translatable="false"`, so no French file is
  needed (Principle VI).
- **Impact on developers**: a debug build installed by hand becomes a separate app from the one
  installed before this change. Commands that name the package change too: the `take-screenshot`
  skill starts `com.monicahq.android/.MainActivity`, which becomes
  `com.monicahq.android.debug/com.monicahq.android.MainActivity`.

## R9. Signing in with both apps installed

- **Decision**: both apps keep the one return address `com.monicahq.android:/oauth/callback`.
- **Rationale**: it is the only one the Monica server accepts: the first-party mobile client is
  provisioned with `redirect_uris` `com.monicahq.android:/oauth/callback` and the iOS one
  (`database/migrations/2026_11_27_000000_let_the_ios_app_sign_in.php` in the Monica repository). A
  debug-only address could not sign in to any instance until the server accepts it. The constitution
  puts server changes first, which is out of this feature's scope.
- **Consequence**: with both apps on the phone, Android asks which app should open the return
  address at the end of a sign-in. If the tester picks the other app, `SignInManager.complete` finds
  no sign-in in progress there and returns `Ignored`, so nothing is changed in that app. The sign-in
  in the first app does not finish and is started again. This is a new edge case of the spec. The
  documentation says to pick the app that started the sign-in.
- **Alternatives considered**: a `${applicationId}` scheme (needs a server change first); dropping
  side by side (clarified against).

## R10. An older file over a newer one

- **Decision**: no change to the app.
- **Rationale**: `versionCode` stays 1, so Android never refuses a file as older. What differs between
  builds is the offline copy's schema (`OfflineDatabase` version 5, with auto-migrations).
  `RoomOfflineCopy.openExistingLocked` already treats a database it cannot open (including Room's
  refusal to downgrade) as no copy, and makes a new one. The sign-in lives in DataStore
  (`AuthStore`), outside that database, so it is kept. The tester sees the copy filled again from
  the instance. The spec's "lower version" edge case is rewritten to match.

## R11. The release build has never run on a phone

- **Risk**: nothing in the repository shows the minified release starting. R8 rules for
  kotlinx.serialization, Room and SQLCipher may be missing, and FR-003 makes a crash at launch a
  failure of this feature.
- **Decision**: the first quickstart scenario installs the signed release, signs in and opens a
  contact. A crash found there is fixed in `proguard-rules.pro` within this feature.

## R12. Cost in time

- **Decision**: nothing to optimise.
- **Rationale**: the `Build` job already compiles both kinds. The feature adds one decode step, two
  renames and two uploads of a few megabytes, well under the minute of FR-010 and SC-004.

## R13. Keeping period

- **Decision**: no `retention-days`. The repository default applies (90 days at most).
- **Rationale**: the spec's assumption. The documentation says the files expire, and how to build
  one by hand (`./gradlew assembleDebug`).

## R14. What a maintainer does outside the repository

1. Create the testing keystore, once, on their own machine:
   `keytool -genkeypair -v -keystore testing.jks -alias testing -keyalg RSA -keysize 4096 -validity 10000`.
2. Add four repository secrets (Settings → Secrets and variables → Actions):
   `ANDROID_TESTING_KEYSTORE` (the file in base64: `base64 -w0 testing.jks`),
   `ANDROID_TESTING_KEYSTORE_PASSWORD`, `ANDROID_TESTING_KEY_ALIAS`, `ANDROID_TESTING_KEY_PASSWORD`.
3. Delete the local `testing.jks`, or keep it outside any repository. Losing it only means creating a
   new one (spec Assumptions).

Until step 2 is done, every run behaves like a fork's: a debug file signed with a throwaway key, and
no release file. Nothing fails.
