# Tasks: Client certificate (mTLS) for an instance

**Input**: Design documents from `specs/025-mtls-client-certificate/`

**Prerequisites**: plan.md, spec.md, research.md, data-model.md, contracts/internal-interfaces.md,
quickstart.md

**Tests**: Required by the constitution (Principle III): JVM unit tests in `app/src/test`, written
first and failing before the code they cover. No UI tests (Principle IV): every state of the sheet is
reached from a ViewModel test.

**Organization**: Phase 2 builds what every story needs (errors, system store, key manager, client,
stored choice). Each story phase then adds its own ViewModel states, journey test and screen part.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies)
- **[Story]**: US1 use a certificate, US2 clear messages, US3 change or remove, US4 one instance only

Paths below are relative to `app/src/main/java/com/monicahq/android/` (main) and
`app/src/test/java/com/monicahq/android/` (test).

## Phase 1: Setup

- [X] T001 Check `app/build.gradle.kts` has `okhttp-tls` and `mockwebserver3` as `testImplementation`
  (both are already in `gradle/libs.versions.toml`); add them there only if missing. No new library
  in `main`.

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: the pieces in `plan.md` that no story can do without.

- [X] T002 [P] Write failing tests in `test/instance/InstanceTest.kt` for
  `showsCertificateChoice(url)` (research.md R9): false for `HOSTED_INSTANCE_URL`, false for an
  `http://` address, true for `https://monica.example.com` and for `https://monica.test`. Then add the
  function to `main/instance/Instance.kt`.
- [X] T003 [P] Add `CertificateRequired`, `CertificateRejected`, `CertificateUnavailable` to
  `main/auth/AuthError.kt` (data-model.md, AuthError) and their strings (message and the action
  "Choose a certificate") in `main/res/values/strings.xml` and `main/res/values-fr/strings.xml`, wording
  of the spec (User Story 2). `StringResourcesParityTest` must pass.
- [X] T004 [P] Create `main/network/ClientCertificates.kt`: `ClientCertificates` interface and
  `ClientCertificateMaterial` (private key and chain) as in `contracts/internal-interfaces.md`. Create
  the test fake `test/network/FakeClientCertificates.kt` backed by `HeldCertificate`s from `okhttp-tls`.
- [X] T005 Write failing tests in `test/network/ClientCertificateKeyManagerTest.kt` against a real
  `mockwebserver3` server with `requireClientAuth` (research.md R2, R5): the valid certificate is
  accepted; no selection is refused; a certificate from another authority is refused; a selection for
  another host or port presents nothing; an alias the store no longer holds presents nothing; the
  selection can be replaced while the client lives.
- [X] T006 Implement `main/network/ClientCertificateKeyManager.kt` (an `X509ExtendedKeyManager`
  holding a `@Volatile` selection of host, port and alias; presents the alias only when the handshake
  peer host and port match; fails closed when the peer host is unknown) and make T005 pass.
- [X] T007 Write failing tests in `test/network/HttpClientsTest.kt`, then update
  `main/network/HttpClients.kt`: `create(keyManager)` keeps today's timeouts and no-redirect rule and
  uses the platform trust manager; `withCertificate(client, host, port, alias, certificates)` derives a
  client for a candidate (used by the check). Existing tests stay green.
- [X] T008 [P] Write failing tests in `test/instance/CertificateChoiceTest.kt`, then create
  `main/instance/CertificateChoice.kt` over the `auth` DataStore (`data-model.md`:
  `CertificateChoice.client_certificate_alias`, `CertificateChoice.client_certificate_instance`):
  `alias(instance)` is null unless the stored instance equals it; `set(instance, alias)`; `clear()`.
  Reuse `test/instance/FakePreferencesDataStore.kt`.

**Checkpoint**: `./gradlew testDebugUnitTest` is green; a real handshake with a client certificate
works in tests; nothing is wired to the app yet.

---

## Phase 3: User Story 1 - Use an instance that requires a client certificate (Priority: P1) MVP

**Goal**: choose a certificate in the sheet, save, sign in and use the app with it.

**Independent Test**: against the `mockwebserver3` server requiring a certificate, the sheet's state
goes from "None" to a chosen certificate to saved, and the check and a later API call present it.

### Tests for User Story 1

- [X] T009 [P] [US1] Write failing tests in `test/instance/InstanceCheckerTest.kt`: `check(input,
  certificateAlias)` succeeds against a server requiring the certificate when it is given, and
  reaches the server with it for both documents (status and OAuth description); without an alias the
  existing cases are unchanged.
- [X] T010 [P] [US1] Write failing tests in `test/welcome/InstanceSheetViewModelTest.kt`: the state
  shows `showCertificate = true` and `certificateAlias = null` for a self-hosted address;
  `onCertificateChosen("work")` sets it and clears the error; a cancelled chooser (`null` from the
  chooser) leaves it unchanged; `save()` checks with the alias and, on success, saves address and
  alias together and closes the sheet; reopening the sheet shows the saved alias.
- [X] T011 [P] [US1] Write failing journey test in `test/auth/InstanceCertificateJourneyTest.kt`
  chaining the real classes against the certificate-requiring server and the fake store: choose, save,
  sign in, call `/api/v1/me`, renew the token, fetch a photo: every request carries the certificate;
  restarting the objects from the stored choice does the same (spec scenarios 3, 4, 5).

### Implementation for User Story 1

- [X] T012 [US1] Update `main/instance/InstanceChecker.kt`: `check(input, certificateAlias)` builds the
  candidate client with `HttpClients.withCertificate` for the normalised address (research.md R4).
- [X] T013 [US1] Update `main/instance/InstanceRepository.kt` and `CertificateChoice` usage:
  `save(url, alias)` writes the address and the choice together; `certificateAlias` flow reads the
  alias for the saved address (research.md R7).
- [X] T014 [US1] Update `main/welcome/InstanceSheetViewModel.kt`: `certificateAlias` and
  `showCertificate` in `InstanceSheetState`, `onCertificateChosen(alias)`, `save()` passes the alias to
  the checker and saves it with the address; the open state loads the saved alias.
- [X] T015 [US1] Create the `KeyChain` adapter in `main/network/ClientCertificates.kt`
  (`KeyChainCertificates(context)`: `getPrivateKey`, `getCertificateChain`; returns null when absent)
  and wire `MonicaApplication.kt`: build the key manager, the shared client with it, and load the
  stored selection **before** `sessionManager.load()` in the same coroutine (research.md R3); replace
  the selection when the sheet saves.
- [X] T016 [US1] Update `main/welcome/InstanceSheet.kt`: a "Client certificate" row (label, value
  "None" or the alias, tap to choose, a remove action) shown when `showCertificate`; the stateful
  entry launches `KeyChain.choosePrivateKeyAlias` with the instance host and port and sends the
  result to `onCertificateChosen`; the explanation of FR-010 under the row. Strings in EN and FR.
  Previews: none chosen, chosen, hidden, error, light and dark, large font.
- [X] T017 [US1] Run T009-T011 and the whole `testDebugUnitTest`; all green.

**Checkpoint**: a certificate-protected instance can be saved, signed in to and used.

---

## Phase 4: User Story 2 - Clear messages when the certificate is the problem (Priority: P1)

**Goal**: every refusal is worded as a certificate problem, and none ends the session.

**Independent Test**: the three servers (no certificate accepted, wrong certificate, unavailable
alias) produce the three errors in the sheet and on signed-in screens, and the session stays.

### Tests for User Story 2

- [X] T018 [P] [US2] Write failing tests in `test/auth/AuthErrorTest.kt` (create it if absent) for
  `AuthError.from` (research.md R5): a handshake alert without a certificate-validation cause maps to
  required (no alias) or rejected (alias); a `CertPathValidatorException` cause stays `Certificate`
  (server's own certificate); timeouts and unreachable are unchanged.
- [X] T019 [P] [US2] Write failing tests in `test/instance/InstanceCheckerTest.kt`: a `400`, `403`,
  `495` or `496` non-Monica answer to the status request is `CertificateRequired` without alias and
  `CertificateRejected` with one; the same codes elsewhere keep their meaning; an alias the store no
  longer holds gives `CertificateUnavailable` before any request.
- [X] T020 [P] [US2] Write failing tests in `test/auth/SessionManagerTest.kt`: a certificate error
  while renewing or calling the API leaves the session signed in, calls neither `logOut` nor the
  offline copy's erase, and the next call after the certificate works succeeds (FR-008, SC-004).
- [X] T021 [P] [US2] Write failing tests in `test/welcome/InstanceSheetViewModelTest.kt`: each of the
  three errors is the sheet's `error`, `failedAttempts` increases so it is announced again, the saved
  instance, session and alias are untouched (spec User Story 2, scenario 4).

### Implementation for User Story 2

- [X] T022 [US2] Implement the mapping in `main/auth/AuthError.kt` and
  `main/instance/InstanceChecker.kt` (the status codes and the missing alias check), passing whether an
  alias was selected; make T018-T019 pass.
- [X] T023 [US2] Route the new errors in `main/auth/SessionManager.kt` and `main/network/ApiClient.kt`
  like `Unreachable` (connection errors, no sign-out); make T020 pass.
- [X] T024 [US2] Show the error and its "Choose a certificate" action in `main/welcome/InstanceSheet.kt`
  (announced as the existing sheet errors are) and make T021 pass. Signed-in screens already show
  `AuthError.message`; add a preview of each message.

**Checkpoint**: every refusal case tells the person the certificate is the cause.

---

## Phase 5: User Story 3 - Change or remove the certificate (Priority: P2)

**Goal**: pick another certificate or remove it without signing in again.

**Independent Test**: with a saved certificate, choosing another then removing it changes what each
request presents, and the session stays.

### Tests for User Story 3

- [X] T025 [P] [US3] Write failing tests in `test/welcome/InstanceSheetViewModelTest.kt`: with the same
  address, choosing another alias and saving checks with the new one, saves it, keeps the session signed
  in and does not show the switch warning; `removeCertificate()` clears the alias and, saved, the
  selection presents nothing; a failed check keeps the previous alias.
- [X] T026 [P] [US3] Write failing test in `test/auth/InstanceCertificateJourneyTest.kt`: after the
  change, the next request carries the new certificate and, after the removal, none.

### Implementation for User Story 3

- [X] T027 [US3] Implement `removeCertificate()` in `main/welcome/InstanceSheetViewModel.kt`; make the
  same-address save update only the alias and the in-memory selection (no sign-out); wire the remove
  action in `main/welcome/InstanceSheet.kt` (own name, 48 dp, TalkBack announces the change).
- [X] T028 [US3] Run T025-T026; all green.

**Checkpoint**: certificates can be renewed or dropped.

---

## Phase 6: User Story 4 - A certificate belongs to one instance only (Priority: P2)

**Goal**: the certificate never reaches another host, and the hosted service never shows the choice.

**Independent Test**: with a recording server, switching instance or restoring the default never sends
the certificate, and the sheet shows "None" or no row.

### Tests for User Story 4

- [X] T029 [P] [US4] Write failing tests in `test/auth/InstanceIsolationTest.kt`: saving instance B
  clears the choice of A (stored and in memory); a request to B never carries it; a response for A
  arriving after the switch is discarded and the certificate was not presented to B; sign-out alone keeps
  the choice.
- [X] T030 [P] [US4] Write failing tests in `test/welcome/InstanceSheetViewModelTest.kt`: typing the
  hosted address, or `resetDraft()`, sets `showCertificate = false` and drops a chosen alias; typing a
  self-hosted address brings the row back as `None`; an `http://` address hides it; saving the hosted
  address stores no alias.

### Implementation for User Story 4

- [X] T031 [US4] Update `main/instance/InstanceRepository.kt` (`setUrl`/`save` clear the stored choice
  when the address changes, research.md R7), `main/welcome/InstanceSheetViewModel.kt` (`showCertificate`
  from `showsCertificateChoice`, drop the alias when hidden), and `MonicaApplication.kt` (selection
  follows the saved address); make T029-T030 pass.

**Checkpoint**: isolation of the certificate holds, and the hosted service never sees the row.

---

## Phase 7: Polish & Cross-Cutting Concerns

- [X] T032 [P] Update `docs/FEATURES.md` with the feature (skill `feature-documentator`) and `README.md`
  / `docs/` where sign-in against a self-hosted instance is described (certificate, browser note).
- [X] T033 [P] Add KDoc explaining *why* on `ClientCertificates`, the key manager (fail closed, host
  and port match) and the error mapping (research.md R5), without secrets in any comment or log.
- [X] T034 Run the `accessibility-reviewer` agent on `welcome/InstanceSheet.kt` and its resources, fix
  what it reports, and record how it was checked with TalkBack and Accessibility Scanner for the PR.
- [X] T035 Run `./gradlew spotlessApply lintDebug testDebugUnitTest koverVerifyDebug assembleDebug`;
  all green, coverage of non-UI code at 80% or more.
- [ ] T036 Check by hand the scenarios of `quickstart.md` (1 to 9) on an emulator or phone, in
  particular step 6 (peer host known under Conscrypt, research.md R2); note any difference in
  `research.md`.

---

## Dependencies & Execution Order

- Phase 1 then Phase 2 (T002, T003, T004, T008 in parallel; T005 needs T004, T006 needs T005, T007
  needs T006).
- US1 needs Phase 2. US2 needs US1's checker and sheet (T012, T014, T016). US3 and US4 need US1 and
  can run in parallel with each other and with US2 after it.
- Within a story: tests first and failing, then code, then the screen.
- Polish last; T036 needs a device.

## Parallel Example

```text
Phase 2: T002 + T003 + T004 + T008
US1:     T009 + T010 + T011 (tests)
US2:     T018 + T019 + T020 + T021 (tests)
US3/US4: T025, T026, T029, T030 (tests, different stories)
```

## Implementation Strategy

- **MVP**: Phase 1, 2 and User Story 1 (certificate chosen, saved, used). It already unblocks the
  issue, but ship it with User Story 2: without precise messages a refusal looks like a dead server.
- Then US4 (isolation, a security rule) before US3 (comfort), and polish.
