# Contract: the release workflow and its app file

## Running the workflow

**Actions → Release → Run workflow**, on `main`.

| `tag` input | Effect |
|---|---|
| empty (default) | Releases what changed since the last tag, with its file. Nothing to release: succeeds and publishes nothing. |
| an existing tag, e.g. `v0.1.0` | Builds that tag's code and adds the file to its release. Tag, version and notes do not change. A draft is then published. No new version. |

## Jobs

| Job | Runs when | Environment | Can read the release key |
|---|---|---|---|
| `version` | `tag` is empty | `android-release` | no |
| `build` | there is a version to release, or `tag` is set | `android-signing` | yes |
| `publish` | `build` succeeded | `android-release` | no |

## What people get

- `https://github.com/monicahq/android/releases/tag/v<version>` lists `monica-<version>.apk`,
  downloadable without an account.
- The signer is always the release key whose SHA-256 is in `README.md`.

## `tools/release/set-version.sh <version>`

Run from the root of the source. Writes `versionName` and the next `versionCode` (the number of `v*`
tags) into `app/build.gradle.kts`. Accepts only `X.Y.Z`. Called by the `build` job and by `.releaserc`;
not for an existing tag, whose code already has its version.

## `tools/release/build-apk.sh <version>`

Run from the root of the source to build. Called by the `build` job only.

- **Reads**: `ANDROID_RELEASE_KEYSTORE`, `ANDROID_RELEASE_KEYSTORE_PASSWORD`,
  `ANDROID_RELEASE_KEY_ALIAS`, `ANDROID_RELEASE_KEY_PASSWORD`, `ANDROID_HOME`, `RUNNER_TEMP`, and the
  fingerprint in the README beside the script.
- **Writes**: `app/build/outputs/apk/release/monica-<version>.apk`.
- **Never prints** a secret, nor passes one on a command line.

| Failure | Message names |
|---|---|
| a secret is empty | every missing secret |
| the keystore is not valid base64 | `ANDROID_RELEASE_KEYSTORE` |
| the build fails, or a password or the alias is wrong | Gradle's own error |
| no signed file | the expected path |
| wrong version | the version built and the one expected |
| the signer is not the published one | the signer's fingerprint and the README |

Every failure exits with a non-zero status, before anything is pushed.

## Outcomes

| Situation | Run | Commit on `main` | Tag | Release |
|---|---|---|---|---|
| all good | green | yes | yes | published with its file |
| nothing to release | green | no | no | none |
| key missing, incomplete or wrong; build fails | red | no | no | none |
| `main` changed during the run | red, says to run again | no | no | none |
| upload fails | red | yes | yes | draft: run again with `tag` |
| `tag`, release already has the file | red | no | unchanged | unchanged |
| `tag` does not exist | red | no | none | none |
| `tag` is not on `main` | red, says so | no | unchanged | unchanged |
