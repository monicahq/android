# Research: Account Preferences

All the technical context is known. Nothing was left as NEEDS CLARIFICATION: the three scope
questions were answered in the spec (Clarifications, 2026-12-09).

## R1. What Monica adds (Story 0)

**Decision**: four changes in `../monica`, on their own branch and pull request:

1. `uses_readable_addresses` (boolean) added to `UserResource`, so every user answer has it.
2. `PUT /me/preferences` (`MePreferencesController@update`). It takes `locale`, `time_format`,
   `date_format`, `number_format` and `uses_readable_addresses`, each `sometimes`. The validation
   rules are the web's `PreferenceController@update` rules. A field left out keeps its stored value.
   `date_format` and `number_format` sent as `null` mean "Follow the language". The controller
   calls the existing `UpdatePreferences` action with the stored values filled in, then returns
   `UserResource`.
3. `GET /languages` (`LanguageController@index`). It lists `AvailableLocales::all()` sorted the way
   the web sorts them. Each entry gives `code`, `label`, `region`, `date_format` and `number_format`
   (the defaults used for "Follow the language"). One entry has `is_default` set: the instance's
   `app.locale`, which a person whose `locale` is null reads in.
4. `GET /timezones` (`TimezoneController@index` under `Api`). It lists `TimezoneCatalogue::all()` in
   the person's language: `timezone`, `city` and `country`, ordered by city. Latitude and longitude
   are left out because the app has no map.

All four need the user to be signed in, and use the default rate limit (60 a minute, shared). They
are described in `resources/docs/api/03-profile.php` (and a languages/time zones section), in the
OpenAPI document, and in a changelog entry `resources/docs/api-changelog/2026-12-09.php`. Each has a
feature test, and each new route goes in `RouteProtectionTest`.

**Rationale**: the constitution forbids working around a missing endpoint. Reusing the web's action
and validation means the rules exist in one place only. `PUT /me` deliberately does not handle
preferences (its documentation says so), so a separate endpoint follows what `me/timezone` and
`me/vault-list` already do.

**Alternatives rejected**: adding the fields to `PUT /me` (its documentation says preferences are not
changed there, and changing that would break the contract). Five endpoints, one per row (the web
saves the five values together through one action). Building the language list in the app from
ICU (the list depends on which `lang/*.json` files the instance has, and the labels and default
formats come from its `config/localization.php`).

## R2. Time zones: the instance's list, searched in the app

**Decision**: the app reads `GET /timezones` once per screen visit and keeps the list in memory. It
searches the list itself, like the web's `timezonePicker` does in the browser. A zone matches when
the query, in lower case, appears in `"city country timezone"` in lower case, the web's
`searchIndex`. When the query is empty, no results are shown. The app computes each result's offset
(`+01:00`, the web's `P` format) and its clock (in the person's time format) with `java.time`.

**Rationale**: these are exactly the zones the instance accepts, with the web's city and country
names. The search stays instant, as on the web. `java.time` runs in JVM tests, while `android.icu`
does not.

**Alternatives rejected**: building the list from ICU on the phone (its zone list and names differ
from PHP's, and the zone-to-country lookup is not available on the JVM). A server-side search (one
request per letter typed, and the web does not search on the server either).

## R3. "Use my device"

**Decision**: the button takes `ZoneId.systemDefault().id` (an injected `() -> String`, so tests can
set it) and sends it to `PUT /me/timezone`. When the instance refuses it (an alias or `Etc/` zone),
the app shows the instance's 422 message ("That is not a time zone the application knows. Search for
the nearest city instead.").

**Rationale**: on a phone the zone is known for certain, which beats the web's browser geolocation.
`PUT /me/timezone` already exists, so this works on older instances too.

## R4. Where the preferences are kept, and the offline copy

**Decision**: `SignedInUser` gets a nested field `preferences: AccountPreferences? = null`. It is
filled by `parseUserAnswer` from every user answer (`GET /me`, `PUT /me`, the new writes). It holds
`locale`, `timeFormat`, `dateFormat`, `numberFormat`, `usesReadableAddresses` (null on an older
instance), `showsVaultList` and `timezone`, plus `language: Language?` and `place: String?`, the
current language's and zone's descriptions, copied from the lists when they arrive. The copy is the
stored session (encrypted, per instance and account, never backed up, erased at every session end
and after 30 days), as for Profile in `specs/017` R4. The two lists themselves stay in memory only:
offline, nothing can be changed, so they are not needed.

**Rationale**: no new table and no migration (the field has a default, so old sessions still
decode). The erasure rules already apply. The values come from the same `/me` answer that Profile and
the drawer already refresh.

**Alternatives rejected**: a new `OfflineCopy` part in Room (a table, DAO and erasure for seven
values, against Principle I).

## R5. One repository

**Decision**: `ProfileRepository` gains `savePreferences(change)`, `saveTimezone(zone)`,
`saveVaultList(shown)`, `languages()` and `timezones()`. The three writes go through its existing
`keep()`, so the stored person and the drawer follow. `PreferencesViewModel` is new.

**Rationale**: it is the repository of the signed-in person, and all three writes answer with that
person. A second repository would duplicate `keep()` and the session checks.

## R6. Detecting an older instance

**Decision**: when `uses_readable_addresses` is absent from the user answer, the instance lacks Story
0, and `PreferencesFeatures.available` is false. Then the five rows and the search are disabled with
"Update your Monica instance to change this here." The Vaults switch and "Use my device" keep working
(their endpoints already exist). A 404 from `/languages`, `/timezones` or `/me/preferences` is read
the same way.

**Rationale**: this is the same approach as `specs/017` R5 (an attribute's presence tells what the
instance has), and it costs no extra request.

## R7. Saving at once, one change at a time

**Decision**: each choice sends one request. While a request for a section is in flight, that
section's controls are disabled (`Work.Sending`), so changes go out in order and none is lost. On
success, the answer replaces the shown values. On refusal, the previous values stay and the
instance's message is shown. A confirmation is shown once, in a snackbar with a polite live region:
"Your preferences are saved." plus "They follow you to every device you sign in from.". The other
confirmations are "Your time zone is saved." plus "Dates and times now read the way they do where you
are.", "The list of vaults is shown again." and "You now go straight to your default vault.". The
Vaults switch moves at once and moves back on refusal.

**Alternatives rejected**: queuing changes while a request is in flight (more state for a rare case).
A Save button (the web saves at once, and the spec says so).

## R8. Examples and the preview, without the instance

**Decision**: pure functions in `Preferences.kt`, which mirror the web's enums:
- time: 24 → `14:00` (`H:i`), 12 → `2:00 PM` (`g:i A`, letters not translated, as on the web).
- date: `d/m/Y` → `dd/MM/yyyy`, `m/d/Y` → `MM/dd/yyyy`, `Y-m-d` → `yyyy-MM-dd`, `j F Y` →
  `d MMMM yyyy`, in the account's language (`Locale.forLanguageTag(code.replace('_','-'))`). The
  example date is the 21st of the current month, as on the web.
- numbers: 1234.56 written with the format's thousands and decimal separators (`1,234.56`,
  `1.234,56`, `1 234,56` with a no-break space, `1234.56`).
- "Follow the language" uses the language's `date_format` and `number_format` from `/languages`.
- The preview line, "It is :time on :date where you are, in :language.", uses the person's zone, the
  chosen time format, the date format (or the language's), and the language's label.

`java.time` runs on the JVM, so every example is unit tested. The clock is injected.

**Rationale**: the web computes these on the server. The app needs them before and after each change,
and the rules are formatting rules, not business rules. If the app asked the server, it would need an
endpoint for examples.

## R9. The note that the app follows the phone

**Decision**: one line under the top bar, a new string (it does not exist on the web): "These
preferences apply to Monica on the web and to the emails it sends. This app follows your phone's
language and formats." In French: "Ces préférences s'appliquent à Monica sur le web et aux e-mails
qu'il envoie. Cette application suit la langue et les formats de votre téléphone." (French
typography: a typographic apostrophe.)

## R10. Strings

**Decision**: every text of the page reuses the web's English and its `lang/fr_FR.json` translation.
All of them exist there (checked: section titles, descriptions, options, help, messages, search
texts, "Use my device"). The new strings are R9's note, "Update your Monica instance to change this
here.", and the connection-needed line if no existing string fits (the Profile screen's one is
reused when it does). `StringResourcesParityTest` checks that both languages have every key.

## R11. MCP

**Decision**: no MCP tool. MCP has no tools for the person's own settings (`specs/017` research R7),
and the `me/timezone` and `me/vault-list` endpoints have none either.

## R12. Navigation

**Decision**: `SettingsEntry.Preferences` gets `built = true`. `SignedInApp` gets
`PreferencesDestination`, and the drawer opens it the way it opens Profile (`launchSingleTop`). The
current entry is set from the destination, as `ProfileDestination` does today.
