# Research: Vault Dashboard

Decisions taken while planning `spec.md`. Each one names what was chosen, why, and what was rejected.

## R1. Recently viewed needs one Monica API change: `sort=last-viewed`

- **Decision**: In the Monica repository, add a fifth value to `ContactSortEnum`: `last-viewed`. It sorts
  on `last_consulted_at`, is chronological, and can be unknown, so contacts never viewed come last. The
  contact list endpoint already validates `sort` against that enum and already returns
  `last_consulted_at` on each contact. The app asks for
  `GET /api/v1/vaults/{vault}/contacts?sort=last-viewed&direction=desc&per_page=5` and keeps the
  contacts that have a `last_consulted_at`, in the order given. These are the web's "Recently viewed":
  listed contacts only, the latest five, never viewed left out.
- **Rationale**: Today the API cannot answer this question (`sort` accepts only name, nickname,
  last-spoke and added). The constitution forbids working around a missing endpoint, for example by
  reading every contact and sorting on the phone. A sort value is the smallest change. It reuses the
  enum, the validation, the documentation table and the resource the endpoint already has, as
  `last-spoke` does.
- **Alternatives rejected**: a new `filter=recently-viewed` mixes ordering into the grouping enum. A
  dedicated `/recently-viewed` endpoint duplicates the contact list. Paging through every contact in
  the app is forbidden by the constitution and too heavy.
- **Consequence**: An instance without the change answers 422 for an unknown `sort`. The app then
  leaves the Recently viewed card out and keeps the other three (spec edge case). The web's contact
  list may gain the same sort in its menu. That belongs to the Monica pull request.

## R2. One request per section, from the vault's own endpoints

| Section | Request | Count | Rows |
|---|---|---|---|
| Timeline | `GET /vaults/{v}/life-events?slice=past&per_page=3` | `meta.total` | `data`, newest first |
| Needs your attention | `GET /vaults/{v}/reminder-occurrences?per_page=3` | `meta.total` | `data`, earliest first |
| Favourite people | `GET /vaults/{v}/contacts?filter=favourites&per_page=3` | `meta.total` | `data`, by name |
| Recently viewed | R1 | rows kept (≤ 5) | the first 3 kept |

- **Rationale**: Each endpoint is documented as giving the same data as the web dashboard.
  `reminder-occurrences` without a category returns overdue, today and the next seven days, "the same
  dates as the vault dashboard". `slice=past` is the web timeline's default. The favourites filter is
  the web's. `meta.total` gives the count, so the app computes nothing (FR-011). The one exception is
  Recently viewed, whose web count is the size of its list, capped at five.
- **Alternatives rejected**: a single "dashboard" endpoint in Monica would be one more API change for
  the same data. Four requests stay far below the limit of sixty per minute, even with a refresh.
- **Concurrency**: the vault, its four sections and the photos load in parallel, each in its own
  coroutine in the view model's scope. A section that fails does not stop the others (FR-023).

## R3. A repository for the dashboard, next to `VaultRepository`

- **Decision**: `vault/VaultDashboardRepository.kt` owns the four endpoints, their JSON and the copy of
  the sections, the way `VaultRepository` owns the vault endpoints. Its methods are `cachedSection`,
  `timeline`, `attention`, `favourites` and `recent`. The `ApiClient` is taken from `SessionManager`
  on each call, and the `Owner` is taken before each call (existing pattern).
- **Rationale**: Each endpoint has one consumer, the dashboard, so a repository per resource (life
  events, reminders, contacts) would be three classes with one method each. When the timeline,
  reminders and contacts screens arrive, their endpoints move to their own repositories
  (docs/architecture.md: one package per resource, created when needed).
- **Alternatives rejected**: adding these methods to `VaultRepository` would mix the vault resource
  with life events, reminders and contacts, and double its size.

## R4. Offline: one row per section, its content as JSON

- **Decision**: Room version 3 adds the table `vault_sections`, through `AutoMigration(2, 3)`. Each row
  holds one section of one vault: the five synchronisation columns, `vault_id`, `kind`, and `content`.
  `content` is the section (count and rows) serialized with kotlinx.serialization and stripped of photo
  addresses. `OfflineCopy` gains `sections: SectionCopy` with `one(vaultId, kind)` and
  `replace(owner, vaultId, content, now)`. Removing a vault, and a vault list answer that no longer
  holds a vault, also delete that vault's sections.
- **Rationale**: This follows R4 of specs/005 (faces in a JSON column rather than a table). The rows of
  a section are always read and written together and never queried alone. One row per section gives
  each section its own `synced_at`, so a section that failed shows its own copy (FR-023) while the
  others are fresh. Erasure needs no new code: the whole encrypted database goes (FR-022).
- **Alternatives rejected**: four normalised tables (life events, occurrences, people) would mean
  four DAOs and four migrations for data that is only ever shown, three rows at a time. One row per
  dashboard would lose per-section freshness.

## R5. Section state in the UI: per section, with one notice for the screen

- **Decision**: Each section is `Loading`, `Loaded(content, fromCopy)`, `Failed(error)` or
  `Unavailable` (older instance, Recently viewed only). The screen shows one "not up to date" notice
  under the top bar, dated from the oldest copy shown, reusing `ui/StaleNotice`. A section without a
  copy that fails shows the error and Try again inside its card.
- **Rationale**: A single notice matches the vault list and spec US4. Per-section states let three
  sections show when one fails.

## R6. What the screen says: pure functions, tested on the JVM

- **Decision**: `vault/VaultDashboard.kt` holds pure functions the screen calls, like
  `vault/VaultCard.kt` does for the cards, and `VaultDashboardTest` tests them:
  - `sectionCard(kind, state)` returns the title, the count, the rows to draw (≤ 3), the empty text,
    and the "see all" label when the total exceeds the rows shown.
  - `timelineAgo(happenedOn, precision, today)` returns a unit and an amount. It counts in days below a
    week, weeks below a month, months below a year, and years after that. A date known only to the
    month never counts in days or weeks; one known only to the year counts in years only. Unknown
    gives nothing. A future date gives "today" (it never happens for `slice=past`, but the clock can
    lie).
  - `attentionWhen(date, category, today)` gives Overdue, Today, or "in N days" (the instance's
    category decides, the app only counts the days).
  - `viewedWhen(viewedAt, now, zone)` gives Today, Yesterday, or the date, written without the year in
    the current year, as the web does (`VaultDashboardViewModel::day`).
  - `participantsLine(names)` joins the names with the locale's list separator.
- **Formatting**: the units are written with ICU `RelativeDateTimeFormatter` and the dates with
  `DateTimeFormatter.ofLocalizedDate`, in the screen's locale, as `ui/RelativeTime.kt` already does.
  Nothing is written by hand (constitution VI).

## R7. Faces: the same rules as the vault cards

- **Decision**: Rows with a person reuse the card's face. That means `personInitials(name)`, and the
  photo through `AvatarRepository` (in memory only, one hour). The photo address is
  `/api/v1/vaults/{v}/contacts/{c}/avatar`, the address the documentation gives for a contact's
  picture with a key, built only when the contact's `avatar` is not null. Attention rows about a
  contact show that contact's initials; rows about a group or an entity show a generic icon.
  Timeline rows show the generic life event icon (the API has no icon per type).
- **Rationale**: This is consistent with specs/005 FR-009 to FR-011a: photos never go on disk, and
  offline shows initials. The photo fetch loop of `VaultsViewModel` is repeated in `VaultViewModel`
  (about fifteen lines). It is extracted only if a third screen needs it (constitution I).

## R8. Navigation: switch in place, Back returns to the list

- **Decision**: Choosing a vault in the switcher navigates to `VaultDestination(id)` with
  `popUpTo<VaultsDestination>()`, so the back stack is always list → one vault. "All my vaults" pops
  back to `VaultsDestination`. `VaultRoute` receives `accountInitials` and `onAccountClick` like
  `VaultsRoute`, so the initials open the existing account sheet.
- **Switcher data**: the vaults kept on the phone (`VaultRepository.cachedVaults()`), already loaded
  by the list the person came from. Only when there is no copy does opening the menu ask
  `vaults()`. The current vault is ticked by id.

## R9. Inactive chrome: real Material controls, disabled

- **Decision**: Search, the "see all" buttons, and the People, Add contact, Things and Knowledge tabs
  are Material 3 controls (`IconButton`, `TextButton`, `NavigationBarItem`) with `enabled = false`.
  TalkBack then says "disabled", and the controls take Material's disabled look. Dashboard is the
  selected `NavigationBarItem`. Rows are not controls until the screens they would open exist: they
  are read as one item each (merged semantics) with no click action.
- **Rationale**: This fits clarification 3 ("shown but not functional") and FR-018. The platform's
  own disabled state is what TalkBack, Switch Access and keyboards understand. WCAG 2.2 exempts
  inactive controls from contrast, and the disabled look tells sighted people that the control does
  not work yet instead of letting them tap with no result.
- **Alternatives rejected**: controls styled as enabled that do nothing would be confusing and fail
  FR-018. A "coming soon" screen is excluded by FR-018.

## R10. Folding and the switcher live in the view model

- **Decision**: `VaultUiState` holds `folded: Set<SectionKind>` and `switcherOpen: Boolean`. The events
  `toggle(kind)`, `openSwitcher()` and `closeSwitcher()` change them. The view model survives
  rotation, which meets FR-012 ("for the life of the screen"). The fold uses
  `AnimatedVisibility`, which follows the system animator scale, so removing animations removes it
  (FR-013). The chevron rotation uses the same animation spec.
- **Alternatives rejected**: `rememberSaveable` in the screen would put state in the composable,
  against constitution II. A `SavedStateHandle` for process death is not asked for by the spec.

## R11. Icons: vector drawables from Material Symbols

- **Decision**: New `res/drawable` vectors, rounded Material Symbols (Apache 2.0) like the existing
  `ic_*`: `ic_search`, `ic_chevron_down`, `ic_chevron_right`, `ic_timeline`, `ic_reminder`,
  `ic_star`, `ic_clock`, `ic_life_event`, `ic_people`, `ic_things`, `ic_knowledge`, `ic_dashboard`,
  `ic_group`. Existing ones are reused: `ic_plus`, `ic_check`, `ic_vault`, `ic_person`.
- **Rationale**: This needs no icon library (constitution I). The design's icons map to these
  symbols.

## R12. Section colours from the vault palette

- **Decision**: Each section's round icon uses one of the theme's identity tints already used for
  vault squares (`ui/theme/VaultColours`), fixed per section. Timeline is blue, attention is amber,
  favourites is violet, recent is teal. Each colour is the tint behind the icon in light and dark,
  and keeps 3:1 contrast for the icon.
- **Rationale**: This matches the design's coloured circles without new colour tokens. Colour carries
  no meaning: the title says what the section is (constitution VII).

## R13. Wording

The web's English and its French translations (`lang/fr_FR.json`) are used wherever the web has the
text: Timeline/Chronologie, Needs your attention/À traiter, Favourite people/Personnes favorites,
Recently viewed/Consultés récemment, Overdue/En retard, Today/Aujourd'hui, Yesterday/Hier, Your
vaults/Vos coffres, Default/Par défaut, Search/Rechercher, Dashboard/Tableau de bord,
People/Personnes, Things/Objets, Knowledge/Connaissances, All reminders/Tous les rappels, All
favourites/Tous les favoris, Nobody here yet/Personne ici pour le moment, Nobody opened yet/Aucune
page ouverte pour le moment, Nothing on the timeline yet, Nothing due this week. For texts the web
does not have, the French is written in the same voice: All my vaults/Tous mes coffres, Add
contact/Ajouter un contact, See the whole timeline/Voir toute la chronologie, See all/Tout voir,
Switch vault/Changer de coffre, With %s/Avec %s, In %d days (plurals). The French of "Nothing on the
timeline yet" and "Nothing due this week" is copied from `lang/fr_FR.json` during implementation.
