<!--
SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
SPDX-License-Identifier: AGPL-3.0-or-later
-->

# Testing

Every change ships with unit tests (see the constitution, principles III and IV). The app has **no
UI tests**: no Compose UI tests and no end-to-end tests driving `MainActivity`. They were too slow for
what they caught. Screens stay thin, so what they show is decided, and tested, in their ViewModel.

| Kind | Location | Runs on | Covers | Command |
|------|----------|---------|--------|---------|
| Unit | `app/src/test` | JVM | ViewModels, repositories, mappers, any non-UI logic | `./gradlew testDebugUnitTest` |
| Device (non-UI) | `app/src/androidTest` | Emulator/device | Only code that needs Android: the Keystore, SQLCipher, Room | `./gradlew connectedDebugAndroidTest` |

## Unit tests

- One test class per production class, same package.
- Use **fakes** (simple in-memory implementations), not mocking frameworks.
- Use `kotlinx-coroutines-test` (`runTest`, `StandardTestDispatcher`) and inject the test dispatcher.
- Test every `UiState` a ViewModel can emit and every event it handles.
- Fixing a bug? Write the failing test first.

```kotlin
class ContactsViewModelTest {
    @Test
    fun `emits Success when the repository returns contacts`() = runTest {
        val repository = FakeContactsRepository(contacts = listOf(aContact()))
        val viewModel = ContactsViewModel(repository)

        assertEquals(ContactsUiState.Success(listOf(aContact())), viewModel.uiState.first { it !is ContactsUiState.Loading })
    }
}
```

## Screens

- No Compose UI tests and no end-to-end UI tests. Do not add `createComposeRule`, Espresso or
  UI Automator tests.
- A screen composable only draws its `UiState` and forwards events. Every decision (what to show,
  when, which message, what a tap does) is in the ViewModel or in a pure function of its own file,
  and tested on the JVM.
- Every state a spec defines is asserted by a ViewModel test on the `UiState` producing it.
- Every user journey is covered by ViewModel and repository tests chaining its steps against
  `FakeMonica` / `TestGraph`.
- Every screen has `@Preview`s of its states, in light and dark, and is checked by hand on an
  emulator before a pull request, including the accessibility checks of
  [accessibility.md](accessibility.md).

## Coverage

Kover measures the unit tests' line coverage of non-UI code and fails under 80%
(`app/build.gradle.kts`). Composables, `*Screen.kt` files, previews, `MainActivity` and the theme
are excluded: they hold no logic. So keep logic out of screen files: a pure function
a screen needs (like `welcome/Highlight.kt`) goes in its own file, with its own unit test.

## Languages

`StringResourcesParityTest` fails when a key or a placeholder is missing in one of the
`values-*/strings.xml` files. Check a screen in French with a `@Preview(locale = "fr")` or the
per-app language setting.

## ViewModels

- `MainDispatcherRule` (in `src/test`) runs `viewModelScope` on a test dispatcher.
- Collect `uiState` in `backgroundScope` before checking `uiState.value`, as the screen does
  (`SharingStarted.WhileSubscribed` only starts with a collector). See `WelcomeViewModelTest`.
- `FakePreferencesDataStore` replaces DataStore in memory; repository tests use a real DataStore in
  a `TemporaryFolder`.

## Talking to Monica

- `FakeMonica` (in `src/test`) is a Monica on MockWebServer: status, OAuth description, token
  endpoint with rotating refresh tokens, revocation and `/api/v1/me`, with per-path overrides and
  every request recorded. It can be served under a path (`FakeMonica(basePath = "/monica")`).
  `TestGraph` wires the app's objects as `MonicaApplication` does, with a clock tests move.
- Isolation tests run two `FakeMonica`s with different token prefixes and check that the second
  never receives anything from the first.

## The offline copy

- On the JVM, `FakeOfflineCopy` (in `src/test`) replaces the encrypted database with the same rules:
  owner check on writes, the 30-day and clock checks on opening, `SyncRule` for updates. `TestGraph`
  wires it; `leaveOnDisk(...)` pretends an earlier run left a copy, and `onErase` lets a test check
  the app's state at the moment of the erasure (never already signed out).
- The real database (SQLCipher, the Keystore, the files) is tested on a device in
  `androidTest/offline/OfflineDatabaseTest`: order, owner check, encryption at rest, the
  `noBackupFilesDir` location, erasure, a lost key, a restart.
- A later schema version comes with a `MigrationTestHelper` test (add `room-testing` back to
  `androidTestImplementation`) against the JSON in `app/schemas/`.

## Running locally

```sh
./gradlew testDebugUnitTest                 # fast, run all the time
./gradlew koverVerifyDebug                  # coverage gate; koverHtmlReportDebug for the report
./gradlew connectedDebugAndroidTest         # Keystore and SQLCipher; needs an emulator or a device
```

Reports land in `app/build/reports/`. CI runs both suites on every pull request.
