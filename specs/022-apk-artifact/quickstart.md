# Quickstart: validate the APK artifact

The scenarios run on real CI runs and a real phone or emulator (Android 9 or newer). Names and
secrets are in [contracts/ci-apk.md](contracts/ci-apk.md).

## Prerequisites

- The four `ANDROID_TESTING_*` secrets are set (research R14). Scenario 5 runs without them.
- A Monica instance to sign in to, with at least one contact.
- `adb` for scenarios that check packages; a phone's file manager works too.

## 1. The signed release starts (do this first: research R11)

1. Open a pull request from a branch of the repository and wait for `Build`.
2. Run summary → download `monica-<version>-<commit>-release.apk`.
3. `adb install monica-*-release.apk`, open **Monica**, sign in, open a vault, open a contact.

Expected: no crash at any step. A crash here is fixed in `app/proguard-rules.pro` before going on.

## 2. Find, identify and install the debug file (Story 1)

1. From the pull request: Checks → `CI` run → the summary page. Count the clicks: three at most.
2. The summary lists `monica-0.1.0-<commit>-debug.apk`, where `<commit>` matches the first 7
   characters of the pull request's last push (not the merge commit).
3. Download it: the file is an `.apk`, not a zip. Install it and open **Monica Debug**.

Expected: installs on the oldest (API 28) and newest supported Android; the app opens.

## 3. A newer file updates in place (FR-009)

1. With the debug app from scenario 2 signed in, push a commit to the pull request.
2. Install the new debug file over it (`adb install -r`, or open it from the file manager).

Expected: the update is accepted, the app is still signed in, and its vaults show.

## 4. Debug and release side by side

1. With both apps installed (scenarios 1 and 2), check `adb shell pm list packages monicahq`.
2. Sign out of **Monica**, sign in again; when Android asks which app opens the return address, pick
   **Monica**.

Expected: `com.monicahq.android` and `com.monicahq.android.debug` are both listed, with the names
Monica and Monica Debug. The sign-in completes in Monica; Monica Debug's session is untouched.
Picking Monica Debug instead leaves both apps unchanged, and the sign-in must be started again
(research R9).

## 5. No secrets (Story 2, acceptance 2)

Open a pull request from a fork, or rerun a pull request before the secrets are set.

Expected: `Build` is green; the summary lists the debug file only; no step fails or prints a key or a
password. That debug file does not install over one from scenario 2 (different key).

## 6. Main and a failing build

- Merge the pull request: the `main` run offers both files, named with the merged commit. Install
  that debug file over the pull request's debug app (same key): accepted, still signed in. The
  offline copy may be filled again (research R10).
- On a throwaway branch, break compilation and open a draft pull request: `Build` fails and offers no
  file (FR-006). Close it.

## 7. Documentation (FR-005, SC-002)

A person who has not read this feature follows only the README section on ready-made app files, and
installs the debug file of `main` on a phone in under 5 minutes.

## 8. Time (FR-010, SC-004)

Compare the duration of `Build` on this pull request with the last runs on `main` before it: at most
one minute longer.
