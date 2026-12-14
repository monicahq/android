# Monica Android

The Android version of the Monica web app ([monicahq/monica](https://github.com/monicahq/monica),
usually checked out next to this repo in `../monica`). Kotlin, Jetpack Compose, Material 3.

- Goal: every feature of the web app over time, plus mobile-specific ones.
- The server is the source of truth. The app uses only its JSON API (`/api/v1`, Sanctum tokens,
  OpenAPI at `/docs/api/v1/openapi`). Missing endpoint? It is added to the Monica API first.
- Same concepts and words as the web app (account, vault, contact, reminder, template...).
- Before specifying a feature, read how the web app does it: screens, `routes/api.php`,
  `resources/docs/api` and wording in the Monica repo.

**The rules live in `.specify/memory/constitution.md`. Read it before planning or writing code.**
Summary of what it demands:

1. **Simple**: simplest correct code. No abstraction, library or module without a concrete need.
2. **Official Android practices**: Compose + `ViewModel` exposing one `StateFlow<UiState>`
   (UDF), stateless screen composables, repositories as single source of truth, coroutines/Flow
   with injected dispatchers, strings in resources, no `!!`. See `docs/architecture.md`.
3. **Unit tested**: every ViewModel, repository and non-UI class has JVM tests in `src/test`,
   using fakes. Bug fixes start with a failing test. See `docs/testing.md`.
4. **No UI tests**: no Compose UI or end-to-end UI tests (too slow). Screens stay thin and
   stateless; every state and journey is covered by ViewModel/repository unit tests, plus previews
   and a check by hand. `src/androidTest` only holds non-UI device tests (Keystore, SQLCipher).
5. **Native only**: no KMP, Compose Multiplatform, Flutter, RN or WebView UI. iOS is separate.
6. **Multilingual**: every text in string resources; English default and fallback, French too.
7. **Accessible (mandatory)**: WCAG 2.2 AA on mobile, `accessibility-reviewer` agent,
   Accessibility Scanner and TalkBack checked. See `docs/accessibility.md` and the `accessibility` skill.
8. **Readable offline**: every screen showing instance data shows its last copy offline, says it
   is not up to date, and its copy is encrypted, per instance and account, never backed up, erased
   at every session end and after 30 days without contact. Writes stay online. Applies to features
   specified after `specs/004-offline-reading`; exceptions (server search, billing, admin) are named
   in the spec.

## Stack
- AGP 9 with built-in Kotlin (do not add `org.jetbrains.kotlin.android`), Compose compiler plugin
- Dependency versions only in `gradle/libs.versions.toml`
- `com.monicahq.android`, minSdk 28, compileSdk 37.2, targetSdk 37, JDK 21 via `mise.toml`

## Before considering a change done
Follow the `definition-of-done` skill. In short:
```sh
./gradlew spotlessApply lintDebug testDebugUnitTest koverVerifyDebug assembleDebug
./gradlew connectedDebugAndroidTest   # when Keystore/SQLCipher code changed and a device is available
```
CI (`.github/workflows/ci.yml`) runs all of these plus the non-UI instrumented tests on an emulator, and a
SonarQube Cloud analysis (job `Analysis`, settings in the `sonar { }` block of
`app/build.gradle.kts`) whose failed quality gate blocks the merge.

Every file carries its licence notice (AGPL-3.0-or-later, [REUSE](https://reuse.software), job
`Licence notices (REUSE)`): `spotlessApply` writes it into Kotlin files; a new XML or `docs/` file
copies the `SPDX` comment of a neighbour; a file that cannot hold a comment is listed in `REUSE.toml`.

**Store changelog (every change a person using the app will notice)**: in the same commit, update
the changelog of the next release, in English and in French:
`fastlane/metadata/android/{en-US,fr-FR}/changelogs/<N>.txt`, where `<N>` is the next `versionCode`,
that is the number of `v*` tags (`git fetch --tags; git tag -l 'v*' | wc -l`). Create the file when
it does not exist, amend it otherwise. Plain text, what people can now do, no commit or pull
request number, 500 characters at most (`wc -m`). Do it without being asked; the release workflow
does not write this file. Changes nobody using the app sees (CI, docs, refactoring) leave it alone.

## Commits
NEVER commit or push to `main`: always a dated branch and a pull request (enforced by a GitHub
ruleset and `.claude/hooks/block-push-to-main.sh`). Follow the `commits` skill: Conventional Commits `type(scope): sentence`, branches
`YYYY-MM-DD-name`, and NEVER mention Claude, AI or an assistant in commits, PRs or comments
(no `Co-Authored-By` trailer).

## Skills
- `definition-of-done`: checklist before every commit and PR
- `commits`: commit messages and branches
- `pull-requests`: pull request titles and descriptions
- `tests`: how to write unit tests
- `accessibility`: accessibility rules for every screen; agent `accessibility-reviewer` reviews a change
- `feature-documentator`: keep `docs/FEATURES.md` up to date after every feature
- `take-screenshot`: capture the app on an emulator when asked (not required for pull requests)
- Spec Kit extensions: `speckit-bug-*` (bug triage), `speckit-assess-*` (evaluate an idea
  before specifying it), `speckit-archive-run` (archive a merged spec), `speckit-companion-*`

## Workflow
Spec Kit: `/speckit-specify` → `/speckit-clarify` → `/speckit-plan` → `/speckit-tasks` →
`/speckit-implement`. `/speckit-specify` always starts with the `speckit-branch-start` hook, which
updates `main` and creates a `YYYY-MM-DD-name` branch from it (local extension in
`tools/spec-kit/branch`). If it refuses (uncommitted changes, existing branch), stop and ask. Specs go in `specs/`. Update `README.md` / `docs/` when a feature changes
how the app is built, configured or used.
