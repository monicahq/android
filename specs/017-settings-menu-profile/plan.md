# Implementation Plan: Settings Menu and Profile

**Branch**: `2026-12-08-contact-menu-profile` | **Date**: 2026-12-08 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `specs/017-settings-menu-profile/spec.md`

## Summary

The account button (the person's initials in the top bar) opens a Material 3 modal navigation drawer
wrapping the signed-in `NavHost`, in place of today's account bottom sheet. The drawer shows the
person (avatar, name, email), the design's 17 settings entries in four groups (only Profile enabled,
the others disabled with "Coming soon"), then the instance settings and Sign out. Profile is a new
destination with four sections: photo, name, email, account deletion. `ProfileRepository` reads and
writes the person through `/me`. The stored `SignedInUser` is the offline copy, and the photo is kept
in memory only. The email change and the deletion ask for the password in a dialog. A deletion ends
the session with a new reason, and the welcome screen says so. Monica comes first (Story 0). It adds
`has_photo`, `has_password`, `uploads_available` and `has_subscription` to the user, plus five
endpoints: read, replace and remove the photo; change the email with the password; delete the account
with the password. On an older instance, only the name stays editable.

## Technical Context

**Language/Version**: Kotlin (built into AGP 9), JDK 21. On the Monica side, PHP 8.4 / Laravel
(its own rules).

**Primary Dependencies**: Jetpack Compose, Material 3 (`ModalNavigationDrawer`, `ModalDrawerSheet`,
`NavigationDrawerItem`, `TopAppBar`, `AlertDialog`, `OutlinedTextField`), Navigation Compose
(type-safe routes), Activity Result `PickVisualMedia`, kotlinx.serialization, OkHttp. Nothing added.

**Storage**: `SignedInUser` in `AuthStore`, encrypted and excluded from backups. It gains 4 fields,
all with defaults, so no migration is needed. Photo bytes stay in memory (`AvatarRepository`). The
password is never stored, logged or put in `SavedStateHandle`.

**Testing**: JUnit + `kotlinx-coroutines-test`. Repository and session tests run against
`FakeMonica` (MockWebServer). View model tests use fakes. Pure functions (`settingsMenu`, the
`can*` rules, error mapping) are tested directly. There are no UI tests.

**Target Platform**: Android, minSdk 28, targetSdk 37

**Project Type**: mobile app (single `app` module) + an API change in the Monica repository

**Performance Goals**: the menu opens with no request. Profile shows the stored person at once, then
refreshes with one `GET /me`. Each action is one request.

**Constraints**: 60 requests a minute shared with the web; 5 password checks a minute; photo ≤ 5 MB
held in memory before sending; WCAG 2.2 AA; English and French.

**Scale/Scope**: 1 drawer, 1 new destination, 3 dialogs, ~60 strings, 10 icons. App calls:
`GET /me`, `PUT /me`, plus the 5 new endpoints.

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| Principle | Check | Status |
|---|---|---|
| Product context | Same words as the web's settings menu and profile page (French from `lang/fr_FR.json`). Only the public API is used. The missing endpoints are added to Monica first (Story 0). The instance judges every value and its 422 is shown as is. | Pass |
| I. Simplicity | One repository (`ProfileRepository`), one view model per screen, one pure file for the menu entries. Reuses `AuthStore` for the copy, `AvatarRepository`, `PhotoSource`, `checkPhoto`, `postFile`, `StaleNotice`. No library, no new module. `AccountSheet` is deleted. | Pass |
| II. Android practices | UDF with one `StateFlow` per view model; stateless `ProfileScreen` and `SettingsMenuDrawer`; platform drawer and photo picker; injected dispatchers; strings in resources; no `!!`. | Pass |
| III. Unit tested | Tests for: `settingsMenu`; `AccountViewModel` (menu, current entry, sign out, refresh); `ProfileViewModel` (every state and event, the password cleared); `ProfileRepository` (each call: 200, 204, 404, 422, 429, offline, older instance); `SessionManager.updateUser` / `accountDeleted`; `ApiClient` 429 and DELETE with a body; `WelcomeViewModel` deletion notice. | Pass |
| IV. No UI tests | None. Previews of the drawer, Profile in every state and each dialog, light and dark; checked by hand (quickstart). | Pass |
| V. Native | Compose and platform pickers only. | Pass |
| VI. Multilingual | Every text in `values` and `values-fr` (R10); parity test. | Pass |
| VII. Accessible | Headings, disabled entries announced, 48 dp, errors announced and focused, password fields, largest font, contrast without alpha fades. `accessibility-reviewer`, Accessibility Scanner and TalkBack before the PR. | Pass |
| VIII. Offline | The menu and Profile show the stored person with `StaleNotice` when the refresh fails offline. Writes are disabled and say why. The copy is encrypted, per instance and account, never backed up, and erased at every session end and with the 30-day session. The photo is not kept (as for contacts). | Pass |

Post-design re-check: all pass. No Complexity Tracking entry.

## Project Structure

### Documentation (this feature)

```text
specs/017-settings-menu-profile/
├── plan.md
├── research.md
├── data-model.md
├── quickstart.md
├── contracts/
│   ├── monica-api.md     # Story 0 endpoints and attributes, and the calls the app makes
│   └── screen.md         # drawer, Profile, dialogs, accessibility, states
└── tasks.md              # /speckit-tasks
```

### Source Code

```text
../monica/                                              # Story 0, own branch and PR
├── routes/api.php                                      # me/photo/{size}, me/photo (POST, DELETE), me/email, DELETE me
├── app/Http/Resources/UserResource.php                 # has_photo, has_password, uploads_available, has_subscription, links.photo
├── app/Http/Controllers/Api/MePhotoController.php      # show, update, destroy
├── app/Http/Controllers/Api/MeEmailController.php      # update (password + rules)
├── app/Http/Controllers/Api/MeController.php           # + destroy (password + DestroyAccount)
├── resources/docs/api/03-profile.php                   # attributes and 5 sections
├── lang/en.json, lang/fr_FR.json                       # "Your account has no password…"
└── tests/Feature/Controllers/Api/Me*Test.php, RouteProtectionTest

app/src/main/java/com/monicahq/android/
├── SignedInApp.kt                  # ModalNavigationDrawer around NavHost; ProfileDestination; sheet removed
├── auth/
│   ├── AuthStore.kt                # SignedInUser + firstName, lastName, emailVerified, syncedAt
│   ├── AuthError.kt                # + TooManyRequests
│   └── SessionManager.kt           # + updateUser(), accountDeleted(); SignOutReason.AccountDeleted
├── network/ApiClient.kt            # me() reads the new attributes; 429; deleteWith(path, json)
├── account/
│   ├── AccountSheet.kt             # deleted (SignOutDialog moves to SettingsMenuDrawer.kt)
│   ├── AccountViewModel.kt         # menuOpen, current, email, photo, staleSince; refresh once
│   ├── SettingsMenu.kt             # new, pure: SettingsGroup, SettingsEntry, settingsMenu()
│   ├── SettingsMenuDrawer.kt       # new: drawer content, header, rows, SignOutDialog, previews
│   ├── Profile.kt                  # new: Profile, ProfileFeatures, ProfileUiState, pure rules
│   ├── ProfileRepository.kt        # new
│   ├── ProfileViewModel.kt         # new
│   └── ProfileScreen.kt            # new: route + stateless screen + dialogs + previews
├── welcome/WelcomeViewModel.kt     # AccountDeleted notice
├── vault/VaultChrome.kt, VaultsScreen.kt   # account button shows the photo when there is one
└── MonicaApplication.kt            # profileRepository in the graph
app/src/main/res/drawable/ic_menu.xml, ic_lock.xml, ic_file.xml, ic_calendar_repeat.xml, ic_list.xml,
    ic_relationship.xml, ic_tag.xml, ic_hash.xml, ic_coin.xml, ic_sign_out.xml
app/src/main/res/values/strings.xml, values-fr/strings.xml
app/src/test/java/com/monicahq/android/
├── FakeMonica.kt                   # /me with new attributes, PUT /me, photo, email, DELETE /me, 429
├── TestGraph.kt                    # + ProfileRepository
├── account/AccountViewModelTest.kt, SettingsMenuTest.kt, ProfileRepositoryTest.kt,
│   ProfileViewModelTest.kt, ProfileTest.kt
├── auth/SessionManagerTest.kt, AuthStoreTest.kt   # updateUser, accountDeleted, old session decodes
├── network/ApiClientTest.kt        # 429, DELETE with body
└── welcome/WelcomeViewModelTest.kt # deletion notice
docs/FEATURES.md, docs/architecture.md (account/ package lines)
```

**Structure Decision**: single `app` module, `account` package (it already holds the account button's
view model and the sheet). The pattern follows 014 (`ContactEdit.kt` pure + view model + screen).
The profile copy is the stored session user, not a new `OfflineCopy` part (R4).

## Delivery order

1. **Monica, Story 0**: attributes, 5 endpoints, docs, tests, translations, on its own branch and
   PR. Merged first. The app degrades without it (FR-015).
2. **Foundation**: `SignedInUser` fields, `ApiClient` (new attributes, 429, DELETE with body),
   `SessionManager.updateUser/accountDeleted`, `ProfileRepository.refresh`, strings and icons.
3. **US1 (P1), the menu**: `SettingsMenu`, drawer, `AccountViewModel`, `SignedInApp`; sheet removed.
   A mergeable increment (Profile can be a stub destination until US2).
4. **US2 (P1), name**: `ProfileDestination`, `ProfileViewModel`, Details section.
5. **US6 (P3), offline**: done alongside US2 (stale notice, writes disabled), since it shapes the
   state.
6. **US3 (P2), photo**; **US4 (P2), email**; **US5 (P3), deletion** with the welcome notice.
7. Polish: accessibility review, FEATURES.md, quickstart by hand.

## Complexity Tracking

No violation to justify.
