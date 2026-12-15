# Feature Specification: Signed App File for Releases

**Feature Branch**: `2026-12-15-signed-release-apk`

**Created**: 2026-12-15

**Status**: Draft

**Input**: User description: "Provide a signed apk file for releases"

**Current state**: a maintainer publishes a release on demand. It gets a version number, a tag and
notes on the project's releases page, but no app file: the first one, `v0.1.0`, offers nothing to
install. The only ready-made files come from the project's checks
([specs/022-apk-artifact](../022-apk-artifact/spec.md)). They need a GitHub account, disappear after
90 days, and are signed with a testing key that must never sign a published version (its FR-008).
Choosing the key for published versions was left to a later decision: this feature makes it.

## Clarifications

### Session 2026-12-15

- Q: `v0.1.0` is already published without an app file. Should it stay that way? → A: No, it gets its
  signed file too.
- Q: Should the release key be kept apart from the third-party tools that publish the release? → A: Yes,
  in a separate job: those tools never run where the key can be read.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Install a published version (Priority: P1)

A person who uses Monica wants the Android app. They open the project's releases page on their
phone, without an account, download the app file of the latest release, install it, and sign in to
their instance.

**Why this priority**: this is the whole request. Today a release cannot be installed by anybody.

**Independent Test**: Publish a release. On a phone that never had the app, without signing in to
GitHub, download the file from the release's page and install it. The app opens and Android shows
the version the release names.

**Acceptance Scenarios**:

1. **Given** a release just published, **When** a person without an account opens its page, **Then**
   one app file is listed there, its name states the release's version, and it can be downloaded.
2. **Given** the downloaded file, **When** it is installed on a phone running Android 9 or newer,
   **Then** the installation succeeds, the app opens, and its version is the one of the release.
3. **Given** a release published more than 90 days ago, **When** a person opens its page, **Then** its
   app file can still be downloaded.
4. **Given** a person who reads only the project documentation, **When** they look for the app,
   **Then** it tells them where the file is and how to install it.
5. **Given** `v0.1.0`, published before this feature, **When** a person opens its page once the feature
   is in place, **Then** its signed app file is there, and its tag and notes have not changed.

---

### User Story 2 - Update to a newer version without losing anything (Priority: P1)

A person who installed a release downloads the file of a newer one and installs it over the first.
The app is updated in place: they are still signed in and their settings are kept.

**Why this priority**: it depends on decisions that cannot be changed once the first file is out. A
version signed with another key, or not numbered higher, forces everybody to uninstall.

**Independent Test**: Install the file of one release, sign in, then install the file of the next
release over it. Android accepts the update and the app opens still signed in.

**Acceptance Scenarios**:

1. **Given** a phone with the app of a release and a signed-in account, **When** the file of any
   later release is installed, **Then** the app is updated, the person is still signed in, and their
   settings are kept.
2. **Given** a phone with the app of a release, **When** a file of the same app signed by anybody
   else is opened, **Then** Android refuses to install it over the app.

---

### User Story 3 - Publish a release with its file (Priority: P2)

A maintainer publishes a release exactly as today, with one action. The app file is built, signed
and attached without any other step, and nobody has to handle the key by hand.

**Why this priority**: a file added by hand would work for story 1, but would be forgotten one day
and would put the key on somebody's machine at every release.

**Independent Test**: Run the release once with the key set up: the release has its file. Run it
again with the key removed, on a copy of the project: it stops with an error that names what is
missing, and no release is published.

**Acceptance Scenarios**:

1. **Given** changes to release and the key set up, **When** a maintainer runs the release, **Then**
   the published release has its signed file, with no manual step.
2. **Given** a key that is missing, incomplete or wrong, **When** a maintainer runs the release,
   **Then** the run fails, says why, and no release or version tag is published.
3. **Given** an app that does not build, **When** a maintainer runs the release, **Then** the run fails
   and no release or version tag is published.
4. **Given** a failed run whose cause was fixed, **When** a maintainer runs the release again, **Then**
   the release is published with its file.
5. **Given** nothing to release, **When** a maintainer runs the release, **Then** the run succeeds and
   publishes nothing, as today.

---

### User Story 4 - Check that a file is genuine (Priority: P3)

A careful person, or somebody who got the file from elsewhere, wants to know that it really comes
from the project before trusting it with their contacts. The documentation gives the public
fingerprint of the project's key and the way to compare it with the file's.

**Why this priority**: a file installed outside an app store has no other guarantee on its first
installation. Stories 1 to 3 work without it.

**Independent Test**: Follow the documentation with a release's file, then with a file from the
checks: the fingerprints match for the first one only.

**Acceptance Scenarios**:

1. **Given** the app file of a release, **When** a person follows the documented check, **Then** the
   fingerprint is the one the documentation gives.
2. **Given** a file signed with any other key, **When** they follow the same check, **Then** the
   fingerprint is different.

---

### Edge Cases

- The release is created but attaching its file fails (for example, a network failure): the run is
  shown as failed, and a maintainer completes that release as they do `v0.1.0` (FR-013). The
  documentation says how.
- A change reaches `main` while a release is being prepared: nothing is published, the run fails and
  says to start again.
- A maintainer asks to add a file to a release that already has one: the published file is not
  replaced, and they are told so.
- The phone has the release build of the project's checks: it is the same app signed with another
  key, so Android refuses the update. The documentation says to uninstall it first, which signs the
  person out on that phone.
- The phone has the debug build (Monica Debug): both apps are installed side by side.
- A person opens the file of an older release than the app they have: Android refuses it, as for any
  app.
- The phone does not allow installations from the browser yet: Android asks for the permission; the
  documentation mentions it.
- The phone runs an Android version older than Android 9: the phone refuses the installation.
- The key is lost: no later version can update the installed ones, and everybody must uninstall once.
  The key cannot be recreated, hence the backup of FR-010.
- The key leaks: somebody else could sign a file Android accepts as an update. The documentation
  tells maintainers to replace the key and to warn people on the releases page.

## Requirements *(mandatory)*

### Functional Requirements

**The file**

- **FR-001**: Every release, `v0.1.0` included, MUST offer exactly one installable app file on its
  page, downloadable without an account for as long as the release exists.
- **FR-002**: The file MUST be the optimised release version of the app, built from the source code
  the release's tag names.
- **FR-003**: The file's name MUST contain the release's version, and the app it installs MUST carry
  that same version.
- **FR-004**: The file MUST install and open on the oldest Android version the app supports and on
  the newest, on every kind of phone the app supports.
- **FR-005**: The file of a release MUST install over the one of any earlier release that has a file,
  and keep the person's sign-in and settings.

**The key**

- **FR-006**: Every published file MUST be signed with one and the same release key, distinct from
  the testing key of the checks.
- **FR-007**: The release key MUST be used only to sign published versions. Pull requests, the
  project's other checks, and the third-party tools that compute and publish the release MUST NOT be
  able to read it.
- **FR-008**: The release key and its passwords MUST NOT appear in the repository, in the logs, or in
  any file offered for download.

**The release run**

- **FR-009**: Publishing MUST stay a single action of a maintainer. When the file cannot be built or
  signed with the release key, the run MUST fail with a message that names the cause, before any
  release or version tag is published. The next run, once the cause is fixed, MUST succeed without
  any cleaning by hand.
- **FR-013**: A maintainer MUST be able to add the signed file to a release that is already published
  without one (`v0.1.0`, or a release whose file could not be attached), under the same rules as any
  other file (FR-002 to FR-008), without changing its tag, version or notes, and without publishing
  a new version.

**The documentation**

- **FR-010**: The documentation MUST tell maintainers how to create the release key, where to store
  it, to keep a backup outside GitHub, and what to do if it leaks or is lost.
- **FR-011**: The documentation MUST tell people where to find the app file, how to install and
  update it, and when they must uninstall first.
- **FR-012**: The documentation MUST give the public fingerprint of the release key and how to
  compare it with a file's.

### Key Entities

- **Release**: a published version of the app, with its number, its tag, its notes and, from now on,
  its app file.
- **Release app file**: the installable Android package of one release. Described by its version and
  the key that signed it.
- **Release key**: the secret that proves a file comes from the project and lets a version update the
  previous one. One for the life of the app; its fingerprint is public.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: 100% of the releases, `v0.1.0` included, have an installable file on their page.
- **SC-002**: A person with an Android phone, no GitHub account and no development tool goes from the
  releases page to the opened app in under 3 minutes.
- **SC-003**: Updating from a release to any later one keeps the person signed in, 100% of the time.
- **SC-004**: A maintainer publishes a release with no more actions than today: one.
- **SC-005**: No release is left without its file when the build or the signature fails.
- **SC-006**: Publishing a release takes less than 20 minutes from the maintainer's action to the
  downloadable file.

## Assumptions

- The file is offered on the project's existing releases page on GitHub. App stores (Google Play,
  F-Droid), the package format Google Play asks for, and any notice of new versions inside the app are
  out of scope.
- `v0.1.0` gets its file once, after the release key exists. Its file is built from the code its tag
  names, so it has none of the changes made since.
- One file covers every phone: splitting it per kind of processor is not needed.
- A maintainer with access to the repository's settings creates the release key, stores it, and keeps
  the backup. This is needed before `v0.1.0` gets its file and before the next release; until then,
  the release run fails and says so (FR-009).
- If the app is later offered on Google Play, the same key is meant to be used there, so that people
  can move from one source to the other without uninstalling. The decision itself is out of scope.
- Releases already get a higher internal number each time, which Android needs to accept an update;
  this feature relies on it and does not change how versions are numbered.
- The files offered by the project's checks (specs/022) do not change.
- The feature has no screen and shows no instance data: the constitution's principles on
  accessibility (VII) and offline reading (VIII) do not apply to it, and it adds no text to the app
  (VI).
