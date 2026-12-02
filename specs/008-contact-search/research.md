# Research: Contact Search

All decisions below resolve the plan's technical context; none is left open.

## R1. One endpoint, always asked for the People group

- **Decision**: `GET /api/v1/vaults/{vault}/search?query=…&scope=vault|account&group=people&page=n&per_page=25`.
  The app always sends `group=people`.
- **Rationale**: `SearchRecords` honours `page` only when a `group` is named (`$this->group === null ? 1
  : $this->page`), so paging needs it anyway; and it keeps the answer to people only (spec,
  Assumptions). The answer's `data` is then empty (nobody found) or holds one group whose `total`
  and `next_page` drive paging. No Monica change is needed.
- **Alternatives considered**: asking without `group` and filtering `type == contact` on the phone —
  rejected: wasted entity and life-event results, and no paging beyond page 1.

## R2. When to ask: 300 ms after typing stops, latest answer only

- **Decision**: the same flow as People (`specs/007-people-list/research.md`, R8): a `MutableStateFlow`
  of (text, scope), `debounce(300)`, `distinctUntilChanged`, `collectLatest`. The keyboard's search
  key and Try again ask at once. A text with fewer than two letters or digits is never sent; the
  screen shows the "too short" state.
- **Rationale**: same pause as People (spec, Assumptions); `collectLatest` cancels an older request so
  an old answer never replaces a newer one (FR-003). Counting letters and digits mirrors the
  instance's own rule ("Type at least two letters or digits"), so a 422 never happens in practice;
  should one come anyway, it is shown as the too-short state.
- **Alternatives considered**: a Search button as on the web — rejected: typing-then-tapping is
  slower on a phone and People already searches as you type.

## R3. Offline: search the copy of People already on the phone

- **Decision**: when the instance cannot be reached (`AuthError.Unreachable` or `Timeout`), the
  repository reads the existing People copy (`OfflineCopy.people.one(vault, filter)` for every
  filter) of the vault, or of every vault in `OfflineCopy.vaults.all()` for "Every vault". People are
  merged by id (first seen wins), matched with `SearchText.matches` on the name and the `details`
  (list columns), sorted by name with a locale collator, and returned with the oldest `syncedAt` of
  the copies used. No table, column or schema version is added.
- **Rationale**: clarification of 2026-12-02 (option B): nothing new is stored, the copy's rules
  (encryption, erasure) already apply. Merging filters covers people kept only under Favourites or
  Partial. Matching every word in any order, ignoring case and accents, is the instance's rule
  without its typo tolerance (spec, Edge Cases).
- **Alternatives considered**: storing online search answers — rejected by FR-015 (and pointless:
  they would only match the same text again); syncing every contact — option C/D of the
  clarification, rejected.
- **Not offline**: `NotAllowed`, `ServerError`, `Unavailable`, `Certificate`… are the instance
  answering or refusing: they show their error, never the copy (FR-015c).

## R4. "Search is unavailable": HTTP 503 becomes `AuthError.Unavailable`

- **Decision**: `ApiClient.finish` maps 503 to a new `AuthError.Unavailable` ("The instance cannot
  answer right now. Try again in a moment." / "L’instance ne peut pas répondre pour le moment.
  Réessayez dans un instant."). The search screen shows the web's own notice for it instead of the
  generic message. 429 stays `ServerError` (generic error with Try again, spec Edge Cases).
- **Rationale**: the search answers 503 when its engine is down (API docs). Today 503 is folded into
  `ServerError`; a distinct value is the smallest change, and it gives every other screen a more
  accurate message during instance maintenance (Laravel also answers 503 then).
- **Alternatives considered**: passing the HTTP status in `ApiResult.Failed` — rejected: widens a
  type every screen matches on, for one screen's need.

## R5. Highlighting and accent-insensitive matching: one pure file

- **Decision**: `search/SearchText.kt` holds pure functions: `words(text)` (split on whitespace, drop
  empties), `isLongEnough(text)` (≥ 2 letters or digits), `fold(text)` (NFD, strip combining marks,
  lowercase with `Locale.ROOT`, keeping a map back to original indexes), `matches(words, fields)`,
  and `highlights(text, words): List<IntRange>`. The screen turns ranges into an `AnnotatedString`
  with bold weight plus a tinted background.
- **Rationale**: one implementation for the online highlight (FR-012) and the offline match (R3),
  fully unit tested on the JVM (constitution, Principles III and IV). Bold plus background keeps the
  highlight visible without colour alone; the "where found" line still says why (FR-012).
- **Alternatives considered**: using the instance's highlight — the API returns only `matched`
  label/excerpt, not marks; a regex library — not needed.

## R6. Screen: its own destination above the dashboard, with a back arrow

- **Decision**: `SearchDestination(vaultId)` pushed from the dashboard's Search button; a
  `TopAppBar` with a back arrow and the title "Search" (web: `__('Search')`), then the round field
  (People's look) labelled "Search for", the help line, a two-option `SingleChoiceSegmentedButtonRow`
  "This vault" / "Every vault", then the state. No bottom bar.
- **Rationale**: search is a task you leave with Back (FR-001); the vault switcher and account button
  would invite leaving the vault mid-search. The segmented row is Material 3's single choice among
  two, read by TalkBack as such (FR-019).
- **Alternatives considered**: Material `SearchBar` expanding in place on the dashboard — rejected:
  the help line, scope choice and long paged results fit a full screen better, and its expanded
  state is harder to keep across process death.

## R7. Keeping the text and scope: `SavedStateHandle`

- **Decision**: the view model reads and writes `query` and `scope` through `SavedStateHandle`
  (`createSavedStateHandle()` in its `viewModelFactory`). On re-creation with a long-enough text, it
  asks again.
- **Rationale**: FR-009 requires the text and scope to survive the system stopping the app; this is
  the official mechanism and needs no new dependency (it comes with Navigation Compose). Results are
  not saved: they are asked again.
- **Alternatives considered**: `rememberSaveable` in the screen — rejected: it would move state out of
  the view model (Principle II).

## R8. Rows: People's face, no photo, no tap

- **Decision**: `FaceCircle` with the name's initials (`vault/Initials`) and no colour pair (neutral),
  the name with highlights, an "Archived" badge (key `search_archived`; the web's `fr_FR` gives the
  plural "Archivés" for a column title, so the badge uses the singular "Archivé") and, with "Every
  vault", the vault's name as a badge. A second line "label · excerpt",
  label only when `excerpt` is null, nothing when `matched` is null. Rows are not clickable
  (FR-013); TalkBack reads them as one merged item.
- **Rationale**: the answer has no photo or colour (spec, Assumptions); same look as People.

## R9. Paging: 25 per page, next page near the end

- **Decision**: `per_page=25` (instance default), the next page asked when the last visible row is
  within 5 of the end (`shouldLoadMore` from People), people already listed are dropped. Offline
  results are not paged.
- **Rationale**: spec Assumptions; reuses People's tested helper.

## R10. Wording

| Key | English | French | Source |
|-----|---------|--------|--------|
| `search_title` | Search | Rechercher | web `Search` |
| `search_label` | Search for | Rechercher | web |
| `search_placeholder` | A name, a word, a detail | Un nom, un mot, un détail | web |
| `search_help` | Looks in names, field values, life event descriptions, and the names of linked people and records. | (web fr_FR) | web |
| `search_scope_label` | Where to search | Où rechercher | web |
| `search_scope_vault` | This vault | Ce coffre | web |
| `search_scope_account` | Every vault | Tous les coffres | web |
| `search_idle_title` | Nothing searched yet | Aucune recherche pour l’instant | web |
| `search_idle_body` | Finds people by their name, what is written on them, and the people linked to them. | Trouve les personnes par leur nom, ce qui est écrit sur elles et les personnes qui leur sont liées. | new (web's line names entities and life events, not listed here) |
| `search_too_short` | Type at least two letters or digits to search. | (web fr_FR) | web |
| `search_count_vault` (plural) | %1$d result for “%2$s” in this vault | (web fr_FR) | web |
| `search_count_account` (plural) | %1$d result for “%2$s” in every vault | (web fr_FR) | web |
| `search_nothing_title` | Nothing matches “%1$s” | (web fr_FR) | web |
| `search_nothing_hint_vault` | Try another spelling, or search every vault. | (web fr_FR) | web |
| `search_nothing_hint_account` | Try another spelling or a shorter word. | (web fr_FR) | web |
| `search_unavailable_title` | Search is unavailable right now | La recherche est indisponible pour le moment | web |
| `search_unavailable_body` | The search engine of this instance cannot be reached. Everything else works, and what you save now will be found once it is back. | (web fr_FR) | web |
| `search_offline_notice` | Offline: only the names and details of the people kept on this phone are searched, as of %1$s. | Hors ligne : seuls les noms et détails des personnes gardées sur ce téléphone sont cherchés, à la date du %1$s. | new |
| `search_offline_nothing` | Nobody kept on this phone matches “%1$s”. | Personne parmi celles gardées sur ce téléphone ne correspond à « %1$s ». | new |
| `search_needs_connection` | Searching needs a connection. | La recherche a besoin d’une connexion. | reuse `people_search_offline` |
| `search_archived` | Archived | Archivé | web (singular) |
| `auth_error_unavailable` | The instance cannot answer right now. Try again in a moment. | L’instance ne peut pas répondre pour le moment. Réessayez dans un instant. | new |

French texts marked "(web fr_FR)" are copied from `../monica/lang/fr_FR.json` during implementation;
`StringResourcesParityTest` checks both files.
