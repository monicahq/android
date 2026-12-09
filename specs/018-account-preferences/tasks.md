---

description: "Task list for the account Preferences screen"
---

# Tasks: Account Preferences

**Input**: Design documents from `specs/018-account-preferences/`

**Prerequisites**: plan.md, spec.md, research.md, data-model.md, contracts/monica-api.md,
contracts/screen.md, quickstart.md

**Tests**: the constitution requires them (Principle III): every repository call, every view model
state and event, and every pure function. In each phase, the tests come before the code they cover.
There are no UI tests (Principle IV). Story 0 is covered by Monica's own feature tests.

**Organization**: by user story, in the spec's order:
- US0: the Monica API (prerequisite)
- US1: see the preferences (P1)
- US2: language and formats (P1)
- US3: time zone (P2)
- US4: vault list (P3)
- US5: offline (P3)

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies on incomplete tasks)
- **[Story]**: US0 to US5

---

## Phase 1: Setup

- [X] T001 [P] Add the English strings of the screen to app/src/main/res/values/strings.xml, keys `preferences_*`. Use the web's wording, listed in contracts/screen.md and research.md R7 and R10: section titles, row titles and descriptions, option labels, "Follow the language", the preview `It is %1$s on %2$s where you are, in %3$s.`, help titles and answers, help button labels, the search texts, "Your time zone", `%1$s · %2$s now`, the two time zone sentences, "Use my device", and the four confirmations with their second lines. Add R9's note, "Update your Monica instance to change this here.", and the sheet titles ("Interface language"…).
- [X] T002 [P] Add the French of every T001 string to app/src/main/res/values-fr/strings.xml. Take it from `../monica/lang/fr_FR.json` (same keys), and the new lines from research.md R9. Keep the narrow no-break spaces before `?` (`StringResourcesParityTest` must pass).

---

## Phase 2: User Story 0 - The Monica API manages every preference (Priority: P1, prerequisite)

**Goal**: the attribute and the three endpoints of contracts/monica-api.md, in `../monica`, on a dated branch and pull request of their own.

**Independent Test**: `php artisan test --filter='MePreferences|LanguageController|TimezoneController|MeController|RouteProtection|BuildOpenApiDocument'` passes. The steps of spec.md Story 0 work with a token.

- [X] T003 [US0] In ../monica, create the branch `2026-12-09-preferences-api` from an up-to-date `main` (follow Monica's own commit and branch rules in `../monica/.claude/rules`)
- [X] T004 [P] [US0] Write the failing feature test ../monica/tests/Feature/Controllers/Api/MePreferencesControllerTest.php. It covers:
  - each field saved alone, with the others kept;
  - `date_format` and `number_format` set to null;
  - every refusal (unknown locale, time format, date format, number format, non-boolean links) with the web's messages;
  - 401 without a token;
  - the account log entry;
  - the answer having `uses_readable_addresses`.
- [X] T005 [P] [US0] Write the failing feature tests ../monica/tests/Feature/Controllers/Api/LanguageControllerTest.php and ../monica/tests/Feature/Controllers/Api/TimezoneControllerTest.php:
  - languages: every `AvailableLocales` code is listed, sorted by label, with `date_format` and `number_format`, and exactly one entry has `is_default`;
  - time zones: city and country follow the person's locale, ordered by city, an empty country is allowed;
  - both answer 401 without a token.
- [X] T006 [US0] Add `uses_readable_addresses` to ../monica/app/Http/Resources/UserResource.php, and assert it in ../monica/tests/Feature/Controllers/Api/MeControllerTest.php
- [X] T007 [US0] Create ../monica/app/Http/Controllers/Api/MePreferencesController.php (`update`):
  - copy the validation rules from `Settings/Account/Preferences/PreferenceController@update`, with each rule made `sometimes`;
  - fill the missing fields from the user, keeping null formats when they are sent as null;
  - call `UpdatePreferences` and return `UserResource`.
- [X] T008 [P] [US0] Create ../monica/app/Http/Controllers/Api/LanguageController.php (`index`) from `AvailableLocales::all()` and ../monica/app/Http/Controllers/Api/TimezoneController.php (`index`) from `TimezoneCatalogue::all()` (no latitude or longitude), with the JSON shapes of contracts/monica-api.md
- [X] T009 [US0] Register `PUT me/preferences` (`me.preferences.update`), `GET|QUERY languages` (`languages`) and `GET|QUERY timezones` (`timezones`) in ../monica/routes/api.php, next to the `me/*` routes and `countries`. Add the three routes to RouteProtectionTest.
- [X] T010 [US0] Document the attribute, the `me-preferences-update` section and the two lists in ../monica/resources/docs/api/03-profile.php (or in the file that lists `countries`, following its layout). Add ../monica/resources/docs/api-changelog/2026-12-09.php (kind Added, group Your profile). Regenerate and check the OpenAPI document (`BuildOpenApiDocumentTest`).
- [X] T011 [US0] Run Monica's definition of done (its formatter, static analysis and full test suite), commit, push and open the pull request following its rules

**Checkpoint**: the API serves every preference. The app phases below can start against this branch running locally.

---

## Phase 3: Foundational (blocking prerequisites)

- [X] T012 [P] Write the failing app/src/test/java/com/monicahq/android/account/PreferencesTest.kt. It covers:
  - parsing a user answer into data-model.md `AccountPreferences`: each field, unknown `time_format` → `TwentyFour`, absent `uses_readable_addresses` → null;
  - parsing `/languages` into `Language` and `/timezones` into `TimeZoneEntry`;
  - `TimeZoneEntry.name` and `TimeZoneEntry.searchText`;
  - time, date and number examples for every option, in `en` and `fr_FR`, with a fixed clock (research.md R8);
  - "Follow the language" examples from `Language.dateFormat` and `Language.numberFormat`;
  - the search: a city, a country, a zone id, case-insensitive, an empty query gives no results;
  - offset and clock in both time formats.
- [X] T013 Create app/src/main/java/com/monicahq/android/account/Preferences.kt. It holds:
  - data-model.md `AccountPreferences`, with every field defaulted and `@Serializable`: `AccountPreferences.locale`, `.timeFormat`, `.dateFormat`, `.numberFormat`, `.usesReadableAddresses`, `.showsVaultList`, `.language`, `.place`;
  - the enums `TimeFormat`, `DateFormat` and `NumberFormat`, with their wire values;
  - `Language` (`Language.code`, `.label`, `.region`, `.dateFormat`, `.numberFormat`, `.isDefault`) and `TimeZoneEntry`;
  - `PreferencesChange` (data-model.md `PreferencesChange`) with its JSON encoding, an explicit null for follow;
  - the parsers, and the pure example, offset, clock and search functions of research.md R2 and R8.

  T012 must pass.
- [X] T014 Add `preferences: AccountPreferences? = null` to `SignedInUser` in app/src/main/java/com/monicahq/android/auth/AuthStore.kt. Add a test in app/src/test/java/com/monicahq/android/auth/AuthStoreTest.kt that a session saved without it still decodes.
- [X] T015 Make `parseUserAnswer` in app/src/main/java/com/monicahq/android/account/Profile.kt fill `SignedInUser.preferences`. When the stored `AccountPreferences.locale` or `SignedInUser.timezone` did not change, it keeps the stored `AccountPreferences.language` and `AccountPreferences.place` (pass the previous user in). Cover it in app/src/test/java/com/monicahq/android/account/ProfileTest.kt.
- [X] T016 Extend app/src/test/java/com/monicahq/android/FakeMonica.kt:
  - `/me` with every preference attribute;
  - `PUT /me/preferences` (partial update, 422 on unknown values);
  - `GET /languages` and `GET /timezones` with a few entries;
  - `PUT /me/timezone` (422 for `Etc/GMT+3`) and `PUT /me/vault-list`;
  - an older-instance mode: no `uses_readable_addresses`, and 404 on the new routes.
- [X] T017 Write the failing tests in app/src/test/java/com/monicahq/android/account/ProfileRepositoryTest.kt for `savePreferences`, `saveTimezone`, `saveVaultList`, `languages` and `timezones`. Cover 200 (the stored user updated), 404, 422 with the message, offline and a discarded session. Check that a languages answer stores `AccountPreferences.language` for the current locale, and that a time zones answer stores `AccountPreferences.place`.
- [X] T018 Implement the five calls in app/src/main/java/com/monicahq/android/account/ProfileRepository.kt through `keep()` (research.md R5, contracts/monica-api.md "Calls the app makes"). T017 must pass.

**Checkpoint**: the data layer reads and writes every preference.

---

## Phase 4: User Story 1 - See my preferences (Priority: P1) 🎯 MVP

**Goal**: Preferences is enabled in the drawer and shows every value, read only, with the note and the preview.

**Independent Test**: tap Preferences in the drawer. The values match the web page of the same account.

- [X] T019 [P] [US1] Update app/src/test/java/com/monicahq/android/account/SettingsMenuTest.kt: Preferences is enabled, and Profile and Preferences are the only enabled entries
- [X] T020 [US1] Write the failing app/src/test/java/com/monicahq/android/account/PreferencesViewModelTest.kt for loading:
  - `Loading` → `Ready` from the stored copy, then refreshed;
  - `/languages` and `/timezones` loaded;
  - `Failed` with nothing stored;
  - the preview parts;
  - the option lists with the current one marked, including the instance default language when `AccountPreferences.locale` is null;
  - an older instance gives `PreferencesFeatures.available` false (data-model.md `PreferencesFeatures.available`).
- [X] T021 [US1] Add `PreferencesUiState` and its derived rules (data-model.md `PreferencesUiState`: `online`, `canChangeFormats`, `canChangeVaultList`, `canSearchZones`, `canUseDevice`, `results`, `noResults`, preview, options) to app/src/main/java/com/monicahq/android/account/Preferences.kt, and create app/src/main/java/com/monicahq/android/account/PreferencesViewModel.kt (injected dispatcher, clock and device zone). T020 must pass.
- [X] T022 [US1] Create app/src/main/java/com/monicahq/android/account/PreferencesScreen.kt: the route plus a stateless screen with the top bar, the note, the three sections read only, and the preview, following contracts/screen.md "Layout" and "Accessibility". Add previews: online light and dark, and French at largest font.
- [X] T023 [US1] Set `built = true` on `SettingsEntry.Preferences` in app/src/main/java/com/monicahq/android/account/SettingsMenu.kt. In app/src/main/java/com/monicahq/android/SignedInApp.kt, add `PreferencesDestination`, drawer navigation (`launchSingleTop`) and the current entry. Wire the view model in app/src/main/java/com/monicahq/android/MonicaApplication.kt if needed.

**Checkpoint**: Preferences opens and shows the account's values.

---

## Phase 5: User Story 2 - Change my language and formats (Priority: P1)

**Goal**: each of the five rows opens its options and saves the choice at once.

**Independent Test**: set Date format to Year first, see the confirmation and the preview change, and see it on the web.

- [X] T024 [US2] Add the failing tests to PreferencesViewModelTest.kt in app/src/test/java/com/monicahq/android/account/:
  - open and close each sheet;
  - choosing each kind of option sends one `PreferencesChange` (data-model.md `PreferencesChange`), including follow-the-language as null;
  - `formatsWork` is `Sending` and the controls are disabled meanwhile;
  - success replaces the values and gives `PreferencesSaved`;
  - a refusal keeps the previous values and gives `Refused(Formats, message)`;
  - a failure gives `Failed`;
  - `messageShown` and `errorShown`;
  - choosing the current option sends nothing;
  - the preview follows a saved change.
- [X] T025 [US2] Implement the sheet and choice events in app/src/main/java/com/monicahq/android/account/PreferencesViewModel.kt. T024 must pass.
- [X] T026 [US2] Add the five option sheets (radio groups, examples in a monospace hint), the row clicks, the section progress, the error line and the confirmation snackbar to app/src/main/java/com/monicahq/android/account/PreferencesScreen.kt, following contracts/screen.md "Choices" and "States". Add previews of each sheet and of a refusal.

**Checkpoint**: the five preferences can be changed from the phone.

---

## Phase 6: User Story 3 - Choose my time zone (Priority: P2)

**Goal**: search a city or a country, or use the phone's zone, saved at once, with the help.

**Independent Test**: search "lisb", pick Lisbon, see "Your time zone is saved.". "Use my device" sets the emulator's zone.

- [X] T027 [US3] Add the failing tests to PreferencesViewModelTest.kt in app/src/test/java/com/monicahq/android/account/:
  - typing filters the results, with `noResults`;
  - clearing the search;
  - picking a result sends `PUT /me/timezone` and gives `TimezoneSaved` with `AccountPreferences.place` set;
  - "Use my device" sends the injected zone;
  - a refused device zone shows the instance's message;
  - `timezoneWork` disables both meanwhile;
  - the time zone help opens and closes;
  - on an older instance, search is disabled but Use my device works.
- [X] T028 [US3] Implement the search, pick, device and help events in app/src/main/java/com/monicahq/android/account/PreferencesViewModel.kt. T027 must pass.
- [X] T029 [US3] Add the Time zone section to app/src/main/java/com/monicahq/android/account/PreferencesScreen.kt:
  - the current zone block and the sentence;
  - the search field with its clear button;
  - the inline results, with the current one marked and stated, and the count announced politely;
  - "No city by that name. Try the country instead.";
  - "Use my device";
  - the help dialog.

  Add previews with results and with none.

**Checkpoint**: the time zone can be changed from the phone.

---

## Phase 7: User Story 4 - Show or skip the list of vaults (Priority: P3)

**Goal**: the switch saves at once with the web's messages, and has its help.

**Independent Test**: turning it off shows "You now go straight to your default vault.", and turning it on shows "The list of vaults is shown again.".

- [X] T030 [US4] Add the failing tests to PreferencesViewModelTest.kt in app/src/test/java/com/monicahq/android/account/:
  - the switch flips data-model.md `AccountPreferences.showsVaultList` at once and sends `PUT /me/vault-list`;
  - success gives `VaultListHidden` or `VaultListShown`;
  - a refusal or failure flips it back with the error;
  - `vaultListWork` disables it meanwhile;
  - the vault list help opens and closes.
- [X] T031 [US4] Implement the switch and help events in app/src/main/java/com/monicahq/android/account/PreferencesViewModel.kt (T030 must pass), then add the toggleable switch row and the help dialog to app/src/main/java/com/monicahq/android/account/PreferencesScreen.kt

**Checkpoint**: every preference of the web page can be changed.

---

## Phase 8: User Story 5 - Read my preferences offline (Priority: P3)

**Goal**: the stored copy is shown with the notice, and every change is disabled with the reason.

**Independent Test**: open Preferences once online, turn on airplane mode, reopen it: you see the copy and the notice, and nothing can be changed.

- [X] T032 [US5] Add the failing tests to PreferencesViewModelTest.kt in app/src/test/java/com/monicahq/android/account/:
  - a failed refresh with a copy sets `staleSince` to `SignedInUser.syncedAt`;
  - every `can*` is false;
  - every event is ignored offline;
  - the copy shows `AccountPreferences.language` and `AccountPreferences.place` without the lists;
  - Retry from `Failed` loads again;
  - the copy is gone after a sign-out (the session store is erased).
- [X] T033 [US5] Make app/src/main/java/com/monicahq/android/account/PreferencesViewModel.kt pass T032. In app/src/main/java/com/monicahq/android/account/PreferencesScreen.kt, add `StaleNotice`, the connection-needed line, the older-instance line, and previews of the offline copy and the older instance.

**Checkpoint**: Principle VIII holds for the screen.

---

## Phase 9: Polish & Cross-Cutting Concerns

- [X] T034 [P] Run the `accessibility-reviewer` agent on the change and fix what it finds in app/src/main/java/com/monicahq/android/account/PreferencesScreen.kt
- [X] T035 [P] Add the Preferences entry to docs/FEATURES.md (`feature-documentator` skill), and the new files to the `account/` lines of docs/architecture.md
- [X] T036 Run `./gradlew spotlessApply lintDebug testDebugUnitTest koverVerifyDebug assembleDebug` (`definition-of-done` skill) and fix every failure
- [ ] T037 Walk through specs/018-account-preferences/quickstart.md by hand on an emulator against the Story 0 branch: TalkBack, largest font, dark theme, Accessibility Scanner, offline, older instance

---

## Dependencies & Execution Order

- **Setup (T001–T002)**: none; they can run alongside US0.
- **US0 (T003–T011)**: none. Its PR must be merged (or at least running locally) before the app phases are checked by hand. The app tests use `FakeMonica`, so the app code does not wait for it.
- **Foundational (T012–T018)**: after Setup. Blocks every app story.
- **US1 (T019–T023)**: after Foundational. The MVP.
- **US2, US3, US4**: each after US1. They all edit `PreferencesViewModel.kt` and `PreferencesScreen.kt`, so do them one after another (US2 → US3 → US4).
- **US5 (T032–T033)**: after US1. Best done last, since it checks every story's controls offline.
- **Polish (T034–T037)**: after every story.

Within a story, the tests come first and must fail, then the view model, then the screen.

## Parallel Opportunities

- T001 ∥ T002 ∥ the whole of US0 (another repository).
- In US0: T004 ∥ T005, then T008 alongside T006 and T007.
- In Foundational: T012 ∥ T014 ∥ T016.
- T019 ∥ T020.
- T034 ∥ T035.

### Parallel example: start of the feature

```text
Task: T001 English strings in app/src/main/res/values/strings.xml
Task: T002 French strings in app/src/main/res/values-fr/strings.xml
Task: T004 MePreferencesControllerTest in ../monica
Task: T005 LanguageControllerTest and TimezoneControllerTest in ../monica
```

## Implementation Strategy

1. **MVP**: Setup, US0, Foundational and US1. Preferences opens and shows every value of the account.
2. **US2**: the main change (language and formats). Mergeable on its own.
3. **US3**, then **US4**: time zone, then vault list.
4. **US5**: offline, then Polish, then the PR (definition of done, `pull-requests` skill). The app PR says it needs the Monica PR.
