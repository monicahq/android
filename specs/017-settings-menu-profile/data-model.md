# Data model: Settings menu and Profile

## Monica (server)

See [contracts/monica-api.md](contracts/monica-api.md) for the endpoints. Stored data does not
change: the user's photo, email and account already exist for the web. The API adds:

- `user.attributes.has_photo` (boolean) and `user.links.photo` (URL of the 96 px photo, or absent),
  in every user answer (`GET`/`PUT /me` and the new endpoints).
- `user.attributes.has_password` (boolean): whether the password check can be satisfied.
- `user.attributes.has_subscription` (boolean): whether deleting the account stops a paid
  subscription (only true on instances with billing).
- `user.attributes.uploads_available` (boolean): whether the account may upload files now.

`has_photo` being present is how the app knows the instance has this feature (research R5).

## Android

### `SignedInUser` (`auth/AuthStore.kt`, stored encrypted with the session)

| Field | Type | Since | Notes |
|---|---|---|---|
| `id` | String | 002 | |
| `name` | String | 002 | Full name as shown; email when both names are empty |
| `email` | String | 002 | |
| `timezone` | String? | 009 | |
| `firstName` | String | **017** | Default `""` for a session saved before |
| `lastName` | String | **017** | Default `""` |
| `emailVerified` | Boolean | **017** | Default `true` (nothing said until known) |
| `syncedAt` | Long? | **017** | When the instance last answered `/me` (phone clock, ms); null = at sign-in only |

New fields have defaults, so a stored session from an older app version still decodes (no
migration). It holds no photo address (research R4). It is erased with the session, never backed up
(AuthStore's existing rules), which satisfies Principle VIII for the profile copy.

### `Profile` (`account/Profile.kt`, in memory)

```text
Profile(
  user: SignedInUser,          // what the screen and the menu show
  photoUrl: String?,           // from links.photo; memory only
  features: ProfileFeatures,   // what the instance can do
  isCopy: Boolean,             // true when the last refresh failed offline
)
ProfileFeatures(photo: Boolean, email: Boolean, deletion: Boolean, uploads: Boolean,
                hasPassword: Boolean, hasSubscription: Boolean)
```

`ProfileFeatures.none` (old instance): everything false except the name, which `PUT /me` always took.

### `ProfileRepository` (`account/ProfileRepository.kt`)

The single source of truth for the person's profile while signed in.

| Member | Does |
|---|---|
| `profile: StateFlow<Profile?>` | Built from `SessionManager.state` (stored user) plus the last answer of `/me` (photo address, features) |
| `refresh(): ApiResult<Profile>` | `GET /me`; on success `SessionManager.updateUser(user)` |
| `saveName(first, last)` | `PUT /me` `{first_name,last_name}` |
| `putPhoto(bytes, mediaType)` | `POST /me/photo` multipart `photo`; `PhotoAnswer.UploadsOff` when the instance says so |
| `removePhoto()` | `DELETE /me/photo` |
| `changeEmail(email, password)` | `PUT /me/email` `{email,password}` |
| `deleteAccount(password)` | `DELETE /me` `{password}`; on 204 `SessionManager.accountDeleted()` |

Every successful answer carrying a user updates the stored user, so the menu header, the account
button's initials and Profile follow at once.

### `SessionManager` additions (`auth/SessionManager.kt`)

- `updateUser(user: SignedInUser)`: under `commitLock`, only when signed in as the same `user.id`
  in the same generation; saves the session with the new user and publishes `SignedIn(user, …)`.
- `accountDeleted()`: ends the session like `logOut()` but with `SignOutReason.AccountDeleted` and
  **without** revocation (the instance already deleted every token; a pending revocation would only
  fail for 30 days).

`SignOutReason` gains `AccountDeleted`; `WelcomeViewModel` maps it to a new notice `AccountDeleted` ("Your account is deleted. Everything in it is gone."), shown as an information, not
an error.

### Settings menu (`account/SettingsMenu.kt`, pure)

```text
enum class SettingsGroup(@StringRes caption) { You, ContactsAndTypes, Possessions, Account }

enum class SettingsEntry(group, @StringRes label, @DrawableRes icon, built: Boolean) {
  Profile(You, …, built = true),
  SecurityAndAccess, Preferences, Notifications, Logs, ExportAndImport,          // You
  ContactsAndMore, KeepInTouch, Templates, ValueLists, RelationshipTypes,
  LifeEventTypes,                                                                 // Contacts and types
  Locations, PossessionTypes, PossessionTags, PossessionConditions,               // Possessions
  Billing,                                                                        // Account
}

fun settingsMenu(): List<Pair<SettingsGroup, List<SettingsEntry>>>   // grouped, in order
```

### `AccountUiState` (`account/AccountViewModel.kt`, replaces the sheet's)

| Field | Was | Now |
|---|---|---|
| `name`, `initials`, `instanceUrl` | kept | |
| `email` | — | new, for the menu header |
| `photo: Avatar?` | — | new, fetched through `AvatarRepository` from `photoUrl` |
| `staleSince: Long?` | — | new: the copy's date when the last refresh failed offline |
| `sheetOpen` | removed | |
| `menuOpen` | — | new |
| `current: SettingsEntry?` | — | new: highlighted entry (Profile while on Profile) |
| `confirmSignOut` | kept | |

Events: `openMenu()`, `closeMenu()`, `openInstanceSettings()` (closes the menu), `askSignOut()`,
`dismissSignOut()`, `confirmSignOut()`, `setCurrent(entry)`. On init, `ProfileRepository.refresh()`
once per session.

### `ProfileUiState` (`account/ProfileViewModel.kt`)

```text
sealed ProfileUiState
  Loading
  Failed(error: AuthError)                       // no copy and no answer
  Ready(
    initials: String?, photo: Avatar?,
    firstName: String, lastName: String,         // drafts
    email: String,                               // draft
    emailVerified: Boolean,
    features: ProfileFeatures,
    staleSince: Long?,                           // non-null ⇒ copy: every write disabled
    nameWork: Work, nameErrors: Map<Field,String>, // first_name, last_name
    photoWork: PhotoWork, photoMessage: PhotoMessage?,
    emailWork: Work, emailError: String?,
    dialog: ProfileDialog,                       // None, RemovePhoto, EmailPassword, DeleteAccount
    password: String, passwordError: String?, passwordVisible: Boolean,
    message: ProfileMessage?,                    // NameSaved, PhotoSaved, PhotoRemoved, EmailSaved (snackbar)
  )
```

Derived (pure, tested): `canSaveName` (changed, non-blank first name, not working, not a copy),
`canSaveEmail` (changed, not blank, `features.email`, not a copy), `canConfirmPassword` (non-empty,
not working). The password lives only in this state: never in `SavedStateHandle`, cleared by
`dismissDialog()` and after each answer (FR-013).

### Validation (before sending, mirrors the instance; the instance decides)

| Field | Rule | Message |
|---|---|---|
| First name | not blank, ≤ 255 | instance's 422 shown as is (no local message beyond disabling Save) |
| Last name | ≤ 255 | instance's |
| Email | contains `@`, ≤ 255 | instance's |
| Photo | JPEG/PNG/WebP, ≤ 5 MB (`checkPhoto`, reused from 014) | "The photo must be under 5 MB." / "Choose a JPEG, PNG or WebP photo." |
| Password | not empty | Confirm disabled |

### State transitions

```text
Profile:  Loading ─(copy)→ Ready(staleSince) ─(refresh ok)→ Ready(fresh)
          Loading ─(no copy, failure)→ Failed ─(try again)→ Loading
Name:     Idle ─save→ Saving ─200→ Idle+NameSaved | ─422→ Idle+errors | ─offline→ Idle+connection error
Photo:    None ─pick→ (check) ─ok→ Uploading ─200→ None+PhotoSaved | ─422/UploadsOff→ None+message
Email:    Idle ─save→ dialog EmailPassword ─confirm→ Sending ─200→ dialog None+EmailSaved (unverified)
                                                     └─422 password→ stays, passwordError
                                                     └─422 email→ dialog None, emailError
Deletion: dialog DeleteAccount ─confirm→ Deleting ─204→ session ended (AccountDeleted) → welcome
                                                  └─422→ stays, passwordError
```

### Strings

New keys (English / French). French from `lang/fr_FR.json` of Monica when the web has the text;
otherwise translated here and marked † (to be reviewed).

See research R10 for the table; every key is added to both `values` and `values-fr`
(`StringResourcesParityTest` enforces parity).
