# Tasks: Default instance address my.monicahq.com

**Input**: Design documents from `specs/021-default-instance-url/`

**Prerequisites**: plan.md, spec.md, research.md, data-model.md, contracts/default-instance.md, quickstart.md

**Tests**: Required by the constitution (Principle III): JVM unit tests in `app/src/test`, written
first and failing before the change.

**Organization**: The three stories share one change, the default address in
`app/src/main/java/com/monicahq/android/instance/Instance.kt` (Phase 2). Each story phase then checks
its own path through the code that already reads `DEFAULT_INSTANCE_URL`.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies)
- **[Story]**: Which user story this task belongs to (US1, US2, US3)

## Phase 1: Setup

No setup: no new dependency, module or configuration (`buildConfig = true` is already on in
`app/build.gradle.kts`).

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: One default per build type, as in `contracts/default-instance.md` and
`data-model.md` (Instance.default (release), Instance.default (debug)).

- [X] T001 Write failing tests in `app/src/test/java/com/monicahq/android/instance/InstanceTest.kt`:
  replace `the default instance is Monica's hosted service` (asserting `https://monica.test`) with
  `release builds default to Monica's hosted service` (`defaultInstanceUrl(debug = false)` is
  `https://my.monicahq.com`), `debug builds default to the local test instance`
  (`defaultInstanceUrl(debug = true)` is `https://monica.test`), `unit tests run the debug default`
  (`DEFAULT_INSTANCE_URL` equals `defaultInstanceUrl(debug = true)`), and `typing the hosted address
  saves the default` (`normalizeInstanceUrl("my.monicahq.com/", allowHttp = false)` is
  `defaultInstanceUrl(debug = false)`)
- [X] T002 Implement in `app/src/main/java/com/monicahq/android/instance/Instance.kt`: add
  `const val HOSTED_INSTANCE_URL = "https://my.monicahq.com"`, `const val LOCAL_INSTANCE_URL =
  "https://monica.test"`, `fun defaultInstanceUrl(debug: Boolean): String`, and turn
  `DEFAULT_INSTANCE_URL` into `val DEFAULT_INSTANCE_URL = defaultInstanceUrl(BuildConfig.DEBUG)`
  (import `com.monicahq.android.BuildConfig`); rewrite its KDoc (no more "my.monicahq.com later");
  keep `normalizeInstanceUrl` returning `DEFAULT_INSTANCE_URL` for an empty field (research.md R1, R2)
- [X] T003 Run `./gradlew testDebugUnitTest --tests 'com.monicahq.android.instance.*'` and check T001 passes

**Checkpoint**: The default is right for both build types; every caller follows without change.

---

## Phase 3: User Story 1 - Log in to the hosted service without typing an address (Priority: P1) 🎯 MVP

**Goal**: A fresh install shows `my.monicahq.com` and "Log in" opens its sign-in page.

**Independent Test**: quickstart.md, "By hand" step 2 (Log in).

- [X] T004 [P] [US1] Check `app/src/test/java/com/monicahq/android/instance/InstanceRepositoryTest.kt`
  (nothing saved → `DEFAULT_INSTANCE_URL`) and `app/src/test/java/com/monicahq/android/welcome/WelcomeViewModelTest.kt`
  (initial `instanceUrl` is `DEFAULT_INSTANCE_URL`) still pass unchanged; add no release-specific
  assertion there (the release value is covered by T001)
- [X] T005 [P] [US1] Add a test to `app/src/test/java/com/monicahq/android/instance/InstanceRepositoryTest.kt`:
  an address saved before (`https://monica.example.com`) is still returned, proving FR-004 (no migration, research.md R3)

**Checkpoint**: Sign-in uses the default with nothing saved, and a saved address wins.

---

## Phase 4: User Story 2 - Create an account on the hosted service (Priority: P1)

**Goal**: "Create an account" on a fresh install opens the registration page of `my.monicahq.com`.

**Independent Test**: quickstart.md, "By hand" step 2 (Create an account).

- [X] T006 [US2] Confirm in `app/src/main/java/com/monicahq/android/welcome/WelcomeViewModel.kt` and
  `app/src/main/java/com/monicahq/android/auth/SignInManager.kt` that registration reads the same
  instance address as sign-in (no separate default to change); no code change expected

**Checkpoint**: Registration follows the same address as sign-in.

---

## Phase 5: User Story 3 - Return to the hosted service from a self-hosted instance (Priority: P2)

**Goal**: "Reset to default" and an empty field lead to the default address.

**Independent Test**: quickstart.md, "By hand" step 3.

- [X] T007 [US3] Check `app/src/test/java/com/monicahq/android/welcome/InstanceSheetViewModelTest.kt`
  ("Reset to default" puts `DEFAULT_INSTANCE_URL` in the draft) still passes unchanged

**Checkpoint**: All three stories work through the one default.

---

## Phase 6: Polish & Cross-Cutting Concerns

- [X] T008 [P] Replace the example `app.monicahq.com` with `my.monicahq.com` in the translator comment
  of `welcome_instance` in `app/src/main/res/values/strings.xml` (FR-006)
- [X] T009 [P] Replace `app.monicahq.com` with `my.monicahq.com` in the preview of
  `app/src/main/java/com/monicahq/android/welcome/InstanceSheet.kt` (`switchFrom`) and of
  `app/src/main/java/com/monicahq/android/account/SettingsMenuDrawer.kt` (`instanceUrl`) (FR-006)
- [X] T010 [P] Replace the example `app.monicahq.com` with `my.monicahq.com` in
  `app/src/test/java/com/monicahq/android/instance/InstanceTest.kt` (host tests) and
  `app/src/test/java/com/monicahq/android/welcome/HighlightTest.kt` (FR-006)
- [X] T011 [P] Add the entry to `docs/FEATURES.md` with the `feature-documentator` skill: release
  builds now use the hosted service `my.monicahq.com` by default
- [X] T012 Run the `definition-of-done` checks: `./gradlew spotlessApply lintDebug testDebugUnitTest
  koverVerifyDebug assembleDebug assembleRelease`
- [ ] T013 (pending: no emulator connected on 2026-12-10) Check by hand with a debug build on the emulator: fresh install shows `monica.test` and
  "Log in" reaches the local instance (quickstart.md step 1)

---

## Dependencies & Execution Order

- Phase 2 (T001 → T002 → T003) blocks every story.
- US1, US2 and US3 are independent once Phase 2 is done; they only check existing paths.
- Polish (T008–T011) can run any time after T002; T012 and T013 come last.

### Parallel Opportunities

- T004 and T005 (US1) in parallel; T006 and T007 alongside them.
- T008, T009, T010 and T011 touch different files and run in parallel.

```text
After T003:
  T004 [US1] | T005 [US1] | T006 [US2] | T007 [US3] | T008 | T009 | T010 | T011
Then: T012 → T013
```

## Implementation Strategy

### MVP First

1. Phase 2 (T001–T003): the default is right; User Story 1 already works.
2. Validate with quickstart.md step 2.

### Incremental Delivery

Stories 2 and 3 need no code of their own; they are checks. Polish then makes examples and docs
consistent. One pull request for the whole feature.
