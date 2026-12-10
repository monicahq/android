# Feature Specification: APK Artifact

**Feature Branch**: `2026-12-09-apk-artifact`

**Created**: 2026-12-09

**Status**: Draft

**Input**: User description: "build apk file and provide it as an artifact"

**Current state**: the project's checks already build the app on every pull request and every push
to `main`, and keep the debug build as a downloadable file named `app-debug`. Its name does not say
which version or commit it was built from, the project documentation does not mention it, and
nothing tells a reader of a pull request that it exists. The checks also build the release version,
but do not keep it, and nothing signs it, so it cannot be installed. No version has ever been tagged
or published.

## Clarifications

### Session 2026-12-09

- Q: The checks already keep a debug build of every change. What is missing?
  → A: Stories 1 and 2: make the debug build easy to find and identify, and also keep an
  installable, signed release build of every change. Publishing tagged versions is out of scope.
- Q: Should the key that signs the release files built by the checks be a dedicated testing key, or
  the key that will later sign published versions? → A: A dedicated testing key, used only for the
  checks' builds and never to publish.
- Q: When a tester installs a newer app file from the checks, should it update the app already on
  the phone and keep their sign-in and data? → A: Yes. Each kind updates in place (debug over
  debug, release over release), and debug and release can be installed side by side.
- Q: How should a reviewer reach the app files from a pull request: through one comment on the pull
  request with the download links, or through the summary page of the checks? → A: Through the
  checks' summary page, in at most three clicks. No comment is posted on the pull request.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Install the app of a pull request or of `main` (Priority: P1)

A reviewer, a tester or a maintainer wants to try a change on a real phone without setting up a
development environment. From the pull request (or from the latest run of the checks on `main`), they
find the app file on the checks' summary page in at most three clicks, see from its name which version and which commit it was
built from, download it, and install it on an Android phone.

**Why this priority**: this is the whole request. Trying a change by hand on a phone is part of the
project's definition of done, and today it needs a full build on a developer's machine.

**Independent Test**: Open a pull request. When its checks finish, follow the link to the app file,
download it to an Android 9 or newer phone, and install it. The app opens, and the file's name
contains the app's version and the short commit of the pull request's last push.

**Acceptance Scenarios**:

1. **Given** a pull request whose checks finished building, **When** a reviewer opens the checks'
   summary, **Then** the app file is listed there and can be downloaded.
2. **Given** a downloaded app file, **When** it is installed on an Android phone running Android 9 or
   newer, **Then** the installation succeeds and the app opens.
3. **Given** two app files from two pushes, **When** they are compared, **Then** their names tell
   them apart by commit, and say the app's version.
4. **Given** a push to `main`, **When** its checks finish, **Then** the app file of that commit can be
   downloaded the same way.
5. **Given** a person who reads only the project documentation, **When** they look for a ready-made
   app file, **Then** the documentation tells them where it is and how long it is kept.

---

### User Story 2 - Install the release version of a change (Priority: P2)

A maintainer wants to try what users would get: the optimised release version, not the debug one,
because shrinking and optimisation can break things the debug version hides. Beside the debug file,
the checks keep an installable release file of the same commit.

**Why this priority**: it catches problems that only the release version has, before a version is
published. It needs a testing key that a maintainer creates and stores in the repository's
secrets.

**Independent Test**: From a run of the checks, download the release file, install it on a phone
that already has the debug version, and open it: both apps are on the phone.

**Acceptance Scenarios**:

1. **Given** a run of the checks that can read the testing key, **When** it finishes, **Then** an
   installable release file of that commit can be downloaded beside the debug file.
2. **Given** a run that cannot read the testing key (a pull request from a fork, or from the
   dependency update bot), **When** it finishes, **Then** no release file is offered, the debug file
   still is, and no check fails because of it.
3. **Given** a phone with the debug app of one run, **When** the release file of any run is
   installed, **Then** both apps are on the phone, each with its own data.

---

### Edge Cases

- The build fails: no app file is offered for that run, and the build check fails as it already does.
- Several pushes in a row on a pull request: each run offers the file of its own commit; an older
  run that is cancelled offers none.
- A downloaded file is installed over a file of the same kind built from an older commit: it updates
  the app in place and keeps the tester's sign-in and data.
- A downloaded file is built from an older commit than the app on the phone (for example `main` over
  a pull request): it installs, keeps the sign-in, and the offline copy is filled again from the
  instance if its format changed in between.
- Both apps are on the phone and a tester signs in: at the end of the sign-in, Android asks which
  app to open. Picking the other app changes nothing in it, and the sign-in is started again; the
  documentation says to pick the app that started it.
- A run that cannot read the repository's secrets (a pull request from a fork, or from the
  dependency update bot) still offers a debug file, but it does not update in place: it must be
  installed after uninstalling the debug app.
- The phone has the app built by hand on a developer's machine, or an app file from before this
  feature: Android refuses the update, since it is signed differently; the documentation says to
  uninstall first.
- Files older than the keeping period are no longer downloadable; the documentation says how long
  they are kept and how to build one by hand.
- The phone runs an Android version older than the app supports (below Android 9): the installation
  is refused by the phone, as for any app.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: Every run of the checks on a pull request or on `main` that builds the app MUST offer
  the debug app file for download.
- **FR-002**: The name of each offered file MUST contain the app's version and the short commit it
  was built from.
- **FR-003**: The offered file MUST install and open on a phone running the oldest Android version
  the app supports, and on the newest.
- **FR-004**: The app files MUST be listed on the checks' summary page of their run. The checks MUST
  NOT post a comment on the pull request.
- **FR-005**: The project documentation MUST say where the files of a pull request and of `main` are
  found, how long they are kept, and how to install them.
- **FR-006**: A run whose build fails MUST NOT offer an app file.
- **FR-007** (Story 2): A run that can read the testing key MUST also offer an installable release
  file of the same commit; a run that cannot MUST still offer the debug file and MUST NOT fail
  because of the missing key.
- **FR-008** (Story 2): The testing key (the key that signs the checks' files) MUST be used only for
  the checks' builds, never to sign a published version. It and its passwords MUST be kept out of the
  repository and out of the logs.
- **FR-009**: A newer app file MUST install over an older one of the same kind (debug over debug,
  release over release) and keep the app's data. The debug and release apps MUST be installable
  side by side on one phone, and MUST be told apart by name on the phone. This holds for runs that
  can read the repository's secrets.
- **FR-010**: Providing the file MUST NOT add more than a minute to the time a pull request waits for
  its checks.

### Key Entities

- **App file**: an installable Android package built by the checks. Described by its kind (debug or
  release), the app's version, the commit it was built from, and how long it is kept.
- **Testing key** (Story 2): a testing key that makes the checks' release files installable. Held as
  a secret of the repository, never used to publish, and replaceable at any time.
- **Debug key**: a key that stays the same from one run to the next, so a debug file updates the
  previous one in place (FR-009). The testing key plays this role (plan research R1).

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: From a pull request page, a reviewer reaches the download of its app file in at most
  three clicks, through the checks' summary page, 100% of the time the build succeeded.
- **SC-002**: A tester who reads only the project documentation downloads and installs the app of
  `main` on a phone in under 5 minutes, without building anything.
- **SC-003**: 100% of offered files can be told apart by name: version and commit.
- **SC-004**: The time a pull request waits for all its checks grows by no more than 1 minute.
- **SC-005** (Story 2): No pull request from a fork or from the dependency update bot fails because
  the testing key is unavailable.

## Assumptions

- The files are offered as downloads of the project's existing checks on GitHub. Distribution
  through an app store is out of scope.
- The keeping period is the default of the checks' downloads (90 days); changing it is not needed.
- Downloading a file from the checks needs a GitHub account, as it already does for `app-debug`; this
  is accepted.
- The app's version stays the one in the build settings (0.1.0). Deciding how versions are numbered,
  tagging them and publishing them on the releases page are out of scope.
- A maintainer creates the testing key and stores it, with its passwords, as secrets of the
  repository. If it leaks or is lost, a new one replaces it; release files signed with the old key
  must then be uninstalled before a new one is installed. The key for published versions is a later
  decision, outside this feature.
- The feature has no screen and shows no instance data: the constitution's principles on
  accessibility (VII) and offline reading (VIII) do not apply to it. Its only visible change is the
  debug app's name on the phone, which, like the app's name, is not translated (VI).
