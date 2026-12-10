# Data Model: Account Preferences

## Monica (Story 0)

No migration. Every column already exists on `users`: `locale`, `time_format`, `date_format`,
`number_format`, `uses_readable_addresses`, `shows_vault_list`, `timezone`. The API returns
`uses_readable_addresses` and gains the endpoints in [contracts/monica-api.md](contracts/monica-api.md).

## Android

### `AccountPreferences` (kept in `SignedInUser.preferences`, so it is part of the offline copy)

| Field | Type | From | Notes |
|---|---|---|---|
| `locale` | `String?` | `attributes.locale` | null: the instance's default language (`is_default` in `/languages`) |
| `timeFormat` | `TimeFormat` | `time_format` | `TwentyFour("24")`, `Twelve("12")`; unknown → `TwentyFour` (web default) |
| `dateFormat` | `DateFormat?` | `date_format` | `DayFirst("d/m/Y")`, `MonthFirst("m/d/Y")`, `YearFirst("Y-m-d")`, `MonthSpelled("j F Y")`; null = Follow the language |
| `numberFormat` | `NumberFormat?` | `number_format` | `CommaDot`, `DotComma`, `SpaceComma`, `NoSeparator`; null = Follow the language |
| `usesReadableAddresses` | `Boolean?` | `uses_readable_addresses` | null: older instance (R6) |
| `showsVaultList` | `Boolean` | `shows_vault_list` | default true |
| `timezone` | `String?` | `timezone` | already in `SignedInUser.timezone`; read from there, not duplicated |
| `language` | `Language?` | `/languages` entry of `locale` | copied when the list arrives; for the label and "Follow the language" offline |
| `place` | `String?` | `/timezones` entry of the zone | "City, Country"; null → the web's fallback sentence |

`@Serializable`, every field defaulted, so sessions saved before still decode (test in `AuthStoreTest`).
`parseUserAnswer` fills it from every user answer and keeps the stored `language`/`place` when the
code or zone did not change.

### `Language`

`code`, `label`, `region`, `dateFormat: DateFormat` (default `DayFirst`), `numberFormat: NumberFormat`
(default `CommaDot`), `isDefault`. Parsed from `GET /languages`.

### `TimeZoneEntry`

`timezone`, `city`, `country` (may be empty). Derived: `name` = `country.isEmpty() ? city : "city, country"`,
`searchText` = lowercase `"city country timezone"`. Offset and clock computed when shown (R2).

### `PreferencesChange`

What one choice sends to `PUT /me/preferences`: exactly one of `locale`, `timeFormat`,
`dateFormat` (value or follow), `numberFormat` (value or follow), `usesReadableAddresses`.
Encoded with explicit `null` for "Follow the language".

### `PreferencesFeatures`

`available: Boolean`: true when the user answer has `uses_readable_addresses` and no endpoint answered
404 (R6).

### `PreferencesUiState`

```
Loading
Failed(error: AuthError)                       // no copy and the instance could not be asked
Ready(
  preferences: AccountPreferences,
  timezone: String?,
  features: PreferencesFeatures,
  languages: List<Language>,                   // empty until /languages answered
  zones: List<TimeZoneEntry>,                  // empty until /timezones answered
  staleSince: Long?,                           // non-null: offline copy, every change off
  sheet: PreferenceSheet,                      // None | Language | TimeFormat | DateFormat | NumberFormat | Links
  formatsWork: Work, vaultListWork: Work, timezoneWork: Work,
  query: String,                               // time zone search
  help: PreferenceHelp,                        // None | TimeZone | VaultList
  error: PreferencesError?,                    // Refused(section, message) | Failed(section, AuthError)
  message: PreferencesMessage?,                // PreferencesSaved | TimezoneSaved | VaultListShown | VaultListHidden
)
```

Derived (pure, unit tested): `online`, `canChangeFormats` (online, available, idle),
`canChangeVaultList` (online, idle), `canSearchZones` (online, available, zones loaded, idle),
`canUseDevice` (online, idle), `results` (filtered zones, empty when `query` blank),
`noResults` (query not blank and no match), option lists with examples and the current one marked,
`preview` parts (time, date, language label).

### State transitions

- open → `Loading` → `Ready` with the stored copy at once (`staleSince` null until the refresh fails)
  → refresh `/me`, then `/languages` and `/timezones` in parallel; a failed refresh offline sets
  `staleSince = syncedAt`; nothing stored and offline → `Failed`.
- choose an option → `formatsWork = Sending`, sheet closed → success: preferences from the answer,
  `message = PreferencesSaved` → refusal: previous values, `error = Refused(Formats, message)`.
- toggle vault list → value flipped at once, `vaultListWork = Sending` → success: message per new
  value → refusal: flipped back, error.
- pick a zone / use my device → `timezoneWork = Sending`, query cleared → success: `TimezoneSaved`,
  `place` from the entry (or found in `zones` for the device zone) → refusal: error.
- `messageShown()` / `errorShown()` clear them once shown and announced.

### Validation

None in the app beyond the closed option lists; the instance judges every value and its 422 message
is shown as is (constitution: no duplicated rules).
