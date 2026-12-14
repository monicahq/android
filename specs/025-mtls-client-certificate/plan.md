# Implementation Plan: Client certificate (mTLS) for an instance

**Branch**: `2026-12-14-mtls-client-certificate` | **Date**: 2026-12-14 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `specs/025-mtls-client-certificate/spec.md`

## Summary

A person with a self-hosted instance behind an mTLS proxy picks a certificate from Android's user
certificate store in the instance sheet. The app keeps only its alias, asks the system (`KeyChain`)
for the key at connection time, and presents it only to the saved instance's host and port. The
shared OkHttp client gets a key manager fed by an in-memory selection; the instance check builds a
client for the *candidate* certificate so nothing is saved before it works. TLS refusals and
proxy refusals are mapped to three new errors (required, rejected, unavailable) that are not session
errors. No new library, no new module, no API change.

## Technical Context

**Language/Version**: Kotlin (AGP 9 built-in), JDK 21

**Primary Dependencies**: none new. OkHttp 5.5.1 (already used) and the platform's
`android.security.KeyChain`. `okhttp-tls` and `mockwebserver3` (already test dependencies) give the
JVM tests a real server that requires a client certificate.

**Storage**: DataStore Preferences `auth` (already excluded from cloud backup and device transfer):
keys `client_certificate_alias` and `client_certificate_instance`. The certificate and its key
never leave the system store.

**Testing**: JUnit 4 JVM tests in `app/src/test`, fakes for the system store; a real TLS handshake
against `mockwebserver3` with `requireClientAuth` for the key manager and the error mapping.

**Target Platform**: Android, minSdk 28, targetSdk 37

**Project Type**: mobile app (single `app` module)

**Performance Goals**: no visible cost: the key is read once per handshake, on OkHttp's threads.

**Constraints**: never present the certificate to another host; fail closed when the peer host is
unknown; no secret in logs; no `!!`; strings in EN and FR.

**Scale/Scope**: one new package-level file group in `network/`, small changes in `instance/`,
`auth/AuthError.kt`, `welcome/` (sheet and ViewModel), `MonicaApplication`, strings, docs.

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| Principle | Status | How |
|-----------|--------|-----|
| I Simplicity | Pass | No library or module. One interface (`ClientCertificates`) is needed to test without a device (two consumers: the real `KeyChain` one and the fake). |
| II Official practices | Pass | `KeyChain` is the documented API for user certificates; state in `InstanceSheetState`; DataStore; dispatchers injected. |
| III Unit tested | Pass | Every new class has JVM tests, including a real handshake (see Testing). The `KeyChain` adapter is a thin shell excluded from the logic. |
| IV Thin UI | Pass | The sheet only draws state and forwards two events (choose, remove). The chooser launch lives in the stateful entry. |
| V Native only | Pass | |
| VI Multilingual | Pass | New strings in `values` and `values-fr`; `StringResourcesParityTest` guards it. |
| VII Accessible | Pass, to verify | Row with name, role, state; remove action with its own label and 48 dp target; errors announced like existing sheet errors; `accessibility-reviewer` before the PR. |
| VIII Offline | Pass | Reads nothing from the instance; the choice is a local setting. Not erased by session end (it holds no personal data and belongs to the instance); erased with an instance change. Recorded in the spec. |

No violation: Complexity Tracking stays empty. Re-checked after design: unchanged.

## Project Structure

### Documentation (this feature)

```text
specs/025-mtls-client-certificate/
├── plan.md
├── research.md
├── data-model.md
├── quickstart.md
├── contracts/
│   └── internal-interfaces.md
└── tasks.md             # /speckit-tasks
```

### Source Code (repository root)

```text
app/src/main/java/com/monicahq/android/
├── network/
│   ├── ClientCertificates.kt        # NEW  interface + KeyChain adapter (system store)
│   ├── ClientCertificateKeyManager.kt # NEW  presents the key only to the selected host:port
│   └── HttpClients.kt               # MOD  create(selection) and withCertificate(...) helpers
├── instance/
│   ├── CertificateChoice.kt         # NEW  alias + owning instance, in the `auth` DataStore
│   ├── InstanceChecker.kt           # MOD  check(input, alias) uses a candidate client
│   └── Instance.kt                  # MOD  isDefaultInstance(url)
├── auth/AuthError.kt                # MOD  CertificateRequired / Rejected / Unavailable
├── welcome/
│   ├── InstanceSheet.kt             # MOD  certificate row, chooser lambda
│   └── InstanceSheetViewModel.kt    # MOD  draft alias, choose/remove, save with alias
├── MonicaApplication.kt             # MOD  wiring, selection loaded before session load
└── res/values{,-fr}/strings.xml     # MOD

app/src/test/java/com/monicahq/android/
├── network/ClientCertificateKeyManagerTest.kt   # NEW real handshake
├── instance/CertificateChoiceTest.kt            # NEW
├── instance/InstanceCheckerTest.kt              # MOD certificate cases
├── auth/AuthErrorTest.kt (or existing)          # MOD mapping
├── welcome/InstanceSheetViewModelTest.kt        # MOD states and journeys
└── instance/InstanceIsolationTest.kt (auth/)    # MOD never presented to another host
```

**Structure Decision**: single `app` module, feature code next to what it extends (`network`,
`instance`, `welcome`), as for earlier features.

## Complexity Tracking

Empty: no deviation from the constitution.
