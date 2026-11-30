---
name: tests
description: Conventions for writing unit tests in this Android app, which has no UI tests. Use when the user wants to create or modify tests, including test structure, naming conventions, fakes and coroutines.
---

# Tests

- You MUST read and follow `docs/testing.md` and principles III and IV of
  `.specify/memory/constitution.md`.
- Unit tests live in `app/src/test`, in the same package as the class they test. A test class is
  named after the class it tests: `ContactsViewModelTest`.
- You MUST NOT write Compose UI tests, Espresso or end-to-end UI tests: the app has none
  (principle IV). Cover what a screen shows through its ViewModel's `UiState`. `app/src/androidTest`
  only holds tests of code that needs a device and has no UI (Keystore, SQLCipher, Room).
- Test names describe the behaviour with backticks:
  `` fun `emits Error when the repository fails`() ``. For instrumented tests, where backticks with
  spaces are not allowed on older APIs, use camelCase: `aChangedValueIsRefused`.
- One behaviour per test, structured as arrange / act / assert, separated by a blank line.
- You MUST use fakes (hand-written in-memory implementations of the repository or data source
  interface) instead of mocking frameworks. Fakes live in the test source set, next to the tests.
- Coroutines: use `runTest` and inject a `StandardTestDispatcher` / `UnconfinedTestDispatcher`.
  Set `Dispatchers.Main` with a JUnit rule when testing a `ViewModel`. Never use `Thread.sleep`
  or real delays.
- A `ViewModel` test covers every `UiState` it can emit and every event it handles.
- Every screen state a spec defines is asserted by a ViewModel test, and every user journey by
  ViewModel and repository tests chaining its steps against `FakeMonica`.
- You MUST NOT test generated code, Android framework behaviour, or trivial data classes with no
  logic of their own.
- A bug fix starts with a test that fails without the fix.
