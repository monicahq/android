# Monica for Android

The Android version of [Monica](https://github.com/monicahq/monica), the open source personal CRM.
It aims to offer every feature of the web app, plus what only makes sense on a phone, and talks to
any Monica instance through its public API. Written in Kotlin with Jetpack Compose.

## Requirements

- JDK 21 (pinned in `mise.toml`, run `mise install`)
- Android SDK with platform `android-37.2` (Android Studio, or the command-line tools in `~/Android/Sdk`)

## Common commands

```sh
./gradlew assembleDebug              # build the debug APK
./gradlew installDebug               # install on a connected device or emulator
./gradlew testDebugUnitTest          # unit tests
./gradlew connectedDebugAndroidTest  # Keystore and SQLCipher tests (needs a device or emulator)
./gradlew lintDebug                  # Android Lint
./gradlew spotlessApply              # format Kotlin code (ktlint)
```

## Ready-made app files

To simply use the app, take the file of the latest [release](#releases) instead. The files below are
for trying a change before it is released.

Every CI run builds the app and offers it for download, so a change can be tried on a phone
(Android 9 or newer) without building anything. From a pull request: **Checks** → the **CI** run →
its summary page, which lists the files at the bottom. For `main`, open its latest CI run in the
**Actions** tab. Downloading needs a GitHub account.

- `monica-<version>-<commit>-debug.apk`: offered by every run whose build passes.
- `monica-<version>-<commit>-release.apk`: the optimised release build, offered only by runs that
  can read the repository's secrets (not pull requests from forks or Dependabot). It is signed with
  a testing key that is never used to publish the app.

`<commit>` is the first 7 characters of the pull request's last push (or of the commit on `main`).
Like every check of a pull request, the file is built from the pull request merged into `main`. The
download is the `.apk` itself: open it on the phone, or run `adb install -r <file>`. Files are kept
for 90 days at most; after that, build one with `./gradlew assembleDebug`.

The two builds install side by side, as **Monica Debug** and **Monica**. A newer file of the same
build replaces the app and keeps its sign-in and data, even when it comes from an older commit (the
offline copy is then filled again from the instance). Uninstall first when Android refuses the
update: debug files from forks and Dependabot, and builds made on a developer's machine, are signed
with another key. With both apps installed, Android asks which one opens at the end of a sign-in:
pick the app that started it. Picking the other one changes nothing there; start the sign-in again.

### Testing key setup

A maintainer creates the testing key once, on their own machine, and keeps no copy in a repository:

```sh
keytool -genkeypair -v -keystore testing.jks -alias testing -keyalg RSA -keysize 4096 -validity 10000
base64 -w0 testing.jks   # the value of ANDROID_TESTING_KEYSTORE
```

Then, in **Settings → Secrets and variables → Actions**, add the four repository secrets
`ANDROID_TESTING_KEYSTORE`, `ANDROID_TESTING_KEYSTORE_PASSWORD`, `ANDROID_TESTING_KEY_ALIAS` and
`ANDROID_TESTING_KEY_PASSWORD`, and delete `testing.jks`. Until they exist, every run offers the
debug file only, signed with a throwaway key. Setting only some of the four makes the `Build` check
fail until the others are added. If the key leaks or is lost, create a new one: testers uninstall
once, then updates work again.

## Releases

Each version is on the [releases page](https://github.com/monicahq/android/releases) with its app
file, `monica-<version>.apk`. No GitHub account is needed. On an Android 9 or newer phone, download
the file and open it; Android asks once for the permission to install apps from the browser.

A newer file installs over the older one and keeps the sign-in and settings. Android refuses to go
back to an older version. Uninstall first if the app on the phone is the `-release.apk` of a
[CI run](#ready-made-app-files): it is signed with another key. **Monica Debug** can stay beside it.

### Check that a file is genuine

Every release is signed with the same key, whose certificate has this SHA-256 fingerprint:

```text
76af7800813a3c3dd5a7e5b4369422f8e19954ac7f1f26827c269a1773053fdf
```

To check a file, compare the `certificate SHA-256 digest` printed by `apksigner`, which is in the
`build-tools/<version>/` folder of the Android SDK:

```sh
apksigner verify --print-certs monica-<version>.apk
```

### Make a release

A release is made on demand: in **Actions → Release**, run the workflow on `main`, leaving `tag`
empty (`.github/workflows/release.yml`, settings in `.releaserc`). It runs three jobs:

1. **Next version**: from the Conventional Commits since the last tag,
   [semantic-release](https://semantic-release.gitbook.io) works out the next version. With nothing to
   release, the run stops here and is green.
2. **Build and sign**: builds that version, signs it, and checks its version and its signer against
   the fingerprint above.
3. **Publish**: commits the new `versionName` and the next `versionCode` to `app/build.gradle.kts` on
   `main`, then creates the `vX.Y.Z` tag and the GitHub release with its file.

Each tag therefore builds the version it names. The `versionCode` is the number of `v*` tags before
the release: 1 for the first one.

When a run is red:

- **in one of the first two jobs**, or with "main changed during the release": nothing was published.
  Fix the cause given, then run it again.
- **after the tag was created**: run the workflow again with that tag in `tag`. It builds the tag's
  code, adds the file to its release and publishes it. If GitHub has no release for the tag, not even a
  draft, create it from the releases page first.

The `tag` input also gives a file to an older release that has none. It never replaces a file, and
only accepts the tag of a commit on `main`.

The store's "what's new" text is not written by the workflow: each change people will notice
updates `fastlane/metadata/android/<locale>/changelogs/<versionCode>.txt` for the next release, in
English and French, 500 characters at most.

Versions are counted from the `v0.0.0` tag, set by hand on commit `fd369af`: without it the first
release would be `v1.0.0`. Until `v1.0.0` is wanted, a breaking change (`type!:`) must not reach
`main`, since it makes the next release a major one.

The `main` ruleset refuses direct pushes, so the workflow acts as a GitHub App on the ruleset's
bypass list. The app is installed on this repository with read and write access to contents,
issues and pull requests; its client ID is the repository variable `RELEASE_APP_CLIENT_ID` and its
private key the repository secret `RELEASE_APP_PRIVATE_KEY`.

### Release key setup

A maintainer does this once, in this order:

1. In **Settings → Environments**, create `android-signing`. For it and for `android-release`, set
   **Deployment branches and tags** to selected branches, `main` only. Otherwise a workflow on any
   branch could read their secrets.
2. Create the key on their own machine:

   ```sh
   keytool -genkeypair -v -keystore release.jks -alias monica-android -keyalg RSA -keysize 4096 -validity 10000
   base64 -w0 release.jks   # the value of ANDROID_RELEASE_KEYSTORE
   ```

3. Back up `release.jks` and its passwords outside GitHub, where another maintainer can reach them.
4. Add the secrets `ANDROID_RELEASE_KEYSTORE`, `ANDROID_RELEASE_KEYSTORE_PASSWORD`,
   `ANDROID_RELEASE_KEY_ALIAS` and `ANDROID_RELEASE_KEY_PASSWORD` to the `android-signing` environment,
   not to the repository.
5. Put the fingerprint in [Check that a file is genuine](#check-that-a-file-is-genuine): the
   64 characters printed by the command below. Until then every release stops before publishing.

   ```sh
   keytool -exportcert -keystore release.jks -alias monica-android | sha256sum
   ```

**If the key is lost**, restore it from the backup. **If it leaks, or no backup is left**, create a new
one, replace the secrets and the fingerprint, and say so in the next release's notes: Android refuses
the update, so everybody has to uninstall once, which signs them out.

## Code analysis

Every pull request and every commit on `main` is analysed at
[SonarQube Cloud](https://sonarcloud.io/project/overview?id=monicahq_android), in the `monicahq`
organisation like the web app. Anybody can read the results there without an account. A pull
request whose changed code fails the quality gate cannot be merged: the `Analysis` check of CI turns
red. Pull requests from forks and from Dependabot get no access to SonarQube Cloud, so they are not
analysed until they are merged.

The analysis runs through the SonarScanner Gradle plugin (`./gradlew sonar`); its settings are in
the `sonar { }` block of [`app/build.gradle.kts`](app/build.gradle.kts). CI signs in to SonarQube
Cloud with the job's GitHub OIDC token: no stored secret.

### Coverage

Coverage comes from the unit tests, through the same Kover run as the 80% coverage gate. Screens,
sheets, the theme, `MainActivity.kt`, `MonicaApplication.kt` and `SignedInApp.kt` are left out, as
they are from the Kover gate: they hold no logic, and the app has no UI tests. One difference remains:
Kover leaves out code by annotation (`@Composable`), the analysis by file, so the one function of
`SignedInApp.kt` that is not a composable is measured by Kover only. A new file holding composables
is named `*Screen.kt` or `*Sheet.kt`, or added to both lists (the `kover { }` and `sonar { }` blocks
of `app/build.gradle.kts`).

### Maintainer setup

In this order, because a required check that never reports blocks every open pull request:

1. In SonarQube Cloud, create the public project `monicahq_android` in the `monicahq` organisation,
   bound to this GitHub repository (the OIDC sign-in only works for a bound project), and turn
   Automatic Analysis off.
2. Check that the first analysis signs in: the "Authenticate to SonarQube Cloud" step of the
   `Analysis` job succeeds.
3. Merge the pull request that adds the analysis. Its run on `main` is the reference later pull
   requests are compared with.
4. Once coverage shows on the project page, add `Analysis` to the required status checks of the
   `main` ruleset.

## Running against a local Monica

Release builds only accept `https://` instances. Debug builds also accept `http://` and
user-installed certificate authorities, to reach a Monica running on your machine: from the
emulator, enter `http://10.0.2.2:8000` (your Monica's port) as the instance, and set Monica's
`APP_URL` to that same address. See [Architecture](docs/architecture.md#https-and-local-development).

## Instances behind a client certificate (mTLS)

A self-hosted instance behind a reverse proxy that requires a client certificate works: install the
certificate on the phone (Settings, Security, Install a certificate, "VPN & app user certificate"),
then in the instance sheet choose it under "Client certificate". The app keeps only the certificate's
name and presents it to that instance alone. The browser used to sign in must be able to use the same
certificate: the app cannot configure it. The hosted service does not offer the choice.

## Principles

The project rules are in the [constitution](.specify/memory/constitution.md). In short: simple code,
official Android best practices, everything unit tested, thin screens without UI tests, native Android only.

- [Architecture](docs/architecture.md): how screens, ViewModels and repositories fit together
- [Testing](docs/testing.md): what to test and how
- [Accessibility](docs/accessibility.md): mandatory rules and checks for every screen

## Spec-driven development

This repo uses [Spec Kit](https://github.com/github/spec-kit):

1. `/speckit-constitution`: project principles (once)
2. `/speckit-specify`: describe a feature (it first updates `main` and creates a dated branch from it)
3. `/speckit-clarify` (optional), then `/speckit-plan`
4. `/speckit-tasks`, then `/speckit-implement`

Specs live in `specs/`, the constitution in `.specify/memory/constitution.md`.

## License

Copyright © 2026 Monica Team and contributors. Licensed under the
[GNU Affero General Public License, version 3 or later](LICENSE.md).

Every file says so, following [REUSE](https://reuse.software): in its first lines, or in
`REUSE.toml` when it cannot carry a comment. `./gradlew spotlessApply` writes the notice into Kotlin
files; other new files (XML, docs) copy it from a neighbour. CI checks it with `reuse lint`.
