# Data Model: APK Artifact

Nothing is stored by the app or by a database. The two entities of the spec are files and secrets
handled by CI. Their names and values are fixed in [contracts/ci-apk.md](contracts/ci-apk.md).

## App file

| Field | Source | Rule |
|---|---|---|
| kind | build type | `debug` or `release` |
| version | `versionName` in `output-metadata.json` | same as the APK carries (research R6) |
| commit | pull request head commit, or pushed commit | 7 characters (research R5) |
| name | `monica-<version>-<commit>-<kind>.apk` | unique per run and kind (SC-003) |
| signature | testing key, or the runner's debug key (debug, no secrets) | a release file is never offered unsigned (FR-007) |
| application id | `com.monicahq.android` + `.debug` for debug | lets both kinds be installed side by side (FR-009) |
| kept for | repository default, 90 days at most | then no longer downloadable (edge case) |

Lifecycle: built by the `Build` job → renamed → uploaded with its run → expires. A failed build
offers none (FR-006).

Update rule on a phone: a file replaces the installed app of the same application id when both are
signed with the same key. Debug files of runs without secrets are signed with a throwaway key, so
they do not update in place (spec edge case).

## Testing key

| Field | Rule |
|---|---|
| keystore | one file, four secrets, all set or none; a partial set fails `Build` (contract) |
| used for | signing the debug and release files of the checks only, never a published version (FR-008) |
| lifetime | until it leaks or is lost; then replaced, and testers uninstall once (spec Assumptions) |
