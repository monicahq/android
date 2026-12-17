<!--
SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
SPDX-License-Identifier: AGPL-3.0-or-later
-->

# Architecture

We follow Google's [Guide to app architecture](https://developer.android.com/topic/architecture)
and keep it as simple as possible. This page shows what that means concretely in this repo.

## Layers

```
UI layer        Composable screens  ←  ViewModel (StateFlow<UiState>)
                         │ events            ▲ state
                         ▼                   │
Data layer                   Repository  →  data sources (network, Room, DataStore)
```

- Data flows **down** as state, events flow **up** as function calls (Unidirectional Data Flow).
- A **domain layer** (use cases) is only added when the same logic is needed by several ViewModels.

## Package layout

Organize by feature, not by technical type:

```
com.monicahq.android
├── MainActivity.kt           # welcome screen or SignedInApp, following the session
├── SignedInApp.kt            # navigation while signed in
├── ui/theme/                 # Material 3 theme, vault colours
├── network/                  # ApiClient: the only class that sends requests
├── offline/                  # the encrypted offline copy, erased with the session
├── vault/                    # one package per feature
│   ├── Vault.kt              # the feature's types
│   ├── VaultRepository.kt    # its endpoints and JSON
│   ├── VaultsViewModel.kt    # one per screen, with its UiState
│   └── VaultsScreen.kt       # stateful entry + stateless screen
└── account/
```

## A screen, the reference way

```kotlin
// UI state: one immutable type describing everything the screen shows.
sealed interface ContactsUiState {
    data object Loading : ContactsUiState
    data class Success(val contacts: List<Contact>) : ContactsUiState
    data object Error : ContactsUiState
}

class ContactsViewModel(
    private val repository: ContactsRepository,
) : ViewModel() {
    val uiState: StateFlow<ContactsUiState> =
        repository.contacts()
            .map<List<Contact>, ContactsUiState> { ContactsUiState.Success(it) }
            .catch { emit(ContactsUiState.Error) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ContactsUiState.Loading)
}

// Stateful entry point: wires the ViewModel. Not tested directly.
@Composable
fun ContactsRoute(viewModel: ContactsViewModel, onContactClick: (Long) -> Unit) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    ContactsScreen(uiState = uiState, onContactClick = onContactClick)
}

// Stateless screen: pure function of its inputs, no logic. Its states are tested through the ViewModel.
@Composable
fun ContactsScreen(uiState: ContactsUiState, onContactClick: (Long) -> Unit) { /* ... */ }
```

## Rules of thumb

- No business logic in composables; no Android `Context` in ViewModels.
- Repositories expose `Flow` for observable data and `suspend` functions for one-shot actions.
- Inject `CoroutineDispatcher`s; never call `Dispatchers.IO` directly inside a class.
- All user-visible text in `res/values/strings.xml`; give meaningful elements accessibility semantics.
- `MonicaApplication` creates the long-lived objects (DataStore, repositories) once, and
  ViewModel factories read them through `APPLICATION_KEY` (see `WelcomeViewModel.Factory`). Hilt
  replaces this container when several screens share several dependencies.
- Settings kept on the device (like the instance address) live in DataStore Preferences, behind a
  repository (`InstanceRepository`).
- Keep logic out of `*Screen.kt` and `*Sheet.kt` files: they are UI only and excluded from the
  coverage measure.

## Signing in and the session

Signing in follows OAuth 2.0 for native apps (RFC 8252): the instance's own sign-in page opens in a
Custom Tab, with PKCE, and the browser comes back to `com.monicahq.android:/oauth/callback`.

```
instance/   Instance.kt (addresses), InstanceChecker (is it a compatible Monica?), InstanceRepository
auth/       SignInManager (browser round trip), SessionManager (the session), AuthStore (encrypted),
            TokenEndpointClient (token, revoke), Pkce, AuthorizationRequest, AuthError
network/    HttpClients (no redirects, timeouts), ApiClient (authenticated calls to one instance)
welcome/    WelcomeViewModel (log in, sign up), InstanceSheetViewModel (check, switch)
account/    AccountViewModel + SettingsMenuDrawer (the settings menu: a drawer around every signed-in
            screen, opened from the account button), ProfileRepository + ProfileViewModel +
            ProfileScreen (photo, names, email address, account deletion; the person is kept with
            the session as the offline copy), Preferences + PreferencesViewModel +
            PreferencesScreen (language, formats, links, vault list, time zone; saved through
            ProfileRepository, kept with the session person), AccountLogs + AccountLogsRepository +
            LogsViewModel/LogsScreen + EmailsSentViewModel/EmailsSentScreen (the account log and
            the emails sent, read only, paged, kept in `account_parts`)
knowledge/  Knowledge (types, parsing, the Contents joined from folders and notes, title order) +
            KnowledgeRepository + KnowledgeViewModel/KnowledgeScreen (a vault's folders, notes and
            lists), NoteBlocks (a note's Markdown as blocks, parsed by commonmark-java) +
            NoteViewModel/NoteScreen (one note drawn natively); read only, kept in `knowledge_parts`
```

- `SessionManager` is the only owner of tokens: it stores, renews and ends the session, and exposes
  a `StateFlow<SessionState>` that never holds a token. `MainActivity` shows the welcome screen or
  the home from it.
- `MainActivity` shows `SignedInApp` while signed in: its navigation, view models and back stack
  are dropped as soon as the session ends.
- Every authenticated call goes through the `ApiClient` that `SessionManager.apiClient()` returns.
  It is bound to one instance and one session *generation*: logging out or switching instance
  starts a new generation, cancels the old client's calls and discards their results, so nothing
  about one instance reaches another. Credentials are only added to requests for the session's own
  origin, and redirects are never followed.
- Only one renewal reaches the instance at a time (Monica ends a session whose refresh token is
  presented twice). Network errors never sign the person out; only a refused renewal does.
- The session, the pending sign-in and a logout the instance has not heard about yet are stored
  encrypted with an Android Keystore key, in the `auth` DataStore, which backups exclude.
- Network calls read the whole response on OkHttp's threads (`Call.fetch()`), never on the main
  thread.

## Talking to the API

Three layers, each with one job. For a Laravel developer: `ApiClient` is the HTTP kernel and its
middleware, a repository holds the Actions of one resource, a ViewModel is the controller, and the
`UiState` with its stateless screen is the Blade view.

| Layer | Example | Knows | Never knows |
|---|---|---|---|
| `network/ApiClient` | `get(path, parse)`, `post(path, json, parse)`, `getImage(url)` | the token, renewal, origins, status codes → `ApiResult` | any endpoint but `/me` |
| repository, one per resource | `vault/VaultRepository` | the resource's endpoints, its JSON, paging | screens |
| ViewModel, one per screen | `vault/VaultsViewModel` | the screen's state and events | HTTP, JSON |
| `UiState` + `*Screen` | `VaultsUiState`, `VaultsScreen` | how it looks | where data comes from |

- A repository takes `SessionManager.apiClient()` at each call and never keeps it, so no call can
  reach a previous instance.
- `ApiResult` says how a call ended: `Success`, `Failed(AuthError)` (offline, server error,
  `Unavailable` for a 503...),
  `NotFound` (404), `Invalid(message, fields)` (422, the instance's own words for each field),
  `SessionEnded` (the app goes back to the welcome screen by itself) and `Discarded` (signed out
  meanwhile). Screens show `Invalid` texts as they are: the instance decides, in the account's
  language.
- No use case layer until two ViewModels share the same logic (constitution, principle I).
- A new resource is a new package (`contacts/`, `reminders/`...) with its repository, its
  ViewModels and its screens; its endpoints never go in `ApiClient`.

## Offline copy

Every screen showing instance data stays readable offline (constitution, principle VIII). The full
contract is `specs/004-offline-reading/contracts/offline-copy.md`; in short:

```
offline/   OfflineCopy (interface), RoomOfflineCopy (Room + SQLCipher), OfflineDatabase (tables, DAOs),
           SyncRule (the update rule), Passphrase (wrapped by the Keystore key `monica_offline`)
```

- The copy is a Room database encrypted by SQLCipher in `noBackupFilesDir/offline/`, which Android
  never backs up or transfers. Its passphrase is stored encrypted under a Keystore key of its own.
- `SessionManager` opens it when a session starts or is restored, and erases it in `endLocked()`,
  which every session end goes through, before `SignedOut` is published. At start it erases a copy
  that belongs to someone else, cannot be read, or has had no answer from the instance for 30 days.
  Erasure destroys the key first, then deletes the folder: it covers every table, so no feature
  erases its own data.
- A repository reads the copy (`cachedVaults()`) and, after each successful answer, writes it with
  the owner it captured before the call; a write for an owner that is no longer current is dropped.
- A ViewModel shows the copy at once, then the answer; when the answer fails it keeps the copy and
  sets `staleSince`, which the screen shows with `ui/StaleNotice`.
- Every table has the synchronisation columns (`local_id`, `server_id`, `sync_state`,
  `server_updated_at`, `synced_at`), and an answer never replaces nor deletes a row whose
  `sync_state` is not `synced`: offline writing can come later without changing any record's id.
  Writing offline is not allowed yet.
- Adding a resource: its table with the five columns, a migration tested against `app/schemas/`, a
  `cachedX()` read and a write after success in its repository, `staleSince` in its ViewModel,
  `StaleNotice` on its screen.
- Contacts' photos are fetched by `contact/AvatarRepository` with `ApiClient.getImage` (only on the
  instance's origin, with the token) and looked for in memory (an hour, per session), then in the
  copy's `photos` table (the bytes as served, by address; the latest 200 faces and the latest 30 field
  pictures, `PhotoKind`), then on the instance. Offline, a photo already kept shows however old it is.
  The copy keeps the photo addresses so the rows can ask for their photos, and the address of the
  signed-in person's own photo as the `photo` part of the account copy
  (specs/030-offline-photos, which replaces R4 and R7 of specs/005-vaults-list-details).
- A screen made of parts that load on their own keeps one row per part, so each has its own
  freshness: the vault dashboard stores each section as one JSON row of `vault_sections`
  (`vaultId:kind`), deleted with its vault (specs/006-vault-detail, R4).
- A paged list keeps what was loaded as one JSON row: the People screen stores each filter's rows
  (pages appended) in `people_lists` (`vaultId:filter`), deleted with its vault. A search is never
  kept, and offline it says that it needs a connection (specs/007-people-list).
- A search answered by the instance is never kept (the constitution's named exception). Offline,
  the vault search (`search/SearchRepository`) reads the People lists already kept, for the vault or
  every vault, and matches names and list columns on the phone, ignoring case and accents
  (`search/SearchText.kt`). It stores nothing of its own, so it needs no table and no erasure
  (specs/008-contact-search).
- A contact's page keeps each of its six parts (header, template pages, reminders, relationships,
  groups, timeline) as one JSON row of `contact_parts` (`vaultId:contactId:part`), deleted with its
  contact (a 404) and its vault. The template's pages are kept as the instance wrote them: values
  already formatted, field types as raw words, so a type the app does not know still shows its text
  (specs/009-contact-page, R3 and R6).
- The account's logs keep one JSON row of `account_parts` per list (`activity`, `latest_emails`,
  `emails`, pages appended) and per email opened (`email:{id}`, its copy). The database is already
  the account's, so the part is the whole key; it goes with the rest of the copy
  (specs/019-account-logs, R4).
- A vault's Knowledge keeps one JSON row of `knowledge_parts` for its Contents (`vaultId:contents`)
  and one per note opened (`vaultId:note:noteId`, its Markdown). A new Contents deletes the notes it
  no longer names, a 404 deletes the note, and every part goes with its vault
  (specs/020-knowledge-folders-notes, R6).
- Each template field is drawn by its type through one pure function, `fieldDisplay()` in
  `contact/ContactPageRules.kt`, from the data the instance adds for it (`choices`, `address_lines`,
  `record`, `file`, `stores_value`...). Without that data a field shows the instance's text, so an
  older instance still reads (specs/011-contact-template-pages, R6).
- Pictures of image and avatar fields are held in memory only, like faces, by a second
  `AvatarRepository` limited to 30. A file is downloaded only when tapped, by `contact/ContactFiles`,
  into `cacheDir/opened-files/` (never backed up), and handed to another app through the
  `FileProvider` `${applicationId}.files`, which shares that folder alone (`res/xml/file_paths.xml`).
  That folder is erased by `RoomOfflineCopy.erase()` (`erasedWith`), so erasure stays in one place,
  and a file older than a day goes at the next download (specs/011-contact-template-pages, R7 and R8).
- Writing goes to the instance first and never to the copy directly. A form has its own ViewModel
  (`NewVaultViewModel`, `contact/AddReminderViewModel`) that sends the change, shows the instance's
  refusals under the fields they name and keeps what was typed when the instance cannot be reached.
  Once the instance accepts, the screen reads the affected part again, and that answer refreshes the
  copy as any read does (specs/010-add-contact-reminder, R2).

## Navigation

Navigation Compose with type-safe routes, in `SignedInApp.kt`: `VaultsDestination` (start),
`VaultDestination(id)`, `PeopleDestination(vaultId)` and `SearchDestination(vaultId)` (each above
its vault's dashboard), `ContactDestination(vaultId, contactId)` (above the screen it was opened
from: People, Search, or another contact, so back walks back through the people opened; a person
found in another vault opens in their own vault),
`NewVaultDestination(hasVaults)`. A ViewModel that needs its route's
arguments gets them through its factory (`VaultViewModel.factory(id)`), so it stays a plain class in
unit tests. What must survive the system stopping the app (the search's text and scope) goes in a
`SavedStateHandle` given by the factory (`createSavedStateHandle()`); tests pass their own. Opening another vault from the vault switcher replaces the current vault screen
(`popUpTo<VaultsDestination>()`), so back always leads to the list; from People, the new vault's
People screen opens above its dashboard. The chrome every vault screen shares (top bar, vault
switcher, bottom bar) lives in `vault/VaultChrome.kt`.

### HTTPS and local development

Release builds only talk to `https://` instances, trusting the system's certificate authorities
(`res/xml/network_security_config.xml`). Debug builds override it
(`src/debug/res/xml/network_security_config.xml`) to accept `http://` and user-installed
certificate authorities, so the app can reach a Monica on the developer's machine: from the
emulator, the host is `http://10.0.2.2:8000` (or whatever port Monica serves on). Its `APP_URL`
must be that same address, since Monica builds its OAuth addresses from it.

## Languages

- English lives in `res/values/strings.xml` (default and fallback), each translation in
  `res/values-<lang>/strings.xml` with the same keys. French is provided.
- `generateLocaleConfig` (in `app/build.gradle.kts`) lists these languages in Android 13+'s
  per-app language setting; `res/resources.properties` says the default folder is English.
- A text that includes a value uses one format string (`Instance: %1$s`), never concatenation, so
  each language can place the value where its grammar wants it.

## Theme

`ui/theme` maps the Monica design system (shadcn-like greys, no accent colour, system sans) onto
Material 3 colour and type roles, in light and dark. There is no dynamic colour. Use
`MaterialTheme.colorScheme` and `MaterialTheme.typography` in screens, never raw colours.
The eight vault colours are content, not interface: `VaultColours.kt` holds a measured pair
(initial, tint) per colour and theme, each at least 4.5:1, and `VaultColour.colours()` picks the
pair of the theme in use.
- Add a Jetpack library (Hilt, Room, DataStore, WorkManager) only when a feature needs it,
  and justify it in the feature's `plan.md`.
