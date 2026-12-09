# Implementation Plan: Account Preferences

**Branch**: `2026-12-09-account-preferences` | **Date**: 2026-12-09 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `specs/018-account-preferences/spec.md`

## Summary

The drawer's **Preferences** entry opens a new screen, the Android version of the web's
`settings/account/preferences` page. It has three sections:
- **Language and formats**: language, time, date and number formats, and links. Each row opens a
  bottom sheet of options with their examples. A choice is saved as soon as it is picked, and a
  preview line follows the result.
- **Vaults**: a switch for the list of vaults.
- **Time zone**: a search by city or country over the instance's list, plus "Use my device".

The app only manages these preferences. It keeps following the phone for its own language and
formats, and a note on the screen says so.

Monica comes first (Story 0): `uses_readable_addresses` in the user object, `PUT /me/preferences`
(the web's validation and `UpdatePreferences` action), `GET /languages` and `GET /timezones`.

In the app:
- The preferences are kept in the stored session user, which is the offline copy.
- `ProfileRepository` gets the new calls.
- `PreferencesViewModel` drives one stateless screen.
- On an older instance, only the Vaults switch and "Use my device" work.

## Technical Context

**Language/Version**: Kotlin (built into AGP 9), JDK 21. Monica: PHP 8.4 / Laravel, with its own
rules.

**Primary Dependencies**: Jetpack Compose, Material 3 (`ModalBottomSheet`, `RadioButton`, `Switch`,
`OutlinedTextField`, `AlertDialog`, `ListItem`), Navigation Compose, kotlinx.serialization,
`java.time`. Nothing added.

**Storage**: `SignedInUser.preferences` in `AuthStore`: encrypted, excluded from backups, erased with
the session. The field has a default, so no migration is needed. The language and time zone lists
stay in memory only.

**Testing**: JUnit + `kotlinx-coroutines-test`. The repository runs against `FakeMonica`
(MockWebServer). The view model uses fakes. The pure functions (examples, preview, search, parsing,
the `can*` rules) are tested directly. There are no UI tests.

**Target Platform**: Android, minSdk 28, targetSdk 37

**Project Type**: mobile app (single `app` module), plus an API change in the Monica repository

**Performance Goals**: the screen shows the stored values at once. Opening it costs 1 + 2 parallel
requests. The search filters about 420 zones on every keystroke with no request.

**Constraints**: 60 requests a minute, shared with the web; WCAG 2.2 AA; English and French; changes
only online.

**Scale/Scope**: 1 destination, 5 option sheets, 2 help dialogs, about 55 strings (almost all from the
web's translations), 4 Monica changes.

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| Principle | Check | Status |
|---|---|---|
| Product context | The web page's sections, options, help and messages are reproduced with the web's words (French from `lang/fr_FR.json`). The missing endpoints are added to Monica first. The instance judges every value. The map is left out, for a mobile reason named in the spec. | Pass |
| I. Simplicity | One view model. The calls go in the existing `ProfileRepository`, and the copy in the existing stored user (no new table). One pure file for the formats and the search. No library, no module. | Pass |
| II. Android practices | UDF with one `StateFlow`; a stateless `PreferencesScreen`; the clock and the device zone injected; dispatchers injected; strings in resources; no `!!`. | Pass |
| III. Unit tested | `PreferencesTest` (parsing, examples, preview, search, option lists); `PreferencesViewModelTest` (Loading, Failed, Ready online, offline copy, older instance, each change: success, refusal and failure, the switch rolled back, the device zone refused, messages shown once); `ProfileRepositoryTest` (each new call: 200, 404, 422, offline; the copy keeps `language` and `place`); `AuthStoreTest` (old session); `SettingsMenuTest`. | Pass |
| IV. No UI tests | None. Previews of every state, light and dark; checked by hand (quickstart). | Pass |
| V. Native | Compose and `java.time` only. | Pass |
| VI. Multilingual | Every text in `values` and `values-fr`, reusing the web's translations; parity test. The app's own language is untouched (FR-011). | Pass |
| VII. Accessible | Headings, rows as single elements with their value, radio groups, a toggleable switch row, results announcing "selected", live confirmations, 48 dp, largest font, contrast. `accessibility-reviewer`, Scanner and TalkBack before the PR. | Pass |
| VIII. Offline | Shows the stored copy with `StaleNotice` and its date. Every change is disabled with the reason. The copy is encrypted, per instance and account, never backed up, and erased with the session and after 30 days. The search is not offered offline (it is a write). | Pass |

Post-design re-check: all pass. No Complexity Tracking entry.

## Project Structure

### Documentation (this feature)

```text
specs/018-account-preferences/
├── plan.md
├── research.md
├── data-model.md
├── quickstart.md
├── contracts/
│   ├── monica-api.md     # Story 0: attribute, PUT /me/preferences, GET /languages, GET /timezones
│   └── screen.md         # layout, sheets, states, accessibility, previews
└── tasks.md              # /speckit-tasks
```

### Source Code

```text
../monica/                                                  # Story 0, own branch and PR
├── routes/api.php                                          # me/preferences, languages, timezones
├── app/Http/Resources/UserResource.php                     # uses_readable_addresses
├── app/Http/Controllers/Api/MePreferencesController.php    # update (web rules, UpdatePreferences)
├── app/Http/Controllers/Api/LanguageController.php         # index (AvailableLocales)
├── app/Http/Controllers/Api/TimezoneController.php         # index (TimezoneCatalogue)
├── resources/docs/api/03-profile.php (+ lists)             # attribute and sections
├── resources/docs/api-changelog/2026-12-09.php
└── tests/Feature/Controllers/Api/MePreferencesControllerTest.php, LanguageControllerTest.php,
    TimezoneControllerTest.php, MeControllerTest.php, RouteProtectionTest

app/src/main/java/com/monicahq/android/
├── auth/AuthStore.kt                 # SignedInUser.preferences: AccountPreferences? = null
├── account/
│   ├── Profile.kt                    # parseUserAnswer fills preferences (keeps language/place)
│   ├── ProfileRepository.kt          # savePreferences, saveTimezone, saveVaultList, languages, timezones
│   ├── Preferences.kt                # new, pure: AccountPreferences, enums, Language, TimeZoneEntry,
│   │                                 #   PreferencesChange, examples, preview, search, UiState + rules
│   ├── PreferencesViewModel.kt       # new
│   ├── PreferencesScreen.kt          # new: route + stateless screen + sheets + dialogs + previews
│   └── SettingsMenu.kt               # Preferences built = true
├── SignedInApp.kt                    # PreferencesDestination, drawer navigation, current entry
└── MonicaApplication.kt              # view model factory wiring if needed
app/src/main/res/values/strings.xml, values-fr/strings.xml
app/src/test/java/com/monicahq/android/
├── FakeMonica.kt                     # /me with preferences, PUT /me/preferences, /languages, /timezones,
│                                     #   PUT /me/timezone, PUT /me/vault-list; older-instance mode
├── account/PreferencesTest.kt, PreferencesViewModelTest.kt, ProfileRepositoryTest.kt, SettingsMenuTest.kt
└── auth/AuthStoreTest.kt
docs/FEATURES.md, docs/architecture.md (account/ package lines)
```

**Structure Decision**: one `app` module, `account` package, following 017's pattern (`Profile.kt`
pure + view model + screen).

## Delivery order

1. **Monica, Story 0**: the attribute, 3 endpoints, docs, changelog and tests, on its own branch and
   pull request, merged first. The app degrades without it (FR-009).
2. **Foundation**: `AccountPreferences` and its parsing, `ProfileRepository` calls, `FakeMonica`,
   strings.
3. **US1 + US5 (see, offline)**: destination, entry enabled, view model load and copy, screen
   read-only, previews.
4. **US2 (formats)**: sheets, saving, preview.
5. **US3 (time zone)**: search, Use my device, help.
6. **US4 (vault list)**: switch, help.
7. Polish: accessibility review, FEATURES.md, architecture.md, quickstart by hand.

## Complexity Tracking

No violation to justify.
