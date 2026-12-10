# Contract: app files offered by CI

What the `Build` job of `.github/workflows/ci.yml` promises to people and to the repository
settings. Changing any name below is a breaking change for testers, the documentation and the
maintainer's secrets.

## Job

| Item | Value |
|---|---|
| Job name | `Build` (a required check of the `main` ruleset; must keep this name and always report) |
| Runs on | every `pull_request`, every `push` to `main`, `workflow_dispatch` (unchanged) |

## Files

| Kind | File (and artifact) name | Offered when | Signed with |
|---|---|---|---|
| debug | `monica-<version>-<commit>-debug.apk` | the build succeeds | testing key when secrets are readable, otherwise the runner's throwaway debug key |
| release | `monica-<version>-<commit>-release.apk` | the build succeeds **and** the secrets are readable | testing key |

- `<version>`: `versionName` of the APK, from `output-metadata.json` (for example `0.1.0`).
- `<commit>`: first 7 characters of the pull request's head commit, or of the pushed commit on
  `main`.
- Each file is uploaded unzipped (`archive: false`): the download is the `.apk` itself.
- Listed on the run's summary page; kept for the repository's default period (90 days at most).
- Nothing is posted on the pull request.

## Installed apps

| Kind | Application id | Name on the phone |
|---|---|---|
| debug | `com.monicahq.android.debug` | Monica Debug |
| release | `com.monicahq.android` | Monica |

Both open the sign-in return address `com.monicahq.android:/oauth/callback`, the only one the
Monica server accepts (research R9).

## Repository secrets

| Secret | Content |
|---|---|
| `ANDROID_TESTING_KEYSTORE` | the testing keystore file, base64 encoded on one line |
| `ANDROID_TESTING_KEYSTORE_PASSWORD` | the keystore's password |
| `ANDROID_TESTING_KEY_ALIAS` | the key's alias |
| `ANDROID_TESTING_KEY_PASSWORD` | the key's password |

All four are set together or not at all. With none set, the job never fails because of them. With
the keystore set but another secret missing, the release file stays unsigned and its upload fails
`Build` on purpose, so the incomplete setup is noticed.

## Build environment variables

Read by `app/build.gradle.kts`. A signing config is created only when all four are set; the values
are never printed.

| Variable | Set by CI from |
|---|---|
| `MONICA_SIGNING_STORE_FILE` | path of the decoded keystore under `$RUNNER_TEMP` |
| `MONICA_SIGNING_STORE_PASSWORD` | `ANDROID_TESTING_KEYSTORE_PASSWORD` |
| `MONICA_SIGNING_KEY_ALIAS` | `ANDROID_TESTING_KEY_ALIAS` |
| `MONICA_SIGNING_KEY_PASSWORD` | `ANDROID_TESTING_KEY_PASSWORD` |
