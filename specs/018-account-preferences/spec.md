# Feature Specification: Account Preferences

**Feature Branch**: `2026-12-09-account-preferences`

**Created**: 2026-12-09

**Status**: Draft

**Input**: User description: "je veux qu'on ajoute maintenant dans les settings, la gestion de l'onglet
preferences https://my.monicahq.com/settings/account/preferences qui est la dans l'app web. je veux
qu'on ait les memes features que l'app web dedans."

**Builds on**: `specs/017-settings-menu-profile` (the settings drawer, where **Preferences** is listed
in the **You** group and is today disabled with "Coming soon") and `specs/004-offline-reading`
(offline copies).

**Web app reference** (Monica repo):
- `resources/views/app/settings/account/preferences/index.blade.php` and its partials
  `_readable-addresses`, `_vault-list`, `_timezone` (layout and wording of every part).
- `app/Http/Controllers/App/Settings/Account/Preferences/PreferenceController.php` (language, time
  format, date format, number format, links; saved together, each change saved at once),
  `TimezoneController.php` (a zone, or a point on the map turned into the nearest city),
  `VaultListController.php` (show or skip the list of vaults).
- `app/ViewModels/Settings/Account/Preferences/PreferencesViewModel.php` (the options, their examples,
  "Follow the language", the preview sentence), `app/Enums/TimeFormatEnum.php`, `DateFormatEnum.php`,
  `NumberFormatEnum.php`, `app/Helpers/AvailableLocales.php`, `app/Helpers/TimezoneCatalogue.php`.

**What the web page holds**:
1. Section **Language and formats**, each row saved as soon as it is changed ("Your preferences are
   saved." / "They follow you to every device you sign in from."):
   - **Language** — "The language the application is shown in." One of the languages the instance
     offers, each with its region.
   - **Time format** — "How a time of day is written." 24-hour (14:00) or 12-hour (2:00 PM).
   - **Date format** — "The order the parts of a date are written in." Follow the language, Day
     first, Month first, Year first, Month spelled out, each shown with an example.
   - **Number format** — "The separators between the thousands and before the decimals." Follow the
     language, Comma and dot, Dot and comma, Space and comma, No separator, each with an example.
   - **Links** — "What a link to a vault or a person is written with. Turning names off keeps the
     ones you have already saved working." Readable names or Identifiers, each with an example.
   - A preview line: "It is :time on :date where you are, in :language."
2. Section **Vaults** — switch **Show the list of vaults** ("When this is off, you go straight to your
   default vault."), help "Why would I turn this off?" ("If you keep everything in one vault, the list
   holds a single card you click every time. While it is off, your default vault cannot be
   deleted."), messages "The list of vaults is shown again." / "You now go straight to your default
   vault."
3. Section **Time zone** — help "Does this move my reminders?" ("No. Your time zone decides how dates
   and times are written for you. Each reminder keeps the time zone it was created with…"), a search
   "Search a city or a country" ("Type a city, or a country to see its cities.", "No city by that
   name. Try the country instead."), the current zone with its offset and clock ("Your time zone",
   ":offset · :clock now"), a world map to click, a sentence describing the zone, "Use my device",
   messages "Your time zone is saved." / "Dates and times now read the way they do where you are."

**What the API lacks.** `GET /me` already returns `locale`, `timezone`, `time_format`, `date_format`,
`number_format` and `shows_vault_list`; `PUT /me/timezone` and `PUT /me/vault-list` already exist.
The API cannot change the language, the time, date and number formats or the links style, does not
return the links style, and does not say which languages the instance offers. As the constitution
requires, this feature adds them to Monica first (Story 0, FR-M-001 to FR-M-005).

## Clarifications

### Session 2026-12-09

- Q: Should the Android app itself follow these preferences (its language, formats, time zone, vault
  list), or only manage them? → A: Manage only. The screen reads and changes the account's
  preferences, which apply wherever the instance uses them (the web, emails). The app keeps following
  the phone for its own language and formats; applying them in the app is a later feature.
- Q: Which ways of choosing the time zone does Android offer (the web has search, a world map and "Use
  my device")? → A: Search a city or a country, and "Use my device" taking the phone's zone. No world
  map.
- Q: Include the web's **Links** preference, which only affects web addresses and is missing from the
  API? → A: Include it, adding it to the API.

## User Scenarios & Testing *(mandatory)*

### User Story 0 - The Monica API manages every preference (Priority: P1, prerequisite)

A program holding a token for a person can read and change every preference the web's Preferences
page offers, and learn which languages the instance offers, with the same rules and messages as the
web.

**Why this priority**: Without it the app could only change the time zone and the vault list. The
constitution forbids working around a missing endpoint.

**Independent Test**: On an instance with these changes, with a token: list the languages, change the
language, clock, date format, number format and links style, read them back from the profile; send an
unknown language or format and see it refused.

**Acceptance Scenarios**:

1. **Given** a token, **When** the languages are asked for, **Then** the answer lists every language
   the web's Language row offers, with its label, its region and the date and number format it
   follows by default.
2. **Given** a token, **When** a language, time format, date format (or none, to follow the
   language), number format (or none) and links style are sent, **Then** they are saved as from the
   web and the profile returns them, the links style included.
3. **Given** an unknown language, time format, date format, number format or a links value that is
   not true or false, **When** it is sent, **Then** it is refused with the web's message and nothing
   changes.
4. **Given** only some preferences are sent, **Then** the others keep their stored value.

---

### User Story 1 - See my preferences (Priority: P1)

From the settings drawer, the person taps **Preferences** (no longer "Coming soon"). The screen shows,
as the web does, the sections Language and formats, Vaults and Time zone, with the current value of
every preference and the preview line.

**Why this priority**: The way into every other story; on its own it already tells the person how
their account is set.

**Independent Test**: Open the drawer, tap Preferences, compare each value with the web page of the
same account.

**Acceptance Scenarios**:

1. **Given** a signed-in person, **When** they open the drawer, **Then** Preferences is enabled and
   tapping it closes the drawer and opens the Preferences screen, Preferences highlighted as current.
2. **Given** the screen opens, **Then** it shows Language, Time format, Date format, Number format,
   Links, the preview line, Show the list of vaults and the time zone, each with the value the web
   shows for that account and the web's wording, in English and French.
3. **Given** the screen, **Then** a short note says these preferences apply wherever Monica uses them
   (the web app, emails) while this app follows the phone's language and formats.

---

### User Story 2 - Change my language and formats (Priority: P1)

The person taps a row of Language and formats, sees the choices with their examples, picks one, and
it is saved at once. The preview line changes to match.

**Why this priority**: The core of the page.

**Independent Test**: Change the date format to Year first, see the preview change and the
confirmation; reload the web page and see Year first.

**Acceptance Scenarios**:

1. **Given** the Language row, **When** it is tapped, **Then** the languages the instance offers are
   listed by label with their region, the current one marked, and choosing one saves it.
2. **Given** the Time, Date or Number format row, **When** it is tapped, **Then** every choice is
   shown with its example (Date and Number also with "Follow the language" and that language's
   example), the current one marked, and choosing one saves it.
3. **Given** the Links row, **When** it is tapped, **Then** Readable names and Identifiers are shown
   with their example addresses and choosing one saves it.
4. **Given** a choice is saved, **Then** "Your preferences are saved." and "They follow you to every
   device you sign in from." are shown and announced, and the preview line reads the new value.
5. **Given** the instance refuses the change, **Then** its message is shown and announced and the
   previous value stays shown.

---

### User Story 3 - Choose my time zone (Priority: P2)

In Time zone, the person sees their current zone, its offset and its clock. They search a city or a
country and pick a result, or tap "Use my device" to take the phone's zone. It is saved at once.

**Why this priority**: Matters to anyone who moves or travels; less often changed than formats.

**Independent Test**: Search "Lisbon", pick it, see "Your time zone is saved." and Europe/Lisbon as
current; tap "Use my device" and see the phone's zone become current.

**Acceptance Scenarios**:

1. **Given** the section, **Then** it shows "Your time zone", the zone, ":offset · :clock now" and
   the sentence describing it, as the web does.
2. **Given** a search of a city, **When** results show, **Then** each gives the city, the zone, its
   offset and its clock, the current one marked; a country lists its cities; nothing found says "No
   city by that name. Try the country instead."
3. **Given** a result or "Use my device" is chosen, **Then** the zone is saved, "Your time zone is
   saved." and "Dates and times now read the way they do where you are." are shown and announced,
   and the preview line follows.
4. **Given** the phone's zone is one the instance refuses, **Then** the instance's message is shown
   and the person can search instead.
5. **Given** the help "Does this move my reminders?", **When** it is opened, **Then** the web's
   answer is shown.

---

### User Story 4 - Show or skip the list of vaults (Priority: P3)

In Vaults, the person turns **Show the list of vaults** on or off. It is saved at once, with the web's
message.

**Why this priority**: Useful mostly to people with one vault; it changes the web, not this app.

**Independent Test**: Turn it off, see "You now go straight to your default vault."; turn it on, see
"The list of vaults is shown again."; check the web follows.

**Acceptance Scenarios**:

1. **Given** the switch, **When** it is turned off or on, **Then** it is saved and the matching web
   message is shown and announced.
2. **Given** the help "Why would I turn this off?", **When** it is opened, **Then** the web's answer
   is shown.
3. **Given** the instance refuses, **Then** the switch goes back to its previous position and the
   message is shown.

---

### User Story 5 - Read my preferences offline (Priority: P3)

Without a connection, the Preferences screen shows the last copy of the preferences, says it is not up
to date and since when. Every change stays online.

**Why this priority**: Required by the constitution for every screen showing instance data.

**Independent Test**: Open Preferences once online, go offline, reopen it, see the copy and the
notice; try to change a value and see that a connection is needed.

**Acceptance Scenarios**:

1. **Given** a copy and no connection, **When** Preferences opens, **Then** it shows the copy and the
   offline notice with its date.
2. **Given** no connection, **When** a change is tried, **Then** it is disabled or refused with a
   message that a connection is needed, and the shown value does not change.
3. **Given** no copy and no connection, **Then** the connection error is shown as on other screens.

---

### Edge Cases

- The instance does not have the new endpoints yet (older Monica): Vaults and "Use my device" still
  work; the Language and formats rows and the time zone search show their values but say the instance
  must be updated, and cannot be used.
- A preference changed on the web meanwhile: the screen shows the instance's value on next open or
  refresh.
- Two changes in quick succession: each is saved in order and the screen ends on the last one chosen;
  a failed one does not undo the others.
- The account language is one the app does not ship (for instance German): it is listed and chosen
  normally; the app itself stays in the phone's language, as the note says.
- The phone's zone is an alias or offset zone (for instance `Etc/GMT+3`) the instance refuses: its
  message says so and search remains.
- The current zone or language is not in the lists (removed from the instance): it is still shown as
  current, by its code.
- The person switches instance (multi-instance): the screen shows the preferences of the current
  instance's person only.
- The session expires or is revoked while on Preferences: the app behaves as on every other screen.
- Largest font, long language and city names, right-to-left examples: everything wraps, nothing is
  cut, TalkBack reads each value whole.

## Requirements *(mandatory)*

### Functional Requirements (Monica: API, documentation)

- **FR-M-001**: The profile answer MUST return the links style (readable names or identifiers).
- **FR-M-002**: The API MUST let a token change the language, time format, date format (or none),
  number format (or none) and links style, each optional, with the web's validation and messages, and
  MUST return the updated profile.
- **FR-M-003**: The API MUST list the languages the instance offers, with the label, the region and the
  default date and number formats the web uses for "Follow the language", and MUST list the time zones
  the web's search offers, with their city and country in the person's language.
- **FR-M-004**: These changes MUST be rate limited and written to the account log as the web's are.
  No MCP tool is added, consistent with `specs/017-settings-menu-profile` (MCP has no user tools).
- **FR-M-005**: The public API documentation and the OpenAPI document MUST describe each new
  endpoint and attribute; Monica's feature tests MUST cover each; the change follows Monica's own
  definition of done and is made in its own branch and pull request.

### Functional Requirements (Android app)

- **FR-001**: The drawer's **Preferences** entry MUST be enabled and open the Preferences screen,
  highlighted as current; the screen's top bar MUST be titled "Preferences", open the drawer, and be
  left with Back to where the person was.
- **FR-002**: The screen MUST show the sections Language and formats, Vaults and Time zone, in the
  web's order, with the web's titles, descriptions, help texts and messages in English and French,
  reusing the web's translations.
- **FR-003**: The screen MUST say that these preferences apply wherever Monica uses them and that this
  app follows the phone's language and formats.
- **FR-004**: Language, Time format, Date format, Number format and Links MUST each open a choice
  listing every option of the web with its example, the current one marked, and MUST save the chosen
  option at once, keeping every other preference unchanged.
- **FR-005**: The preview line MUST show the current time and date in the person's time zone, written
  with their chosen formats and language, and MUST follow every saved change.
- **FR-006**: The Vaults switch MUST save at once and show the web's message for the new state.
- **FR-007**: The time zone MUST be chosen by searching a city or a country, or with "Use my device"
  taking the phone's zone; it MUST be saved at once. Each result MUST show city, zone, offset and
  clock. No map is shown.
- **FR-008**: Every save MUST show and announce the web's confirmation; every refusal MUST show and
  announce the instance's message and keep the previous value shown.
- **FR-009**: When the instance lacks the new endpoints, the Language and formats rows and the time
  zone search MUST show their values, be disabled, and say the instance must be updated; the Vaults
  switch and "Use my device" keep working.
- **FR-010**: The screen MUST follow the offline rules: show the last copy with the not-up-to-date
  notice and its date; every change stays online and says a connection is needed.
- **FR-011**: Changing these preferences MUST NOT change the app's own language, formats, time zone or
  start screen.
- **FR-012**: Every part of the screen and of its choices MUST meet the constitution's accessibility
  rules (48 dp targets, headings, names, roles and states such as the selected option and the switch,
  announced confirmations, contrast in light and dark, largest font, reduced motion).

### Key Entities

- **Preferences (of the person)**: language, time format, date format or none, number format or none,
  links style, whether the list of vaults is shown, time zone. Belong to the person signed in on one
  instance.
- **Language**: a code the instance offers, its label, its region, and the date and number formats it
  follows by default.
- **Time zone**: a canonical zone, its city and country, its offset and current clock.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: From the vault list, a person reaches Preferences in 2 taps and changes any preference in
  2 more.
- **SC-002**: 100% of the preferences of the web page can be read and changed from the phone on an
  instance with the new Monica version, and each change is visible on the web right after.
- **SC-003**: A person finds and saves a time zone by city in under 20 seconds.
- **SC-004**: With TalkBack, every row, option, switch, search result and confirmation is announced
  with a name, a role and a state, and every change can be completed.
- **SC-005**: Offline, the screen shows the last values with the notice, and no change is lost silently.
- **SC-006**: The API documentation and OpenAPI describe every new endpoint and attribute, and
  Monica's tests cover each.

## Assumptions

- The Monica changes (Story 0) are made in the Monica repository (`../monica`) on their own branch and
  pull request, before the app stories needing them; FR-009 covers instances without them.
- Each change is saved at once, as on the web; there is no Save button.
- The time zones offered are the ones the web's search offers, as the instance lists them, with city
  and country in the account's language. A zone the instance refuses is reported with its message.
- The world map of the web is left out on purpose (imprecise and hard to make accessible on a phone);
  search covers the same need.
- The Links style changes only web addresses; it is offered for parity and has no effect in the app.
- Applying these preferences inside the app (its language, formats, time zone, opening the default
  vault directly) is a later feature.
- Unit tests cover the Preferences ViewModel (load, each change, each refusal, offline, missing
  endpoints, the preview, the zone search and "Use my device") and the repository; screens stay
  stateless and are checked with previews and by hand (no UI tests).
