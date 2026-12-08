---

description: "Task list for the settings menu and the Profile screen"
---

# Tasks: Settings Menu and Profile

**Input**: Design documents from `specs/017-settings-menu-profile/`

**Prerequisites**: plan.md, spec.md, research.md, data-model.md, contracts/monica-api.md,
contracts/screen.md, quickstart.md

**Tests**: Required by the constitution (Principle III): every repository call, every view model
state and event, every pure function. In each phase, tests come before the code they cover. No UI
tests (Principle IV). Story 0 is covered by Monica's own feature tests.

**Organization**: by user story, in the spec's order: US0 the Monica API (prerequisite), US1 the menu
(P1), US2 the name (P1), US3 the photo (P2), US4 the email (P2), US5 the deletion (P3), US6 offline
(P3).

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies on incomplete tasks)
- **[Story]**: US0 to US6

---

## Phase 1: Setup

- [X] T001 [P] Add every English string of research.md R10 to app/src/main/res/values/strings.xml (keys `settings_*`, `profile_*`, `account_deleted`, `auth_error_too_many`). Group captions are written in capitals in the string itself, not with `textAllCaps`.
- [X] T002 [P] Add the French of every string of T001 to app/src/main/res/values-fr/strings.xml, from research.md R10 (`StringResourcesParityTest` must pass)
- [X] T003 [P] Add the vector drawables of research.md R11 to app/src/main/res/drawable/: ic_menu.xml, ic_lock.xml, ic_file.xml, ic_calendar_repeat.xml, ic_list.xml, ic_relationship.xml, ic_tag.xml, ic_hash.xml, ic_coin.xml, ic_sign_out.xml. Draw each from the Monica design system glyph of the same name (`../monica` icon set), with the existing header comment, 16 dp, tinted by the theme.

---

## Phase 2: User Story 0 - The Monica API manages the person's own profile (Priority: P1, prerequisite)

**Goal**: the five endpoints and four attributes of contracts/monica-api.md, in `../monica`, on its own dated branch and pull request.

**Independent Test**: `php artisan test --filter=Me` plus `BuildOpenApiDocumentTest` and `RouteProtectionTest` pass. The steps of spec.md Story 0 work with a token.

- [X] T004 [US0] In ../monica, create a dated branch from an up-to-date `main`, following Monica's own commit and branch rules
- [X] T005 [US0] Write the failing feature tests in ../monica/tests/Feature/Controllers/Api/: MePhotoControllerTest (show 96/192, 404 on other sizes or no photo, update 200 and 422 cases, 404 with the file-upload flag off, destroy), MeEmailControllerTest (wrong password, no password, invalid, taken, success clears email_verified and sends the confirmation, throttled after 5), MeDestroyTest (wrong password, no password, ProviderUnreachable/AccountDeletionFailed → 422 on `account` with nothing deleted, success 204 then the token answers 401), additions to MeControllerTest for `has_photo`, `has_password`, `uploads_available`, `has_subscription` and `links.photo`
- [X] T006 [US0] Add the four attributes and `links.photo` to ../monica/app/Http/Resources/UserResource.php, per data-model.md Monica section
- [X] T007 [US0] Create ../monica/app/Http/Controllers/Api/MePhotoController.php (show, update, destroy), reusing UpdateUserPhoto and DestroyUserPhoto and the web PhotoController's rules and serving
- [X] T008 [US0] Create ../monica/app/Http/Controllers/Api/MeEmailController.php: the password checked through `App\Actions\ConfirmPassword`, then the web's email rules, then `UpdateUserProfile`
- [X] T009 [US0] Add `destroy` to ../monica/app/Http/Controllers/Api/MeController.php: the password checked as in T008, then `DestroyAccount`, then 204
- [X] T010 [US0] Register the routes in ../monica/routes/api.php inside the authenticated group: `me/photo/{size}`, `POST me/photo` with `flag:file-upload`, `DELETE me/photo`, `PUT me/email` and `DELETE me`, the last two with `throttle:confirm-password`. List the password-guarded ones in RouteProtectionTest.
- [X] T011 [US0] Add the "Your account has no password…" message to ../monica/lang/en.json and lang/fr_FR.json (research.md R10 `profile_no_password` wording)
- [X] T012 [US0] Document the attributes and the five sections in ../monica/resources/docs/api/03-profile.php (rate limits, body params, returns, errors, `'flag' => ['file-upload']` on the upload) until BuildOpenApiDocumentTest passes
- [X] T013 [US0] Run Monica's definition of done, then commit and open its pull request

---

## Phase 3: Foundational (Blocking Prerequisites)

**Purpose**: the person's stored profile, the API client and the repository every story uses.

- [X] T014 [P] Test in app/src/test/java/com/monicahq/android/auth/AuthStoreTest.kt that a stored session saved without the new fields still decodes, with the defaults of data-model.md `SignedInUser.firstName`, `SignedInUser.lastName`, `SignedInUser.emailVerified`, `SignedInUser.syncedAt`
- [X] T015 Add the fields `firstName`, `lastName`, `emailVerified`, `syncedAt` to `SignedInUser` in app/src/main/java/com/monicahq/android/auth/AuthStore.kt, per data-model.md `SignedInUser`
- [X] T016 [P] Test in app/src/test/java/com/monicahq/android/network/ApiClientTest.kt: `me()` reads the first and last name, `email_verified`, `has_photo`, `has_password`, `uploads_available`, `has_subscription` and `links.photo`, and an older answer without them; 429 maps to `AuthError.TooManyRequests`; `deleteWith(path, json)` sends a DELETE with a JSON body
- [X] T017 Extend app/src/main/java/com/monicahq/android/network/ApiClient.kt: `me()` returns the user plus `photoUrl` and `ProfileFeatures` (data-model.md `Profile.features`, research.md R5), 429 → `AuthError.TooManyRequests` (add it, with its string, to app/src/main/java/com/monicahq/android/auth/AuthError.kt), and `deleteWith(path, jsonBody, parse)`. Keep `SessionManager.signIn` compiling with the new `me()`.
- [X] T018 [P] Test in app/src/test/java/com/monicahq/android/auth/SessionManagerTest.kt: `updateUser` saves and publishes the user only for the same user id and generation; `accountDeleted` erases the session and the offline copy, publishes `SignedOut(AccountDeleted)`, makes no revocation call and stores no pending revocation
- [X] T019 Add `updateUser(user)` and `accountDeleted()` and `SignOutReason.AccountDeleted` to app/src/main/java/com/monicahq/android/auth/SessionManager.kt (data-model.md "SessionManager additions", research.md R8)
- [X] T020 [P] Extend app/src/test/java/com/monicahq/android/FakeMonica.kt: a mutable profile (names, email, verified, photo, password, uploads, subscription, `oldInstance` switch), `GET`/`PUT /me`, `GET /me/photo/{size}`, `POST`/`DELETE /me/photo`, `PUT /me/email`, `DELETE /me` (revoking its tokens), 422 bodies of contracts/monica-api.md, and an optional 429 once the 5 attempts are exhausted
- [X] T021 Create app/src/main/java/com/monicahq/android/account/Profile.kt with `Profile` and `ProfileFeatures` (with `none`) of data-model.md
- [X] T022 [P] Test `ProfileRepository.refresh()` in app/src/test/java/com/monicahq/android/account/ProfileRepositoryTest.kt: 200 updates the stored user and `profile`; an older instance gives `ProfileFeatures.none`; offline gives a failure while `profile` keeps the stored user with `isCopy = true`; session ended
- [X] T023 Create app/src/main/java/com/monicahq/android/account/ProfileRepository.kt with `profile: StateFlow<Profile?>` and `refresh()` (data-model.md `ProfileRepository`, research.md R4), and add it to the graph in app/src/main/java/com/monicahq/android/MonicaApplication.kt and app/src/test/java/com/monicahq/android/TestGraph.kt

**Checkpoint**: the foundation is ready. Stories can start.

---

## Phase 4: User Story 1 - Open the settings menu from my account button (Priority: P1) 🎯 MVP

**Goal**: the drawer of contracts/screen.md "Settings menu" replaces the account sheet.

**Independent Test**: spec.md US1 scenarios. quickstart.md steps 1 to 3.

### Tests for User Story 1

- [X] T024 [P] [US1] Test `settingsMenu()` in app/src/test/java/com/monicahq/android/account/SettingsMenuTest.kt: four groups in the design's order, 17 entries with their labels and icons, only `Profile` built (data-model.md `SettingsEntry.built`)
- [X] T025 [P] [US1] Rewrite app/src/test/java/com/monicahq/android/account/AccountViewModelTest.kt for the menu: open and close; `openInstanceSettings` closes it; `askSignOut` closes it and asks; `setCurrent`; name, email and initials from the stored user; `refresh()` called once per session; everything forgotten when the session ends

### Implementation for User Story 1

- [X] T026 [P] [US1] Create app/src/main/java/com/monicahq/android/account/SettingsMenu.kt with `SettingsGroup`, `SettingsEntry` and `settingsMenu()` (data-model.md "Settings menu", research.md R2 and R11)
- [X] T027 [US1] Update app/src/main/java/com/monicahq/android/account/AccountViewModel.kt: `AccountUiState` of data-model.md (`menuOpen`, `current`, `email`, `photo`, `staleSince`; `sheetOpen` removed), its events, and one `ProfileRepository.refresh()` per signed-in session. Update its factory.
- [X] T028 [US1] Create app/src/main/java/com/monicahq/android/account/SettingsMenuDrawer.kt: the stateless drawer content of contracts/screen.md (header, captions as headings, built rows as `NavigationDrawerItem`, unbuilt rows disabled with "Coming soon", divider, Instance settings, Sign out), `SignOutDialog` moved from AccountSheet.kt, and light and dark previews (one with a long name and email)
- [X] T029 [US1] Delete app/src/main/java/com/monicahq/android/account/AccountSheet.kt and any strings only it used (check with grep)
- [X] T030 [US1] In app/src/main/java/com/monicahq/android/SignedInApp.kt, wrap the `NavHost` in `ModalNavigationDrawer` (`drawerState` driven by `account.menuOpen`, `gesturesEnabled = account.menuOpen`, `ModalDrawerSheet(drawerState)`), route every `onAccountClick` to `openMenu`, keep the sign-out dialog and the instance sheet, and add `ProfileDestination` (a stub screen until US2) opened from the Profile entry with `launchSingleTop`, setting `current = Profile` while it is on top (research.md R1, R3)

**Checkpoint**: the menu works. Profile opens (stub).

---

## Phase 5: User Story 2 - Change my name (Priority: P1)

**Goal**: the Profile screen with its top bar and the Details section.

**Independent Test**: spec.md US2 scenarios. quickstart.md steps 4 and 5.

### Tests for User Story 2

- [X] T031 [P] [US2] Test `ProfileRepository.saveName` in app/src/test/java/com/monicahq/android/account/ProfileRepositoryTest.kt: 200 updates the stored user (the menu name follows), 422 per field, offline
- [X] T032 [P] [US2] Test the pure rules in app/src/test/java/com/monicahq/android/account/ProfileTest.kt: `canSaveName` per data-model.md `ProfileUiState.firstName` / `ProfileUiState.lastName` and the "Validation" table (First name, Last name), unchanged, while saving, on a copy
- [X] T033 [P] [US2] Test in app/src/test/java/com/monicahq/android/account/ProfileViewModelTest.kt: Loading → Ready from the stored user, then fresh after refresh; Failed with no copy, then Try again; editing names; Save → `NameSaved`; 422 → `nameErrors`; offline save keeps the drafts

### Implementation for User Story 2

- [X] T034 [US2] Add `saveName(first, last)` to app/src/main/java/com/monicahq/android/account/ProfileRepository.kt (`PUT /me`, contracts/monica-api.md)
- [X] T035 [US2] Add `ProfileUiState`, `ProfileDialog`, `ProfileMessage`, `Work` and `canSaveName` to app/src/main/java/com/monicahq/android/account/Profile.kt (data-model.md `ProfileUiState`)
- [X] T036 [US2] Create app/src/main/java/com/monicahq/android/account/ProfileViewModel.kt: load, refresh, name events, save, messages; injected dispatcher; factory
- [X] T037 [US2] Create app/src/main/java/com/monicahq/android/account/ProfileScreen.kt: `ProfileRoute` and the stateless `ProfileScreen` of contracts/screen.md (top bar with the menu button, scrolling column, section titles as headings, Details section, snackbar, loading and failed states). Keep placeholders for the other sections. Add light and dark previews.
- [X] T038 [US2] Replace the stub destination with `ProfileRoute` in app/src/main/java/com/monicahq/android/SignedInApp.kt, its menu button calling `accountViewModel.openMenu`

**Checkpoint**: MVP complete (menu + Profile with the name).

---

## Phase 6: User Story 6 - Read my profile offline (Priority: P3, built with US2)

**Goal**: Principle VIII on the menu header and Profile.

**Independent Test**: spec.md US6 scenarios. quickstart.md step 9.

- [X] T039 [P] [US6] Test in ProfileViewModelTest.kt and AccountViewModelTest.kt (app/src/test/java/com/monicahq/android/account/): a failed refresh offline gives `staleSince` = data-model.md `SignedInUser.syncedAt`, and every `can*` is false with the offline message; the connection coming back and a refresh clear it
- [X] T040 [US6] Show `StaleNotice` under the drawer header and under Profile's top bar, and the "You need a connection to change your profile." line, in app/src/main/java/com/monicahq/android/account/SettingsMenuDrawer.kt and ProfileScreen.kt

---

## Phase 7: User Story 3 - Choose or remove my profile photo (Priority: P2)

**Goal**: the Profile photo section, with the photo shown in the drawer and on the account button.

**Independent Test**: spec.md US3 scenarios. quickstart.md step 6.

### Tests for User Story 3

- [X] T041 [P] [US3] Test `putPhoto` / `removePhoto` in ProfileRepositoryTest.kt: 200 updates the user and the photo address and drops the photo kept in memory; 422 on `photo`; 404 → `PhotoAnswer.UploadsOff`; offline
- [X] T042 [P] [US3] Test in ProfileViewModelTest.kt: picked photo checked per data-model.md "Validation" (Photo), with the too-big and wrong-type messages and nothing sent; Uploading → PhotoSaved; uploads off (data-model.md `ProfileFeatures.uploads`) disables Choose; remove asks, then Removing → PhotoRemoved; cancel; older instance disables the section
- [X] T043 [P] [US3] Test in AccountViewModelTest.kt that `photo` is fetched through `AvatarRepository` when the profile has a photo address and cleared when it has none

### Implementation for User Story 3

- [X] T044 [US3] Add `putPhoto(bytes, mediaType)` and `removePhoto()` to app/src/main/java/com/monicahq/android/account/ProfileRepository.kt, reusing `ApiClient.postFile` (field `photo`), `PhotoAnswer` and `AvatarRepository` (research.md R9)
- [X] T045 [US3] Add the photo events to app/src/main/java/com/monicahq/android/account/ProfileViewModel.kt (`photoPicked(uri)`, `askRemovePhoto`, `confirmRemovePhoto`), reusing `PhotoSource` and `checkPhoto`
- [X] T046 [US3] Add the photo to `AccountViewModel` (fetched through `AvatarRepository`) in app/src/main/java/com/monicahq/android/account/AccountViewModel.kt
- [X] T047 [US3] Draw the Profile photo section of contracts/screen.md in app/src/main/java/com/monicahq/android/account/ProfileScreen.kt (avatar 72, `PickVisualMedia(ImageOnly)`, Remove + dialog, progress announced, messages, help text), and the photo in the drawer header (SettingsMenuDrawer.kt) and on the account button (app/src/main/java/com/monicahq/android/vault/VaultChrome.kt, VaultsScreen.kt, and the People top bar)

---

## Phase 8: User Story 4 - Change my email address (Priority: P2)

**Goal**: the Email address section and the password dialog.

**Independent Test**: spec.md US4 scenarios. quickstart.md step 7.

### Tests for User Story 4

- [X] T048 [P] [US4] Test `changeEmail` in ProfileRepositoryTest.kt: 200 updates the email and `emailVerified = false`; 422 on `password` and on `email`; 429 → TooManyRequests; offline
- [X] T049 [P] [US4] Test in ProfileViewModelTest.kt: Save opens the password dialog only when the email changed (`canSaveEmail` per data-model.md `ProfileUiState.email` and "Validation" Email); `canConfirmPassword` per data-model.md `ProfileUiState.password`; a password error stays in the dialog; an email error closes it and shows under the field; success → EmailSaved and unverified; `has_password` false (data-model.md `ProfileFeatures.hasPassword`) shows `profile_no_password` instead of the dialog; the password is cleared on dismiss and after every answer and is never in `SavedStateHandle` (FR-013)

### Implementation for User Story 4

- [X] T050 [US4] Add `changeEmail(email, password)` to app/src/main/java/com/monicahq/android/account/ProfileRepository.kt (`PUT /me/email`)
- [X] T051 [US4] Add the email and password events and `canSaveEmail` / `canConfirmPassword` to app/src/main/java/com/monicahq/android/account/ProfileViewModel.kt and Profile.kt
- [X] T052 [US4] Draw the Email address section and the password dialog of contracts/screen.md in app/src/main/java/com/monicahq/android/account/ProfileScreen.kt (email keyboard and autofill, unverified line, password field with show/hide, errors announced)

---

## Phase 9: User Story 5 - Delete my account (Priority: P3)

**Goal**: the Delete your account section, its dialog, and the welcome notice.

**Independent Test**: spec.md US5 scenarios. quickstart.md step 8.

### Tests for User Story 5

- [X] T053 [P] [US5] Test `deleteAccount` in ProfileRepositoryTest.kt: 204 calls `SessionManager.accountDeleted()` (session ended, copy erased, no revocation); 422 on `password` and on `account`; 429; offline
- [X] T054 [P] [US5] Test in ProfileViewModelTest.kt: the dialog, Confirm disabled while the password is empty (data-model.md `ProfileUiState.password`), the subscription line when data-model.md `ProfileFeatures.hasSubscription` is true, refused, cleared on Cancel; in app/src/test/java/com/monicahq/android/welcome/WelcomeViewModelTest.kt, `SignedOut(AccountDeleted)` shows the deletion notice as information

### Implementation for User Story 5

- [X] T055 [US5] Add `deleteAccount(password)` to app/src/main/java/com/monicahq/android/account/ProfileRepository.kt (`ApiClient.deleteWith("/api/v1/me", …)`, then `SessionManager.accountDeleted()`)
- [X] T056 [US5] Add the deletion events to app/src/main/java/com/monicahq/android/account/ProfileViewModel.kt
- [X] T057 [US5] Draw the Delete your account section and its dialog of contracts/screen.md in app/src/main/java/com/monicahq/android/account/ProfileScreen.kt (error colours, subscription line, password field)
- [X] T058 [US5] Map `SignOutReason.AccountDeleted` to the `account_deleted` notice in app/src/main/java/com/monicahq/android/welcome/WelcomeViewModel.kt and show it as information on the welcome screen (app/src/main/java/com/monicahq/android/welcome/WelcomeScreen.kt)

---

## Phase 10: Polish & Cross-Cutting Concerns

- [X] T059 Check the older-instance path end to end (FR-015) in ProfileViewModelTest.kt: only the name works, and the other sections show `profile_instance_too_old`
- [X] T060 Update the `account/` lines of docs/architecture.md (the drawer, Profile, the repository)
- [X] T061 Run `./gradlew spotlessApply lintDebug testDebugUnitTest koverVerifyDebug assembleDebug` and fix what it reports
- [X] T062 Run the `accessibility-reviewer` agent on the change and fix its findings
- [ ] T063 Walk through specs/017-settings-menu-profile/quickstart.md on an emulator against the Story 0 instance: every step, TalkBack, largest font, dark theme, French, Accessibility Scanner
- [X] T064 [P] Add the feature to docs/FEATURES.md with the `feature-documentator` skill

---

## Dependencies & Execution Order

- Setup (T001–T003) has no dependency.
- US0 (T004–T013) is in another repository. It runs in parallel with the app. The by-hand checks of
  US3, US4 and US5 need it; the app's unit tests do not (FakeMonica).
- Foundation (T014–T023) blocks every app story.
- US1 needs the foundation. US2 needs US1's destination wiring (T030). US6 runs with US2.
- US3, US4 and US5 each need US2's screen and view model. They touch the same files, so they run in
  order (P2, P2, P3). Their test tasks marked [P] can run together.
- Polish comes after the stories.

## Parallel Opportunities

- T001 ‖ T002 ‖ T003 ‖ T004–T013 (Monica) ‖ T014 ‖ T016 ‖ T018 ‖ T020.
- The tests of a story together, e.g. US2: T031 ‖ T032 ‖ T033. US3: T041 ‖ T042 ‖ T043.
- T026 (SettingsMenu.kt) ‖ T027 (AccountViewModel.kt).

```text
# Example: the foundation's tests together
T014 AuthStoreTest ‖ T016 ApiClientTest ‖ T018 SessionManagerTest ‖ T020 FakeMonica
```

## Implementation Strategy

1. **Monica first**: open the US0 pull request and merge it before the app's pull request. FR-015
   keeps the app safe on older instances anyway.
2. **MVP**: Setup, foundation, US1, US2 and US6: the menu and Profile with the name, readable
   offline.
3. **P2**: US3 the photo, then US4 the email.
4. **P3**: US5 the deletion.
5. Polish, then the pull request (or one per increment).
