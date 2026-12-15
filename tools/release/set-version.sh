#!/usr/bin/env bash
# SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
# SPDX-License-Identifier: AGPL-3.0-or-later
#
# Usage, from the root of the source: set-version.sh <X.Y.Z>
# Writes versionName and the next versionCode (the number of v* tags) into app/build.gradle.kts.
set -euo pipefail

version=${1:-}
if [[ ! $version =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]]; then
  echo "::error::'$version' is not a version such as 1.2.3" >&2
  exit 1
fi

code=$(git tag -l 'v*' | wc -l)
sed -i -E "s/(versionCode = )[0-9]+/\1$code/; s/(versionName = \")[^\"]*/\1$version/" app/build.gradle.kts
