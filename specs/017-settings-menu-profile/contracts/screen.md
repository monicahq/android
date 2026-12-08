# Contract: Settings menu and Profile screen

Matches the Android row of the design canvas (*Android — Settings menu*, *Android — Profile*,
*Android — Delete your account*) with Material 3 components and this app's theme. Colours come from
`MonicaTheme` (no hex in screens); the design's tokens map as: `--card` → `surfaceContainerLow`,
`--hairline` → `outlineVariant`, `--muted` → `onSurfaceVariant`, `--ink` → `onSurface`,
`--danger` → `error`, `--scrim` → the drawer's default scrim.

## Settings menu (`SettingsMenu`, in `account/SettingsMenuDrawer.kt`)

- A `ModalNavigationDrawer` around the whole signed-in `NavHost` (`SignedInApp`), drawer width the
  Material default (≤ 360 dp; the design's 304 is within it), `ModalDrawerSheet` with
  `surfaceContainerLow`.
- Opened by the account button of the vault list, a vault and People (`onAccountClick`), and by the
  menu button of Profile. Closed by the scrim, Back (`BackHandler` of the drawer), a swipe
  (`gesturesEnabled` only while open, so an edge swipe never fights the system Back gesture), and by
  choosing an entry.
- `paneTitle` "Settings"; the sheet scrolls (`verticalScroll`) so nothing is cut at the largest font.

### Header

| Element | Content | Accessibility |
|---|---|---|
| Avatar 48 dp | Photo when the session holds one in memory, else initials on the person's colour, else the person icon | Decorative (`contentDescription = null`): the name follows |
| Name | `titleMedium`, `onSurface`, wraps | Part of one merged node with the email |
| Email | `bodyMedium`, `onSurfaceVariant`, one line, ellipsis | Full address read by TalkBack (merged node's text is the whole string) |
| Stale line | `StaleNotice` when the profile shown is a copy | Live region polite, as other screens |

A `HorizontalDivider` (`outlineVariant`) under the header.

### Groups and entries (order of `SettingsEntry.entries`)

| Group caption | Entries (icon) |
|---|---|
| You | Profile (profile) · Security and access (lock) · Preferences (settings) · Notifications (reminder) · Logs (timeline) · Export and import (file) |
| Contacts and types | Contacts and more (organization) · Keep in touch (calendar_repeat) · Templates (template) · Value lists (list) · Relationship types (relationship) · Life event types (life_event) |
| Possessions | Locations (place) · Possession types (tag) · Possession tags (hash) · Possession conditions (star_outline) |
| Account | Billing (coin) |
| *(no caption, after a divider)* | Instance settings (instance) · Sign out (sign_out) |

- Caption: `labelSmall`, uppercase via the string itself (`textAllCaps` is not used: TalkBack would
  spell it), `onSurfaceVariant`, `semantics { heading() }`, padding 12/12/4 dp.
- Built entry: `NavigationDrawerItem`, height ≥ 48 dp, icon 18 dp, `selected` when it is the current
  screen (Profile while on Profile). TalkBack: "Profile, selected" / "Profile".
- Not built entry: a row of the same geometry, not clickable, label in `onSurfaceVariant` and a
  trailing "Coming soon" text (`labelSmall`). `semantics(mergeDescendants = true) { disabled() }`,
  so TalkBack reads "Security and access, Coming soon, disabled". Contrast stays ≥ 4.5:1 (no alpha
  fade).
- Sign out: opens the existing `SignOutDialog`. Instance settings: opens the existing instance sheet.

## Profile (`ProfileRoute` / `ProfileScreen`, `account/ProfileScreen.kt`)

Destination `ProfileDestination` (`composable`), pushed above the screen the menu was opened from;
Back pops it. Scaffold:

- **Top bar**: `TopAppBar`, navigation icon = menu (`ic_menu`, "Open the settings menu"), title
  "Profile" (`heading()`), `HorizontalDivider` below as in the vault chrome.
- **Body**: `LazyColumn`-free `Column` with `verticalScroll`, padding 16 dp horizontally, 24 dp top,
  32 dp bottom, sections 32 dp apart, each after the first above a `HorizontalDivider` with 32 dp
  padding top (design). Each section title is `titleMedium` with `heading()`.
- Under the top bar, `StaleNotice` when the profile shown is a copy; a `SnackbarHost` for
  confirmations ("Your name is saved." etc.), also announced.

### Section "Profile photo"

Row: avatar 72 dp (photo, initials or person icon; `contentDescription` "Your profile photo" only
when a photo is shown, else decorative) + column of buttons:
- "Choose a photo" (`OutlinedButton`, border `onSurfaceVariant`): opens
  `PickVisualMedia(ImageOnly)`. Disabled while uploading, offline, when uploads are off, or when the
  instance lacks the endpoints.
- "Remove the photo" (`TextButton`, shown only with a photo): asks "Remove it for good?" (dialog:
  "Remove the photo" / "Keep it").
- While uploading or removing: `LinearProgressIndicator` with a `contentDescription`
  ("Sending the photo…"), and a polite live region.
Help below: "A square photo reads best. JPEG, PNG or WebP, up to 5 MB. Without one you keep your
initials on a coloured background." Error line (`error` colour, `liveRegion = Assertive`) for
"The photo must be under 5 MB.", "Choose a JPEG, PNG or WebP photo.", "Uploads are unavailable on
this account for now.", the instance's 422 message, or the connection error.

### Section "Details"

`OutlinedTextField` First name, Last name (`KeyboardCapitalization.Words`, `ImeAction.Next/Done`,
`supportingText` + `isError` with the instance's message per field), then "Save changes" (`Button`,
full width, ≥ 48 dp, disabled while saving, offline, or with nothing changed). A refusal moves focus
to the first field at fault.

### Section "Email address"

`OutlinedTextField` Email address (`KeyboardType.Email`, `contentType` email for autofill) with
supporting text "Change it and we will ask you to confirm the new one. We ask for a credential
first." Under it, when the address is not confirmed: "Waiting for confirmation: open the message we
sent to this address." "Save this address" (`Button`) is enabled only when the address differs; it
opens **the password dialog**:

- `AlertDialog`, title "Confirm it is you" (`heading()`), text "Enter your password to change the
  address you sign in with.", `OutlinedTextField` "Your password" (`KeyboardType.Password`,
  `PasswordVisualTransformation`, a show/hide `IconToggleButton` named "Show the password",
  `contentType` password), error under it; buttons "Cancel" / "Save this address" (disabled while
  empty or sending).

### Section "Delete your account"

Title in `error` colour, the explanation "Everything you have put in Monica is deleted with it…",
then "Delete your account" (`Button` with `error`/`onError` colours). Opens **the deletion dialog**
(design *Android — Delete your account*):

- `AlertDialog`, title "Delete your account?", text "Every vault, every person in them, every note
  and every photograph is deleted. We keep no copy, so nothing can be recovered afterwards." plus,
  when the account has a subscription, the web's subscription line; password field as above with
  help "Enter it to confirm it is you."; buttons "Cancel" (`TextButton`) and "Delete my account"
  (`Button` in `error` colours, disabled while empty or deleting).

### States

| State | Shows |
|---|---|
| Loading (no copy) | Centered `CircularProgressIndicator` with a description |
| Ready, fresh | The four sections |
| Ready, copy | The sections, `StaleNotice`, every write disabled with "You need a connection to change your profile." |
| Failed (no copy) | The connection error and "Try again", as other screens |
| Old instance | Details works; photo, email and delete sections show "Update your Monica instance to change this from the app." and their actions are disabled |

### Accessibility checklist (for `accessibility-reviewer`)

Headings on every section title and the captions; every control ≥ 48 dp; errors announced and
focused; disabled menu entries announced as disabled; password fields never read aloud as text
(platform default); largest font: everything wraps, the screen scrolls; dark theme contrast checked;
reduced motion: the drawer's animation is the platform's (follows the setting).

## Strings (English / French, from `lang/fr_FR.json` where the web has them)

All in `values/strings.xml` and `values-fr/strings.xml`, prefix `settings_` (menu) and `profile_`
(screen). The full list with French is in `data-model.md` § Strings.
