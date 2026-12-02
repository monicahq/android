# Research: People List

Decisions taken while planning `specs/007-people-list`. Each one says what was chosen, why, and what
was set aside.

## R1. One endpoint, no Monica change

- **Decision**: Everything comes from `GET /api/v1/vaults/{vault}/contacts` (`filter`, `query`,
  `sort=name`, `direction=asc`, `page`, `per_page`). Each contact carries its `columns` (the vault's
  people-screen columns, values already written by the instance), `is_favourite`, `is_partial`,
  `is_me`, `avatar`, `last_interaction_at` (what "Last spoke" reads), and the page carries
  `meta.total`.
- **Rationale**: The spec's clarifications chose the web's groups and columns, which the API
  already gives. There is no workaround and no private route.
- **Alternatives**: Adding the sort letter and the relationship to the API. Set aside by the
  clarifications.

## R2. Paging: 50 per page, the next page loaded near the end

- **Decision**: Each page holds `per_page=50` people. The view model asks for page `n+1` when the
  list shows one of its last 10 rows and `loaded < total`. Only one page loads at a time. A page that
  fails keeps the rows already loaded and shows a "Try again" row at the end (FR-017). The instance
  orders by name and then by id, so pages do not overlap. A row whose id is already loaded is still
  dropped, in case the list changed on the web while paging.
- **Rationale**: 50 rows fill several screens, and paging through 1,000 people takes 20 requests
  spread over the scroll, well under 60 per minute (SC-004). Paging3 would add a library for one
  list. A plain "load more" in the view model is enough and easy to test (Principle I).
- **Alternatives**: Paging 3 (a new dependency, and harder to fake). 100 per page (heavier first
  answer). Loading the whole vault at once (too many requests for large vaults).

## R3. Counts: three totals, asked with `per_page=1`

- **Decision**: When the screen opens or refreshes, three requests run in parallel: the current
  filter's first page (50 rows), plus `filter=favourites&per_page=1` and `filter=names-only&per_page=1`
  for their `meta.total`. Everybody's total comes from its own page, or from `filter=all&per_page=1`
  when another chip is selected. The chips show these totals, which ignore the search (as on the web,
  where the chips count the grouping). The headers under Everybody show the favourites' total and
  Everybody's total minus it. While a search is typed, one more request,
  `filter=favourites&query=…&per_page=1`, gives the headers' favourites count for that search.
- **Rationale**: The app counts nothing itself (FR-004, FR-010). It only subtracts one of the
  instance's totals from another, the same thing the web's two runs show. Three small requests per
  opening, plus two per search, stay far under the rate limit.
- **Alternatives**: Counting favourites among the loaded rows. Wrong as soon as the favourites run
  across more than one page.

## R4. Groups: favourites first, under Everybody only

- **Decision**: A pure function `peopleGroups(rows, filter, favouritesTotal, total)` splits the loaded
  rows into at most two runs, "Favourites" and "Everybody else", only when the filter is Everybody and
  `favouritesTotal > 0`. It relies on the instance putting favourites first, the way the web does
  (`ContactsViewModel::groups`). Each header is a sticky `LazyColumn` header.
- **Rationale**: This is clarification 1, and it reads the same as the web.
- **Alternatives**: Letter headers. Rejected in clarification 1.

## R5. The second line: the vault's columns, except Last spoke

- **Decision**: A row keeps `details: List<String>`, which holds every value of every column whose
  `source` is not `last-spoke`, in the instance's order. The screen joins them with " · " (a string
  resource, so a language can change the separator). With no values, there is no second line.
  Partial contacts start their second line with "Partial contact".
- **Rationale**: This is clarification 2. The instance already writes the values (dates, phone
  labels), so the app formats nothing (FR-006).
- **Alternatives**: Showing only the first column (loses information). Column headers (no room on a
  phone).

## R6. "Last spoke": the instance's date, worded like the timeline

- **Decision**: `last_interaction_at` (seconds) becomes the day it falls on in the phone's zone. The
  existing `timelineAgo` (day precision) turns it into `Ago`. The `agoText` composable moves from
  `VaultScreen.kt` to `ui/RelativeTime.kt` so that both screens use it. When the value is null, the
  row says "Not yet". The person's own contact shows nothing there.
- **Rationale**: The design writes "3 weeks ago". The dashboard already words days this way in both
  languages with ICU. The app works out nothing from life events (FR-007).

## R7. Face colours: the contact's colour mapped to the measured palette

- **Decision**: A contact's `avatar_colour` is one of the instance's eight fixed colours
  (`Contact::AVATAR_COLOURS`). A pure function `faceColour(hex)` maps each one to the closest pair of
  the existing `VaultColour` palette, whose initial and tint are measured at 4.5:1 in light and dark:
  sky → Teal, indigo → Blue, purple → Violet, pink → Plum, orange → Rust, yellow → Amber, green →
  Green, teal → Teal. Any other value maps to Slate. `FaceCircle` gains an optional colour pair. With
  none, it stays the neutral face of the vault list and the dashboard.
- **Rationale**: The design gives every face a colour, and the instance keeps a contact's colour fixed
  so that people learn to spot it. Reusing measured pairs meets contrast without measuring new ones
  (Principle VII).
- **Alternatives**: Drawing the hex directly with a 12% tint (yellow and sky fail 4.5:1). Neutral
  faces (lose the design's look).

## R8. Search: 300 ms after typing stops, latest answer only

- **Decision**: The query is a `MutableStateFlow<String>` in the view model, collected with
  `debounce(300)` and `collectLatest`. A new text cancels the request still running for the previous
  one (FR-009, acceptance 2.5). The text is trimmed. An empty text goes back to the filter's list,
  from the copy and then from the instance. Searches are never written to the copy.
- **Offline**: When a search fails with `Unreachable` or `Timeout`, the screen says "Searching needs a
  connection" in place of the list (FR-015). Any other error shows its own message, with Try again.
- **Rationale**: This is the platform's way to debounce, and it can be tested with the test
  scheduler (`advanceTimeBy`).

## R9. Offline copy: a `people_lists` table, one JSON row per vault and filter

- **Decision**: The copy goes to database version 4 with `AutoMigration(3, 4)`. It adds a table
  `people_lists`, whose `local_id` is `{vaultId}:{filter}`, with the five synchronisation columns,
  `vault_id` and `content` (JSON: rows without photo addresses, total, favourites total). It is
  written after every successful page without a search, and holds all the rows loaded so far. The
  chip counts are read from the three filters' totals in the copy. Orphan lists are deleted when a
  vault is removed or the vault list is replaced, as `vault_sections` are. A new `PeopleCopy`
  interface sits on `OfflineCopy`, and `FakeOfflineCopy` implements it.
- **Rationale**: The same shape as `vault_sections` (specs/006 R4): a list is always read and written
  whole, and one row per list keeps the migration trivial.
- **Alternatives**: Reusing `vault_sections` with new kinds. That mixes two screens' types in one
  table. A row per contact would be a real contacts table, which is premature until contacts are
  edited offline.

## R10. Navigation: People sits above its dashboard

- **Decision**: A new `PeopleDestination(vaultId)`. The dashboard's People tab pushes it, so Back
  returns to the dashboard (FR-001). People's Dashboard tab pops back to it. Choosing another vault in
  People's switcher navigates to `VaultDestination(new)` (popping up to the vault list) and then to
  `PeopleDestination(new)`, so Back still leads to that vault's dashboard (FR-002). Both pushes use the
  existing `ifOnTop` guard.
- **Rationale**: This keeps one back stack. Tabs inside a vault behave like Material's bottom
  navigation for two working destinations.

## R11. Shared vault chrome, extracted now that it has two screens

- **Decision**: The top bar (account, switcher, one trailing icon button) and the bottom bar move from
  `VaultScreen.kt` to a new `vault/VaultChrome.kt`:
  - `VaultTopBar(vault, switcherOpen, vaults, accountInitials, trailing, callbacks)`
  - `VaultNavigationBar(current: VaultTab, onDashboard, onPeople)`, where the tab given is shown
    selected, the other one is enabled, and Add contact, Things and Knowledge stay disabled.

  The switcher's vault list moves into `VaultRepository.switcherVaults(current)` (copy, else
  instance, else the current vault), so both view models make one call. `PhotoFetcher` (the "fetch
  the photos not on screen yet" loop of `VaultViewModel`) moves to `contact/` and is used by both view
  models.
- **Rationale**: Principle I allows an abstraction once there are two real users, and People is the
  second. It also avoids duplicate blocks that SonarQube's gate would flag.
- **Alternatives**: Copying the chrome into the People screen (two copies to keep the same).

## R12. Inactive controls and the screen's look

- **Decision**: Statistics (top bar), "Sorted by name", the rows, Add contact, Things and Knowledge
  use the platform's disabled state (`enabled = false`), as specs/006 R9 does. TalkBack then says
  "disabled", and a tap does nothing. A row that is disabled still reads its content as one merged
  item. The look follows the design with Material 3:
  - a 48 dp round `OutlinedTextField`-like search field with a leading icon;
  - `FilterChip`s with an icon and a count, scrolling sideways;
  - 40 dp faces;
  - the star as the existing filled `ic_star` in Amber's measured colour, with "Favourite" in the
    row's description;
  - "You" as a small outlined badge;
  - sticky headers in `labelSmall` caps on `surfaceContainer`.

  New vector drawables: `ic_star_outline` (the Favourites chip, as the design's "star") and
  `ic_profile` (Partial contacts), from the design system's icon set, plus `ic_statistics` (the
  design's three bars). `ic_people`, `ic_star`, `ic_search`, `ic_plus` and `ic_chevron_down` already
  exist.
- **Rationale**: Material 3 components bring their own semantics (selected chips, a text field
  label, headings through `semantics { heading() }`) and 48 dp targets.

## R13. Wording

The web's English and French strings come from `lang/fr_FR.json` (listed in the spec, FR-021). New
strings:

| Key | English | French |
|---|---|---|
| `people_count` (plural) | %d person / %d people | %d personne / %d personnes |
| `people_sorted_by_name` | Sorted by name | Trié par nom |
| `people_you` | You | Vous |
| `people_partial_contact` | Partial contact | Contact partiel |
| `people_search_offline` | Searching needs a connection. | La recherche nécessite une connexion. |
| `people_details_separator` | " · " | " · " |
| `people_favourite` | Favourite | Favori |
| `people_statistics` | Statistics | Statistiques |
| `people_load_more_failed` | These people could not be loaded. | Ces personnes n’ont pas pu être chargées. |
