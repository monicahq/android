# Contract: Monica API (Story 0) and the calls the app makes

All under `/api/v1`, Sanctum bearer token, default rate limit (60 per minute per user, shared).

## Changed: the user object

Every user answer (`GET /me`, `PUT /me`, `PUT /me/email`, `PUT /me/timezone`, `PUT /me/vault-list`,
`PUT /me/contact-list-view`, `PUT /me/welcome`, `PUT /me/full-access-offer`, `POST /me/photo`,
`DELETE /me/photo`, `PUT /me/preferences`) gains:

| Attribute | Type | Description |
|---|---|---|
| `uses_readable_addresses` | boolean | Whether a link to a vault or a person in the web app is written with names (true) or identifiers (false). True until changed. Links already saved keep working either way. |

## New: `PUT /me/preferences`

Change how the application reads to the person: language, clock, dates, numbers, links. It is the
Language and formats section of the Preferences screen.

Body (JSON), every field optional; a field left out keeps its stored value:

| Field | Type | Rules (the web's) |
|---|---|---|
| `locale` | string | one of the codes of `GET /languages` |
| `time_format` | string | `24` or `12` |
| `date_format` | string or null | `d/m/Y`, `m/d/Y`, `Y-m-d`, `j F Y`; null = follow the language |
| `number_format` | string or null | `comma_dot`, `dot_comma`, `space_comma`, `no_separator`; null = follow the language |
| `uses_readable_addresses` | boolean | |

Answers `200` with the updated user object. `422` with the web's messages under the field. Runs the
web's `UpdatePreferences` action (account log entry, search records rewritten when the language or a
format changes). An unauthenticated call answers `401`.

## New: `GET /languages`

The languages the instance offers, sorted by label as the web's Language menu.

```json
{
  "data": [
    { "code": "en", "label": "English", "region": "United States", "date_format": "m/d/Y", "number_format": "comma_dot", "is_default": true },
    { "code": "fr_FR", "label": "Français", "region": "France", "date_format": "d/m/Y", "number_format": "space_comma", "is_default": false }
  ]
}
```

`date_format` and `number_format` are what "Follow the language" means for that language.
`is_default` marks the instance's default language, which a person whose `locale` is null reads in.

## New: `GET /timezones`

The time zones the web's search offers, ordered by city, with the city and the country written in the
person's language.

```json
{
  "data": [
    { "timezone": "Europe/Lisbon", "city": "Lisbon", "country": "Portugal" },
    { "timezone": "Antarctica/Troll", "city": "Troll", "country": "Antarctica" }
  ]
}
```

`country` is an empty string when the zone has none. Any zone listed is accepted by
`PUT /me/timezone`.

## Documentation and tests (Monica's definition of done)

- `resources/docs/api/03-profile.php`: the attribute, the `me-preferences-update` section, and the
  two lists (in the same file or a new numbered file for reference lists, following the layout of
  the countries list).
- OpenAPI regenerated from the docs; `resources/docs/api-changelog/2026-12-09.php` entry (kind
  Added, group Your profile).
- Feature tests: `MePreferencesControllerTest` (each field, partial update, null formats, every
  refusal, 401, log entry), `LanguageControllerTest`, `Api/TimezoneControllerTest` (localized
  names), `MeControllerTest` (attribute present), `RouteProtectionTest` (three routes).
- No MCP tool (research R11).

## Calls the app makes

| When | Call |
|---|---|
| Preferences opens | `GET /me`, then `GET /languages` and `GET /timezones` in parallel |
| A Language and formats choice | `PUT /me/preferences` with that one field |
| Vaults switch | `PUT /me/vault-list` `{ "shows_vault_list": bool }` (exists) |
| A zone or Use my device | `PUT /me/timezone` `{ "timezone": "..." }` (exists) |

Older instance (no `uses_readable_addresses`, or 404 on a new route): only the last two rows are
used (research R6).
