# Data Model: Signed App File for Releases

Nothing is stored by the app. These are the things the release handles.

## Release app file

| Field | Value | Rule |
|---|---|---|
| Name | `monica-<version>.apk` | exactly one per release (FR-001, FR-003) |
| Application id | `com.monicahq.android` | same for every release (FR-005) |
| `versionName` | the tag without its `v` | checked before publishing (research R2) |
| `versionCode` | number of `v*` tags before the release | always higher than the previous release's (R7) |
| Signer | the release key | fingerprint equal to the README's (R4) |

Between `build` and `publish` it is a workflow artifact named `release-apk`, kept one day.

## Release key

| Part | Where | Who can read it |
|---|---|---|
| Keystore, two passwords, alias | secrets of the `android-signing` environment | the `build` job, on `main` only (R1, R6) |
| Backup of the keystore and passwords | outside GitHub, chosen by the maintainers | maintainers |
| Certificate fingerprint (SHA-256) | `README.md` | everybody |

One for the life of the app, separate from the testing key of specs/022.

## States of a release

```text
nothing pushed ──file built, signed, checked──> version commit on main ──> tag ──> draft ──file uploaded──> published
      │                                                                     │        │
      └─ a check fails, or main moved: stays here, run again                └────────┴─ failure: run with `tag`
```

A release published without a file (`v0.1.0`) goes to "published with its file" through the same `tag`
input.
