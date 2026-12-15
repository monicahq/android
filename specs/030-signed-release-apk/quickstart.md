# Quickstart: check the signed release file

Contract: [contracts/release-apk.md](contracts/release-apk.md).

## Before anything: maintainer setup

In this order:

1. In **Settings → Environments**: create `android-signing`, and for it and for `android-release`, set
   **Deployment branches and tags** to selected branches, `main` only (research R6).
2. Create the key on your own machine:

   ```sh
   keytool -genkeypair -v -keystore release.jks -alias monica-android -keyalg RSA -keysize 4096 -validity 10000
   base64 -w0 release.jks   # the value of ANDROID_RELEASE_KEYSTORE
   ```

3. Back up `release.jks` and its passwords outside GitHub. It cannot be recreated.
4. Add the four `ANDROID_RELEASE_*` secrets to the **`android-signing` environment**, not to the repository.
5. Put the fingerprint in `README.md`, through the feature's pull request: the 64 characters printed by
   `keytool -exportcert -keystore release.jks -alias monica-android | sha256sum`.

## 1. The script refuses what it must (local, before the pull request)

With two throwaway keystores, the fingerprint of the first one put in the README for the test only:

| Run | Expected |
|---|---|
| no variable set | fails, names the four secrets |
| one variable missing | fails, names that one |
| the keystore is not base64 | fails, names the secret |
| the second keystore | builds, then fails on the fingerprint |
| the first keystore, version `9.9.9` | fails on the version |
| the first keystore, version of `app/build.gradle.kts` | succeeds; `monica-<version>.apk` exists |

`set-version.sh` refuses `1.2`, `v1.2.3` and `1.2.3; ls`, and leaves the file as it was; with `9.9.9`
it writes that version and the number of `v*` tags.

No secret shows in the output. Restore the README and `app/build.gradle.kts`.

## 2. `v0.1.0` gets its file

After the merge and the setup, run **Release** with `tag` = `v0.1.0`.

- The release's page lists `monica-0.1.0.apk`; its tag, date and notes are the same as before.
- In a private browser window, without an account, the file downloads.
- `apksigner verify --print-certs monica-0.1.0.apk` prints the README's fingerprint; on a release file
  from CI, it prints another one.
- On an Android 9 phone and on a recent one: install it, sign in, open a contact (research R9). A crash
  found here is fixed in `app/proguard-rules.pro` and goes in the next release.

Run it again with the same tag: the run fails, the file is the same.

## 3. The key cannot be read from a branch

On a throwaway branch, push a workflow triggered by `push` whose job names
`environment: android-signing` and only runs `echo ok`. The job is refused by the environment. Same
with `android-release`. Delete the branch.

In `release.yml`, `ANDROID_RELEASE_*` appears in the `build` job only.

## 4. Publish the next version

Run **Release** with no input.

- The release is published with `monica-<version>.apk`, in one action and under 20 minutes.
- `main` has the version commit, and the tag is on it (its first real run, research R9).
- On the phone of scenario 2, install the new file over the old one: still signed in, settings kept,
  new version in Android's app information.
- Install the older file over it: Android refuses.

## 5. Nothing to release

Run **Release** again at once: green, `build` and `publish` skipped, no new release.

## 6. A missing key publishes nothing

On a fork set up with its own release app and environments but without `ANDROID_RELEASE_KEY_ALIAS`, run
**Release**: the run is red, names the secret, and no commit, tag or release was created. Add the
secret and run again: published with its file. On the same fork, push a commit to `main` while `build`
runs: the run is red, says to start again, and nothing was published. Scenario 1 plus the order in research R1 cover this if
no such fork is available; say so in the pull request.

## 7. Nothing changed for pull requests

The feature's own pull request still offers its debug and release files, signed with the testing key.
