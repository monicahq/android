#!/usr/bin/env bash
# SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
# SPDX-License-Identifier: AGPL-3.0-or-later
#
# Usage, from the root of the source to build: build-apk.sh <version>
# Builds the app, signs it with the release key, checks it, and names it monica-<version>.apk.
# Contract: specs/030-signed-release-apk/contracts/release-apk.md
set -euo pipefail

fail() {
  echo "::error::$1" >&2
  exit 1
}

version=${1:?usage: build-apk.sh <version>}
readme=$(dirname "${BASH_SOURCE[0]}")/../../README.md
output=app/build/outputs/apk/release

missing=()
for name in ANDROID_RELEASE_KEYSTORE ANDROID_RELEASE_KEYSTORE_PASSWORD ANDROID_RELEASE_KEY_ALIAS ANDROID_RELEASE_KEY_PASSWORD; do
  [[ -n ${!name:-} ]] || missing+=("$name")
done
[[ ${#missing[@]} -eq 0 ]] || fail "Missing secrets of the android-signing environment: ${missing[*]}"

keystore=$RUNNER_TEMP/release.jks
trap 'rm -f "$keystore"' EXIT
(umask 077 && printf '%s' "$ANDROID_RELEASE_KEYSTORE" | base64 -d > "$keystore") ||
  fail "ANDROID_RELEASE_KEYSTORE is not valid base64"

export MONICA_SIGNING_STORE_FILE=$keystore
export MONICA_SIGNING_STORE_PASSWORD=$ANDROID_RELEASE_KEYSTORE_PASSWORD
export MONICA_SIGNING_KEY_ALIAS=$ANDROID_RELEASE_KEY_ALIAS
export MONICA_SIGNING_KEY_PASSWORD=$ANDROID_RELEASE_KEY_PASSWORD
# The configuration cache would write the passwords to disk.
./gradlew assembleRelease --no-configuration-cache

[[ -f $output/app-release.apk ]] || fail "No signed file at $output/app-release.apk"

built=$(jq -r '.elements[0].versionName' "$output/output-metadata.json")
[[ $built == "$version" ]] || fail "The file is version $built, not $version"

build_tools=$(find "$ANDROID_HOME/build-tools" -mindepth 1 -maxdepth 1 | sort -V | tail -n 1)
signer=$("$build_tools/apksigner" verify --print-certs "$output/app-release.apk" |
  sed -n 's/^.*certificate SHA-256 digest: //p' | sort -u)
# An empty or partial value would be found in any README.
[[ $signer =~ ^[0-9a-f]{64}$ ]] || fail "Cannot read who signed $output/app-release.apk"
grep -qF "$signer" "$readme" ||
  fail "The file is signed by $signer, which is not the release key given in README.md"

mv "$output/app-release.apk" "$output/monica-$version.apk"
