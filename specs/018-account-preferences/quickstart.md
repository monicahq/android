# Quickstart: validating Account Preferences

## Prerequisites

- `../monica` on the Story 0 branch, served locally as `monica.test` (see the memory note on the
  emulator: `adb root`, `adb reverse` 443/80).
- An emulator or device; the app built with `./gradlew assembleDebug` and signed in to that instance.

## Monica (Story 0)

```sh
cd ../monica
php artisan test --filter='MePreferencesControllerTest|LanguageControllerTest|TimezoneControllerTest|MeControllerTest|RouteProtectionTest'
```

With a token: `GET /api/v1/languages` lists the instance's languages with `is_default`;
`GET /api/v1/timezones` lists zones with city and country; `PUT /api/v1/me/preferences`
`{"date_format":"Y-m-d"}` answers the user with `date_format: "Y-m-d"` and the other values unchanged;
`{"date_format":"x"}` answers 422; `GET /api/v1/me` has `uses_readable_addresses`. The docs page and
OpenAPI show the new sections ([contracts/monica-api.md](contracts/monica-api.md)).

## App: automated

```sh
./gradlew spotlessApply lintDebug testDebugUnitTest koverVerifyDebug assembleDebug
```

Covers `PreferencesTest` (examples, preview, option lists, search, parsing), `PreferencesViewModelTest`
(every state and event), `ProfileRepositoryTest` (new calls: 200, 404, 422, offline), `AuthStoreTest`
(old session decodes), `SettingsMenuTest` (Preferences enabled).

## App: by hand

1. Drawer → **Preferences** is enabled; it opens the screen highlighted as current.
2. Values match the web page of the same account; the note about the phone is shown.
3. Date format → Year first: snackbar "Your preferences are saved.", preview updates; the web shows
   Year first after reload. Repeat for each row, including "Follow the language" and Links.
4. Language → Français: the label and preview language change; the app itself stays in the phone's
   language.
5. Vaults switch off/on: each web message.
6. Search "lisb" → Lisbon, Portugal; pick it → "Your time zone is saved."; search "portugal" lists its
   cities; "zzz" → "No city by that name…". "Use my device" sets the emulator's zone.
7. Help buttons show the web's answers.
8. Airplane mode, reopen: copy with the notice and date; every control disabled with the reason.
9. Against an instance without Story 0: rows and search disabled with the update line; switch and
   Use my device work.
10. TalkBack: headings, rows read with value and role, options as radio buttons with state, results
    with "selected", confirmations announced. Largest font: nothing cut. Dark theme contrast.
    Accessibility Scanner on each state. `accessibility-reviewer` agent on the diff.
